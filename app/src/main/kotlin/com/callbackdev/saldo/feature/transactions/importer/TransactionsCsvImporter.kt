package com.callbackdev.saldo.feature.transactions.importer

import android.content.Context
import android.net.Uri
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.di.IoDispatcher
import com.callbackdev.saldo.core.common.prefs.CsvColumnMappingStore
import com.callbackdev.saldo.core.common.prefs.SavedCsvMapping
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.account.DefaultAccountResolver
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.TagRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRunner
import com.callbackdev.saldo.feature.categories.usableForExpenses
import com.callbackdev.saldo.feature.categories.usableForIncomes
import com.callbackdev.saldo.feature.transactions.localDate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Currency
import java.util.Locale
import javax.inject.Inject

/**
 * Reads a CSV file the user picked and turns it into ledger movements, in two
 * phases mirroring the guided restore: [read] then [analyze] produce a dry-run
 * the screen previews without touching anything, and [commit] writes the
 * previewed result inside a single database transaction. The import only ever
 * inserts: it never edits or deletes an existing movement, and duplicates are
 * skipped rather than overwriting their match.
 */
@Suppress("LongParameterList") // Hilt wiring: one dependency per concern.
class TransactionsCsvImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
    private val transactionRepository: TransactionRepository,
    private val transactionRunner: TransactionRunner,
    private val userPreferences: UserPreferencesRepository,
    private val analyzer: TransactionCsvAnalyzer,
    private val mappingStore: CsvColumnMappingStore,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    /** The header, rows and column mapping of a readable file, cached between toggles. */
    data class ParsedCsv(
        val header: List<String>,
        val dataRows: List<List<String>>,
        val mapping: ColumnMapping,
        /** A decimal mark forced by the user or by a saved mapping; null lets the file decide. */
        val decimalMark: Char? = null,
        /** Name of the saved mapping that produced [mapping]; null when matched automatically or picked by hand. */
        val mappingName: String? = null,
    )

    /** Outcome of opening and structurally validating the picked file. */
    sealed interface ReadResult {
        data class Success(val parsed: ParsedCsv) : ReadResult

        /**
         * The file is readable but neither a saved mapping nor the header
         * names locate the date and amount columns: the user picks them,
         * starting from [suggested], the partial matches (Fase 39, F5).
         */
        data class NeedsMapping(
            val header: List<String>,
            val dataRows: List<List<String>>,
            val suggested: Map<CsvField, Int>,
        ) : ReadResult

        data class Failure(val error: CsvImportError) : ReadResult
    }

    /**
     * Opens [uri], detects the separator, parses it and maps its header: a
     * saved mapping made for this exact header wins, then the header names.
     * Fails (without reading the rest) when the file is empty, carries no data
     * rows, or exceeds [MAX_ROWS]; asks for a manual mapping when the header is
     * not recognized.
     */
    suspend fun read(uri: Uri): ReadResult = withContext(ioDispatcher) {
        val text = readText(uri)
        val records = if (text.isBlank()) emptyList() else CsvReader.parse(text, CsvSeparatorSniffer.detect(text))
        if (records.isEmpty()) return@withContext ReadResult.Failure(CsvImportError.EMPTY_FILE)
        val header = records.first()
        val dataRows = records.drop(1)
        val populated = dataRows.count { row -> row.any { it.isNotBlank() } }
        when {
            populated == 0 -> ReadResult.Failure(CsvImportError.NO_DATA_ROWS)
            populated > MAX_ROWS -> ReadResult.Failure(CsvImportError.TOO_MANY_ROWS)
            else -> mapHeader(header, dataRows)
        }
    }

    private suspend fun mapHeader(header: List<String>, dataRows: List<List<String>>): ReadResult {
        val saved = mappingStore.findForHeader(header)
        val savedMapping = saved?.let { ColumnMapping.fromNames(it.fields) }?.takeIf { it.isComplete }
        if (saved != null && savedMapping != null) {
            return ReadResult.Success(
                ParsedCsv(header, dataRows, savedMapping, saved.decimalMark?.singleOrNull(), saved.name),
            )
        }
        val labels = columnLabels()
        val auto = CsvHeaderMapper.map(header, labels)
        return if (auto != null) {
            ReadResult.Success(ParsedCsv(header, dataRows, auto))
        } else {
            ReadResult.NeedsMapping(header, dataRows, CsvHeaderMapper.suggest(header, labels))
        }
    }

    /**
     * Runs the pure analysis of [parsed] against the current data and
     * [options]. With no target account chosen yet, the one a new movement
     * would open on is proposed.
     */
    suspend fun analyze(parsed: ParsedCsv, options: CsvImportOptions): CsvDryRun =
        withContext(ioDispatcher) {
            val importContext = buildContext()
            val inUse = importContext.accounts.filter { !it.isArchived }
            val resolved = options.copy(targetAccountId = options.targetAccountId ?: proposedTarget(inUse))
            val analysis =
                analyzer.analyze(parsed.dataRows, parsed.mapping, importContext, resolved, parsed.decimalMark)
            CsvDryRun(analysis, resolved, inUse)
        }

    private suspend fun proposedTarget(inUse: List<Account>): Long? = DefaultAccountResolver.resolve(
        accounts = inUse,
        defaultAccountId = userPreferences.defaultAccountId.first(),
        lastUsedAccountId = userPreferences.lastUsedAccountId.first(),
    )?.id

    /** Saves [parsed]'s column mapping under [name], for the next file with the same header (Fase 39, F5). */
    suspend fun saveMapping(name: String, parsed: ParsedCsv) {
        mappingStore.save(
            SavedCsvMapping(
                name = name.trim(),
                header = parsed.header,
                fields = parsed.mapping.indexByField.mapKeys { it.key.name },
                decimalMark = parsed.decimalMark?.toString(),
            ),
        )
    }

    /**
     * Writes the analyzed result of [options]: creates the missing accounts, categories and
     * tags, then inserts the importable movements and attaches their tags, all
     * atomically. Returns the report of what was written.
     */
    suspend fun commit(analysis: CsvImportAnalysis, options: CsvImportOptions): CsvImportReport =
        withContext(ioDispatcher) {
            val existingAccounts = accountRepository.observeAccountsWithBalance().first().map { it.account }
            val existingCategories = categoryRepository.observeCategories().first()
            val existingTags = tagRepository.observeTags().first()
            transactionRunner.inTransaction {
                val accountIds = createAccounts(existingAccounts, analysis.newAccounts)
                val categories = createCategories(existingCategories, analysis.newCategories)
                val tagIds = createTags(existingTags, analysis.newTags)
                analysis.importable.forEach { importable ->
                    insertMovement(importable.movement, accountIds, categories, tagIds)
                }
            }
            report(analysis, options)
        }

    private fun report(analysis: CsvImportAnalysis, options: CsvImportOptions) = CsvImportReport(
        imported = analysis.importableCount,
        duplicatesSkipped = analysis.duplicateCount,
        similarSkipped = analysis.similarSkippedCount,
        categorized = if (options.suggestCategories) analysis.suggestedCount else 0,
        invalid = analysis.invalidCount,
        adjusted = analysis.adjustedCount,
        createdAccounts = analysis.newAccounts.map { it.name },
        createdCategories = analysis.newCategories.map { it.name },
        createdTags = analysis.newTags,
        totalRows = analysis.totalRows,
    )

    // --- Commit helpers: existing entities plus the created ones, looked up the way the analysis named them. ---

    /** An account as a row names it: the name alone may belong to two, in different currencies. */
    private data class AccountKey(val name: String, val currency: Currency)

    private fun keyOf(name: String, currency: Currency) = AccountKey(normalizeName(name), currency)

    private suspend fun createAccounts(
        existing: List<Account>,
        pending: List<PendingAccount>,
    ): Map<AccountKey, Long> {
        val ids = mutableMapOf<AccountKey, Long>()
        // The account in use wins over an archived one, as in the analysis.
        existing.sortedBy { it.isArchived }.forEach { ids.putIfAbsent(keyOf(it.name, it.currency), it.id) }
        pending.forEach { account ->
            val id = accountRepository.upsert(
                Account(
                    name = account.name,
                    type = AccountType.OTHER,
                    currency = account.currency,
                    initialBalance = BigDecimal.ZERO,
                    createdAt = clock.instant(),
                ),
            )
            ids[keyOf(account.name, account.currency)] = id
        }
        return ids
    }

    private suspend fun createCategories(
        existing: List<Category>,
        pending: List<PendingCategory>,
    ): List<Category> {
        val created = pending.mapIndexed { index, category ->
            val new =
                Category(
                    name = category.name,
                    type = category.type,
                    color = CATEGORY_PALETTE[index % CATEGORY_PALETTE.size],
                    icon = IMPORTED_CATEGORY_ICON,
                    // Each tab keeps its own sort key: the category appends to
                    // the end of the tabs it is usable in and leaves the other
                    // key inert. Asking for one type's next position twice would
                    // write the expense order into the income column, and back.
                    sortOrder = if (category.type.usableForExpenses) {
                        categoryRepository.nextSortOrder(CategoryType.EXPENSE)
                    } else {
                        0
                    },
                    sortOrderIncome = if (category.type.usableForIncomes) {
                        categoryRepository.nextSortOrder(CategoryType.INCOME)
                    } else {
                        0
                    },
                )
            new.copy(id = categoryRepository.upsert(new))
        }
        return existing + created
    }

    /**
     * The category called [name] this movement can carry: of two sharing the
     * name (one for spending, one for income) the usable one, otherwise
     * whichever there is. A refund is filed with the spending.
     */
    private fun List<Category>.idFor(name: String, movement: PendingMovement): Long? {
        val homonyms = filter { normalizeName(it.name) == normalizeName(name) }
        val isIncome = movement.type == TransactionType.INCOME && !movement.isRefund
        val usable = homonyms.firstOrNull { if (isIncome) it.type.usableForIncomes else it.type.usableForExpenses }
        return (usable ?: homonyms.firstOrNull())?.id
    }

    private suspend fun createTags(existing: List<Tag>, pending: List<String>): Map<String, Long> {
        val ids = existing.associate { normalizeName(it.name) to it.id }.toMutableMap()
        pending.forEach { name ->
            ids[normalizeName(name)] = tagRepository.upsert(Tag(name = name))
        }
        return ids
    }

    private suspend fun insertMovement(
        movement: PendingMovement,
        accountIds: Map<AccountKey, Long>,
        categories: List<Category>,
        tagIds: Map<String, Long>,
    ) {
        val accountId = accountIds.getValue(keyOf(movement.accountName, movement.currency))
        val dateTime = LocalDateTime.of(movement.date, LocalTime.NOON)
        val offset = clock.zone.rules.getOffset(dateTime)
        val transaction = Transaction(
            type = movement.type,
            amount = movement.amount,
            currency = movement.currency,
            accountId = accountId,
            timestamp = dateTime.toInstant(offset),
            zoneOffset = offset,
            transferAccountId = movement.toAccountName?.let { name ->
                accountIds[keyOf(name, movement.transferCurrency ?: movement.currency)]
            },
            transferAmount = movement.transferAmount,
            transferCurrency = movement.transferCurrency,
            categoryId = movement.categoryName?.let { categories.idFor(it, movement) },
            description = movement.description,
            note = movement.note,
            isExcludedFromStats = movement.isExcludedFromStats,
            isRefund = movement.isRefund,
            counterparty = movement.counterparty,
        )
        val id = transactionRepository.upsert(transaction)
        val tags = movement.tagNames.mapNotNull { tagIds[normalizeName(it)] }
        if (tags.isNotEmpty()) tagRepository.setTagsForTransaction(id, tags)
    }

    // --- Context building ---

    private suspend fun buildContext(): ImportContext {
        val accounts = accountRepository.observeAccountsWithBalance().first().map { it.account }
        val categories = categoryRepository.observeCategories().first()
        val tags = tagRepository.observeTags().first()
        val transactions = transactionRepository.observeTransactions().first()
        // A charge waiting for confirmation is the bank's line too: importing it would count it twice.
        val pending = transactionRepository.observePendingTransactions().first()
        val accountsById = accounts.associateBy { it.id }
        val categoriesById = categories.associateBy { it.id }
        val signatures = transactions.mapNotNull { signatureOf(it, accountsById) }.groupingBy { it }.eachCount()
        return ImportContext(
            accounts = accounts,
            categories = categories,
            tags = tags,
            existingSignatures = signatures,
            columnLabels = columnLabels(),
            typeLabels = typeLabels(),
            defaultCurrency = defaultCurrency(accounts),
            localeDecimalMark = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator,
            ledger = (transactions + pending).flatMap { ledgerLinesOf(it, accountsById, categoriesById) },
            filed = filedMovements(transactions),
        )
    }

    /** What [transaction] did to its account and, for a transfer, to the other one. An adjustment is no bank's line. */
    private fun ledgerLinesOf(
        transaction: Transaction,
        accounts: Map<Long, Account>,
        categories: Map<Long, Category>,
    ): List<LedgerLine> {
        val account = accounts[transaction.accountId]
        if (account == null || transaction.type == TransactionType.ADJUSTMENT) return emptyList()
        val other = transaction.transferAccountId?.let { accounts[it] }
        val description = transaction.description?.takeIf { it.isNotBlank() }
        val own = LedgerLine(
            date = transaction.localDate,
            accountName = account.name,
            amount = transaction.amount,
            currency = transaction.currency,
            description = description,
            label = description ?: transaction.categoryId?.let { categories[it]?.name } ?: other?.name,
            signature = signatureOf(transaction, accounts),
        )
        val received = transaction.transferAmount
        if (other == null || received == null) return listOf(own)
        val arrival = own.copy(
            accountName = other.name,
            amount = received,
            currency = transaction.transferCurrency ?: other.currency,
            label = description ?: account.name,
            signature = null,
        )
        return listOf(own, arrival)
    }

    /** The user's own filing of the last two years, the same window as the quick entry (ADR 42). */
    private fun filedMovements(transactions: List<Transaction>): List<FiledMovement> {
        val since = LocalDate.now(clock).minusMonths(FILED_WINDOW_MONTHS)
        return transactions.mapNotNull { transaction ->
            val description = transaction.description
            val categoryId = transaction.categoryId
            if (description == null || categoryId == null || transaction.localDate < since) return@mapNotNull null
            FiledMovement(transaction.type, description, categoryId)
        }
    }

    private fun signatureOf(transaction: Transaction, accountsById: Map<Long, Account>): String? {
        val account = accountsById[transaction.accountId] ?: return null
        return MovementSignature.of(
            date = transaction.localDate,
            type = transaction.type,
            amount = transaction.amount,
            currency = transaction.currency,
            accountName = account.name,
            toAccountName = transaction.transferAccountId?.let { accountsById[it]?.name },
            description = transaction.description,
        )
    }

    private suspend fun defaultCurrency(accounts: List<Account>): Currency {
        userPreferences.primaryCurrencyOverride.first()?.let { return it }
        val active = accounts.filter { !it.isArchived }
        active.groupingBy { it.currency }.eachCount().maxByOrNull { it.value }?.let { return it.key }
        return runCatching { Currency.getInstance(Locale.getDefault()) }
            .getOrElse { Currency.getInstance("EUR") }
    }

    private suspend fun readText(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Cannot open $uri for reading")
        return CsvTextDecoder.decode(stream.use { it.readBytes() })
    }

    private fun columnLabels(): Map<CsvField, String> = mapOf(
        CsvField.DATE to context.getString(R.string.csv_header_date),
        CsvField.TYPE to context.getString(R.string.csv_header_type),
        CsvField.CATEGORY to context.getString(R.string.csv_header_category),
        CsvField.DESCRIPTION to context.getString(R.string.csv_header_description),
        CsvField.ACCOUNT to context.getString(R.string.csv_header_account),
        CsvField.TO_ACCOUNT to context.getString(R.string.csv_header_to_account),
        CsvField.AMOUNT to context.getString(R.string.csv_header_amount),
        CsvField.CURRENCY to context.getString(R.string.csv_header_currency),
        CsvField.RECEIVED_AMOUNT to context.getString(R.string.csv_header_received_amount),
        CsvField.RECEIVED_CURRENCY to context.getString(R.string.csv_header_received_currency),
        CsvField.TAGS to context.getString(R.string.csv_header_tags),
        CsvField.NOTE to context.getString(R.string.csv_header_note),
        CsvField.COUNTERPARTY to context.getString(R.string.csv_header_counterparty),
        CsvField.EXCLUDED_FROM_STATS to context.getString(R.string.csv_header_excluded_from_stats),
        CsvField.REFUND to context.getString(R.string.csv_header_refund),
    )

    private fun typeLabels(): Map<TransactionType, String> = mapOf(
        TransactionType.EXPENSE to context.getString(R.string.transaction_type_expense),
        TransactionType.INCOME to context.getString(R.string.transaction_type_income),
        TransactionType.TRANSFER to context.getString(R.string.transaction_type_transfer),
        TransactionType.ADJUSTMENT to context.getString(R.string.transaction_type_adjustment),
    )

    private fun normalizeName(text: String): String =
        text.trim().lowercase(Locale.ROOT).replace(WHITESPACE, " ")

    companion object {
        /** Upper bound on data rows a single import will process. */
        private const val MAX_ROWS = 10_000

        private const val FILED_WINDOW_MONTHS = 24L

        /**
         * The decimal convention the amount columns of [fields] settle over
         * [dataRows], or null when they leave it open: what the mapping sheet
         * shows next to "Auto" (Fase 39, F5). Same rule as the analysis.
         */
        fun inferDecimalMark(dataRows: List<List<String>>, fields: Map<CsvField, Int>): Char? {
            val indices = listOfNotNull(fields[CsvField.AMOUNT], fields[CsvField.RECEIVED_AMOUNT])
            if (indices.isEmpty()) return null
            val cells = dataRows.asSequence().flatMap { row -> indices.mapNotNull { row.getOrNull(it) } }
            return CsvFieldParsers.inferDecimalMark(cells.asIterable())
        }

        /** Neutral Material Symbols icon for categories created on import. */
        private const val IMPORTED_CATEGORY_ICON = "category"

        private val WHITESPACE = "\\s+".toRegex()

        /** Colours reused from the seed palette for categories created on import. */
        private val CATEGORY_PALETTE = listOf(
            0x5C6BC0, 0x66BB6A, 0xEF5350, 0x42A5F5, 0x26A69A,
            0xEC407A, 0xFFA726, 0xAB47BC, 0x8D6E63, 0x78909C,
        )
    }
}
