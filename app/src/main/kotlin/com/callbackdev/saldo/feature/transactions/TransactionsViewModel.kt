package com.callbackdev.saldo.feature.transactions

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.callbackdev.saldo.core.common.coroutines.suspendRunCatching
import com.callbackdev.saldo.core.common.di.DefaultDispatcher
import com.callbackdev.saldo.core.common.prefs.CsvSeparator
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.common.time.midnightTicker
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.primaryCurrency
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.TagRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRunner
import com.callbackdev.saldo.core.domain.usecase.CarryOverCalculator
import com.callbackdev.saldo.core.domain.usecase.DeleteFilteredTransactionsUseCase
import com.callbackdev.saldo.core.domain.usecase.ObserveConversionStateUseCase
import com.callbackdev.saldo.feature.transactions.export.TransactionsCsvExporter
import com.callbackdev.saldo.feature.transactions.importer.ColumnMapping
import com.callbackdev.saldo.feature.transactions.importer.CsvField
import com.callbackdev.saldo.feature.transactions.importer.CsvImportError
import com.callbackdev.saldo.feature.transactions.importer.CsvImportOptions
import com.callbackdev.saldo.feature.transactions.importer.CsvImportStage
import com.callbackdev.saldo.feature.transactions.importer.TransactionsCsvImporter
import com.callbackdev.saldo.feature.transactions.filter.DatePreset
import com.callbackdev.saldo.feature.transactions.filter.TransactionFilterEngine
import com.callbackdev.saldo.feature.transactions.filter.TransactionFilters
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Currency
import javax.inject.Inject

/** Rows shown by the column-mapping preview. */
private const val MAPPING_SAMPLE_ROWS = 3

@HiltViewModel
@Suppress("LongParameterList", "TooManyFunctions") // Hilt wiring + the ledger's filter/search/delete surface.
class TransactionsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
    private val userPreferences: UserPreferencesRepository,
    private val csvExporter: TransactionsCsvExporter,
    private val csvImporter: TransactionsCsvImporter,
    private val deleteFilteredTransactions: DeleteFilteredTransactionsUseCase,
    private val transactionRunner: TransactionRunner,
    observeConversionState: ObserveConversionStateUseCase,
    private val clock: Clock,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val filters = MutableStateFlow(TransactionFilters.DEFAULT)

    init {
        // A tag, a category or an account deleted elsewhere must not survive as
        // an active filter: the chip row cannot render an id that has no name,
        // so the leftover would keep narrowing the list with nothing to tap to
        // remove it. Renames are transparent (the filter is by id); only ids
        // that no longer exist are dropped.
        viewModelScope.launch {
            tagRepository.observeTags().collect { tags ->
                val ids = tags.mapTo(mutableSetOf()) { it.id }
                filters.update { it.copy(tagIds = it.tagIds intersect ids) }
            }
        }
        viewModelScope.launch {
            categoryRepository.observeCategories().collect { categories ->
                val ids = categories.mapTo(mutableSetOf()) { it.id }
                filters.update { it.copy(categoryIds = it.categoryIds intersect ids) }
            }
        }
        viewModelScope.launch {
            accountRepository.observeAccounts().collect { accounts ->
                val ids = accounts.mapTo(mutableSetOf()) { it.id }
                filters.update { it.copy(accountIds = it.accountIds intersect ids) }
            }
        }
    }

    /**
     * The search text, mirrored synchronously: the field's `value` must not
     * round-trip through the filtered-list combine (which re-filters the
     * whole ledger on a background dispatcher), or fast typing glitches.
     */
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /** Tags and their assignments, pre-combined to stay within combine's arity. */
    private data class TagData(
        val tags: List<Tag>,
        val assignments: Map<Long, Set<Long>>,
    )

    private val tagData = combine(
        tagRepository.observeTags(),
        tagRepository.observeTagAssignments(),
        ::TagData,
    )

    /** Everything the filtering pass needs besides the ledger, within combine's arity. */
    private data class FilterInputs(
        val filters: TransactionFilters,
        val firstDayOfWeek: DayOfWeek,
        val today: LocalDate,
        val currencyOverride: Currency?,
        val conversion: ConversionState,
    )

    /**
     * Filters, the week-start setting and the current day, pre-combined to stay
     * within combine's arity. The midnight ticker re-anchors "today" so the
     * relative date presets ("This week", "This month") do not keep resolving
     * against yesterday when the ledger is left open across midnight. The
     * primary-currency override and the conversion state feed the per-row
     * countervalues (ADR 40).
     */
    private val filterInputs = combine(
        filters,
        userPreferences.firstDayOfWeek,
        midnightTicker(clock),
        userPreferences.primaryCurrencyOverride,
        observeConversionState(),
        ::FilterInputs,
    )

    val uiState: StateFlow<TransactionsUiState> = combine(
        transactionRepository.observeTransactions(),
        accountRepository.observeAccountsWithBalance(),
        categoryRepository.observeCategories(),
        tagData,
        filterInputs,
    ) { transactions, accounts, categories, tags, inputs ->
        val activeFilters = inputs.filters
        val today = inputs.today
        val accountById = accounts.associate { it.account.id to it.account }
        val categoryById = categories.associateBy { it.id }
        val primary = primaryCurrency(accounts, inputs.currencyOverride)
        val rates = if (inputs.conversion.active) inputs.conversion.rates else RateTable.EMPTY
        // Compiled once per pass: this loop runs over the whole ledger on
        // every keystroke of the search field.
        val compiled = TransactionFilterEngine.compile(activeFilters, today, inputs.firstDayOfWeek)
        val matching = transactions.filter { transaction ->
            compiled.matches(
                transaction = transaction,
                localDate = transaction.localDate,
                tagIds = tags.assignments[transaction.id].orEmpty(),
            )
        }
        val filtered = matching.map { transaction ->
            TransactionListItem(
                transaction = transaction,
                account = accountById[transaction.accountId],
                toAccount = transaction.transferAccountId?.let { accountById[it] },
                category = transaction.categoryId?.let { categoryById[it] },
                countervalue = transaction.countervalueIn(primary, rates),
                countervalueCurrency = primary,
            )
        }
        TransactionsUiState(
            isLoading = false,
            hasAccounts = accounts.any { !it.account.isArchived },
            hasAnyTransactions = transactions.isNotEmpty(),
            today = today,
            filters = activeFilters,
            days = buildDayGroups(filtered),
            filteredTotals = filteredTotals(filtered),
            filteredCount = filtered.size,
            filterCategories = categories,
            filterAccounts = accounts.map { it.account }.sortedBy { it.isArchived },
            filterTags = tags.tags,
            deletionImpacts = deletionImpacts(matching, accountById),
        )
    }
        .flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = TransactionsUiState(),
        )

    private val _events = Channel<TransactionsEvent>(Channel.BUFFERED)
    val events: Flow<TransactionsEvent> = _events.receiveAsFlow()

    /** Column separator of the CSV export, persisted across launches. */
    val csvSeparator: StateFlow<CsvSeparator> = userPreferences.csvSeparator
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CsvSeparator.SEMICOLON,
        )

    fun setCsvSeparator(separator: CsvSeparator) {
        viewModelScope.launch { userPreferences.setCsvSeparator(separator) }
    }

    /**
     * Exports the current view (active filters and search applied) as a CSV
     * file and emits its shareable uri; the screen hands it to the Share Sheet.
     */
    fun exportCsv() {
        viewModelScope.launch {
            val items = uiState.value.days.flatMap { it.items }
            if (items.isEmpty()) return@launch
            val result = suspendRunCatching {
                val tagsById = tagRepository.observeTags().first().associateBy { it.id }
                val tagNames = tagRepository.observeTagAssignments().first()
                    .mapValues { (_, ids) -> ids.mapNotNull { tagsById[it]?.name }.sorted() }
                csvExporter.export(
                    fileName = "saldo-export-${LocalDate.now(clock)}.csv",
                    items = items,
                    tagNames = tagNames,
                    separator = csvSeparator.value,
                )
            }
            result
                .onSuccess { uri -> _events.send(TransactionsEvent.CsvExported(uri)) }
                .onFailure { _events.send(TransactionsEvent.CsvExportFailed) }
        }
    }

    /** The guided CSV import; null while no import sheet is shown. */
    private val _importStage = MutableStateFlow<CsvImportStage?>(null)
    val importStage: StateFlow<CsvImportStage?> = _importStage.asStateFlow()

    /** The parsed file kept between option toggles, so it is read only once. */
    private var parsedCsv: TransactionsCsvImporter.ParsedCsv? = null

    /** The header and rows of the file being imported, kept for the column-mapping stage. */
    private var csvHeader: List<String> = emptyList()
    private var csvRows: List<List<String>> = emptyList()

    /** The safety options chosen so far; survive a trip to the mapping stage and back. */
    private var importOptions = CsvImportOptions()

    /** The reading or the analysis in progress: a new one replaces it, and closing the sheet stops it. */
    private var importJob: Job? = null

    /** Opens the picked CSV, then analyzes it, or asks for the columns when the header is unknown. */
    fun importCsv(uri: Uri) {
        _importStage.value = CsvImportStage.Reading
        importOptions = CsvImportOptions()
        importJob?.cancel()
        importJob = viewModelScope.launch {
            val read = suspendRunCatching { csvImporter.read(uri) }
                .getOrElse { TransactionsCsvImporter.ReadResult.Failure(CsvImportError.UNREADABLE) }
            when (read) {
                is TransactionsCsvImporter.ReadResult.Success -> {
                    parsedCsv = read.parsed
                    csvHeader = read.parsed.header
                    csvRows = read.parsed.dataRows
                    analyzeImport(importOptions)
                }

                is TransactionsCsvImporter.ReadResult.NeedsMapping -> {
                    csvHeader = read.header
                    csvRows = read.dataRows
                    _importStage.value = mappingStage(read.suggested, decimalMark = null, name = "")
                }

                is TransactionsCsvImporter.ReadResult.Failure -> {
                    _importStage.value = null
                    _events.send(TransactionsEvent.CsvImportFileError(read.error))
                }
            }
        }
    }

    /** Re-runs the dry-run with new [options] (e.g. a toggled "create accounts"). */
    fun setImportOptions(options: CsvImportOptions) {
        importOptions = options
        val current = _importStage.value
        if (current is CsvImportStage.Preview) {
            _importStage.value = current.copy(options = options, isBusy = true)
        }
        analyzeImport(options)
    }

    private fun analyzeImport(options: CsvImportOptions) {
        val parsed = parsedCsv ?: return
        importJob?.cancel()
        importJob = viewModelScope.launch {
            suspendRunCatching { csvImporter.analyze(parsed, options) }
                .onSuccess { run ->
                    importOptions = run.options
                    _importStage.value = CsvImportStage.Preview(
                        analysis = run.analysis,
                        options = run.options,
                        mappingName = parsed.mappingName,
                        accounts = run.accounts,
                    )
                }
                .onFailure {
                    parsedCsv = null
                    _importStage.value = null
                    _events.send(TransactionsEvent.CsvImportFileError(CsvImportError.UNREADABLE))
                }
        }
    }

    // --- Column mapping (Fase 39, F5) ---

    private fun mappingStage(fields: Map<CsvField, Int>, decimalMark: Char?, name: String) =
        CsvImportStage.Mapping(
            header = csvHeader,
            sampleRows = csvRows.filter { row -> row.any { it.isNotBlank() } }.take(MAPPING_SAMPLE_ROWS),
            fields = fields,
            decimalMark = decimalMark,
            inferredDecimalMark = TransactionsCsvImporter.inferDecimalMark(csvRows, fields),
            saveAsName = name,
        )

    /** Reopens the column mapping from the preview, starting from the columns in use. */
    fun editImportMapping() {
        if (_importStage.value !is CsvImportStage.Preview) return
        val parsed = parsedCsv ?: return
        _importStage.value = mappingStage(parsed.mapping.indexByField, parsed.decimalMark, parsed.mappingName.orEmpty())
    }

    /** Binds [field] to column [index], or unbinds it when null; a column serves one field at a time. */
    fun setImportMappingField(field: CsvField, index: Int?) {
        val current = _importStage.value as? CsvImportStage.Mapping ?: return
        val fields = current.fields.filterValues { it != index }.toMutableMap()
        if (index == null) fields.remove(field) else fields[field] = index
        _importStage.value = current.copy(
            fields = fields,
            inferredDecimalMark = TransactionsCsvImporter.inferDecimalMark(csvRows, fields),
        )
    }

    fun setImportDecimalMark(mark: Char?) {
        val current = _importStage.value as? CsvImportStage.Mapping ?: return
        _importStage.value = current.copy(decimalMark = mark)
    }

    fun setImportMappingName(name: String) {
        val current = _importStage.value as? CsvImportStage.Mapping ?: return
        _importStage.value = current.copy(saveAsName = name)
    }

    /**
     * Applies the chosen columns: saves them under the given name, if any, then
     * runs the dry-run. A failed save never blocks the import itself.
     */
    fun confirmImportMapping() {
        val current = _importStage.value as? CsvImportStage.Mapping ?: return
        if (!current.isComplete || current.isBusy) return
        _importStage.value = current.copy(isBusy = true)
        val name = current.saveAsName.trim().ifBlank { null }
        val parsed = TransactionsCsvImporter.ParsedCsv(
            header = csvHeader,
            dataRows = csvRows,
            mapping = ColumnMapping(current.fields),
            decimalMark = current.decimalMark,
            mappingName = name,
        )
        parsedCsv = parsed
        importJob?.cancel()
        importJob = viewModelScope.launch {
            if (name != null) suspendRunCatching { csvImporter.saveMapping(name, parsed) }
            analyzeImport(importOptions)
        }
    }

    /** Commits the previewed import, then shows its report. */
    fun confirmImport() {
        val current = _importStage.value
        if (current !is CsvImportStage.Preview || current.analysis.isEmpty) return
        _importStage.value = current.copy(isBusy = true)
        viewModelScope.launch {
            suspendRunCatching { csvImporter.commit(current.analysis, current.options) }
                .onSuccess { report ->
                    parsedCsv = null
                    _importStage.value = CsvImportStage.Done(report)
                }
                .onFailure {
                    parsedCsv = null
                    _importStage.value = null
                    _events.send(TransactionsEvent.CsvImportWriteFailed)
                }
        }
    }

    /** Closes the import sheet at any stage, discarding the cached file. An import being written goes on. */
    fun dismissImport() {
        importJob?.cancel()
        parsedCsv = null
        csvHeader = emptyList()
        csvRows = emptyList()
        _importStage.value = null
    }

    /** The period the ledger was on when the search opened; null while not searching. */
    private var periodBeforeSearch: TransactionFilters? = null

    /**
     * Opens the search on the whole ledger: whoever looks for a movement rarely knows its month,
     * and the default one hid everything older. Says nothing the second time, so a rotation does
     * not undo a period picked while searching.
     */
    fun openSearch() {
        if (periodBeforeSearch != null) return
        periodBeforeSearch = filters.value
        setDatePreset(DatePreset.ALL)
    }

    /** Closes the search: the text goes, and the period comes back unless one was picked meanwhile. */
    fun closeSearch() {
        setQuery("")
        val before = periodBeforeSearch ?: return
        periodBeforeSearch = null
        filters.update {
            if (it.datePreset == DatePreset.ALL) {
                it.copy(
                    datePreset = before.datePreset,
                    customStart = before.customStart,
                    customEnd = before.customEnd,
                )
            } else {
                it
            }
        }
    }

    /** Replaces the search text, leaving the other filters untouched. */
    fun setQuery(query: String) {
        _searchQuery.value = query
        filters.update { it.copy(query = query) }
    }

    /** Selects a date preset chip; custom bounds only survive on [DatePreset.CUSTOM]. */
    fun setDatePreset(preset: DatePreset) {
        filters.update {
            if (preset == DatePreset.CUSTOM) {
                it.copy(datePreset = preset)
            } else {
                it.copy(datePreset = preset, customStart = null, customEnd = null)
            }
        }
    }

    /**
     * Applies an explicit period picked by the user: a closed range, or an
     * open-ended one when a bound is null ("from" only / "until" only). Both
     * bounds missing means no restriction, so it falls back to [DatePreset.ALL].
     */
    fun setCustomRange(start: LocalDate?, end: LocalDate?) {
        filters.update {
            if (start == null && end == null) {
                it.copy(datePreset = DatePreset.ALL, customStart = null, customEnd = null)
            } else {
                it.copy(datePreset = DatePreset.CUSTOM, customStart = start, customEnd = end)
            }
        }
    }

    /** Replaces the whole filter state (the sheet commits its edited copy here). */
    fun applyFilters(newFilters: TransactionFilters) {
        _searchQuery.value = newFilters.query
        filters.value = newFilters
    }

    /** Back to the default view (current month), search included. */
    fun clearFilters() {
        periodBeforeSearch = null
        _searchQuery.value = TransactionFilters.DEFAULT.query
        filters.value = TransactionFilters.DEFAULT
    }

    /** Deletes a movement, capturing its tags first so undo can restore them. */
    fun delete(item: TransactionListItem) {
        viewModelScope.launch {
            suspendRunCatching {
                val tagIds = tagRepository.observeTagsForTransaction(item.id).first().map { it.id }
                transactionRepository.delete(item.transaction)
                tagIds
            }
                .onSuccess { tagIds ->
                    _events.send(TransactionsEvent.TransactionDeleted(item.transaction, tagIds))
                }
                .onFailure { _events.send(TransactionsEvent.WriteFailed) }
        }
    }

    /** Re-inserts a deleted movement (new id) and re-attaches its tags. */
    fun undoDelete(event: TransactionsEvent.TransactionDeleted) {
        viewModelScope.launch {
            suspendRunCatching {
                transactionRunner.inTransaction { restore(event.transaction, event.tagIds) }
            }.onFailure { _events.send(TransactionsEvent.WriteFailed) }
        }
    }

    /**
     * Deletes every movement in the current filtered view. When
     * [preserveBalances] is set, each affected account keeps its current balance
     * via a carry-over adjustment (labelled [carryOverDescription]); otherwise
     * balances recompute. Captures each movement's tags first so undo can rebuild
     * it, and reports the created carry-overs so undo can remove them.
     */
    fun deleteFiltered(preserveBalances: Boolean, carryOverDescription: String) {
        viewModelScope.launch {
            val transactions = uiState.value.days
                .flatMap { it.items }
                .map { it.transaction }
            if (transactions.isEmpty()) return@launch
            suspendRunCatching {
                val assignments = tagRepository.observeTagAssignments().first()
                val restorable = transactions.map { it to assignments[it.id].orEmpty().toList() }
                val carryOverIds = deleteFilteredTransactions(
                    transactions = transactions,
                    preserveBalances = preserveBalances,
                    carryOverDescription = carryOverDescription,
                )
                restorable to carryOverIds
            }
                .onSuccess { (restorable, carryOverIds) ->
                    _events.send(
                        TransactionsEvent.FilteredDeleted(
                            restorable = restorable,
                            carryOverIds = carryOverIds,
                            count = restorable.size,
                        ),
                    )
                }
                .onFailure { _events.send(TransactionsEvent.WriteFailed) }
        }
    }

    /**
     * Removes the carry-over adjustments and re-inserts the deleted movements
     * with their tags, all or nothing: half of it would leave wrong balances
     * and no second chance to undo.
     */
    fun undoFilteredDelete(event: TransactionsEvent.FilteredDeleted) {
        viewModelScope.launch {
            suspendRunCatching {
                transactionRunner.inTransaction {
                    if (event.carryOverIds.isNotEmpty()) {
                        transactionRepository.deleteByIds(event.carryOverIds)
                    }
                    event.restorable.forEach { (transaction, tagIds) -> restore(transaction, tagIds) }
                }
            }.onFailure { _events.send(TransactionsEvent.WriteFailed) }
        }
    }

    private suspend fun restore(transaction: Transaction, tagIds: List<Long>) {
        val newId = transactionRepository.upsert(transaction.copy(id = 0L))
        if (tagIds.isNotEmpty()) tagRepository.setTagsForTransaction(newId, tagIds)
    }

    /**
     * Per-account balance change if [matching] were deleted without a carry-over:
     * the net effect removed from each balance, negated (deleting expenses raises
     * the balance). Skips accounts with a zero net; drives the delete sheet preview.
     */
    private fun deletionImpacts(
        matching: List<Transaction>,
        accountById: Map<Long, Account>,
    ): List<AccountBalanceImpact> =
        CarryOverCalculator.netByAccount(matching).mapNotNull { (accountId, net) ->
            if (net.signum() == 0) return@mapNotNull null
            accountById[accountId]?.let { AccountBalanceImpact(it, net.negate()) }
        }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
