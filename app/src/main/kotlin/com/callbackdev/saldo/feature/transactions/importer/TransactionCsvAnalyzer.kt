package com.callbackdev.saldo.feature.transactions.importer

import com.callbackdev.saldo.core.common.csv.CsvFormulaGuard
import com.callbackdev.saldo.core.common.csv.CsvTagList
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.feature.transactions.importer.CsvFieldParsers.parseAmount
import com.callbackdev.saldo.feature.transactions.importer.CsvFieldParsers.parseCurrency
import com.callbackdev.saldo.feature.transactions.importer.CsvFieldParsers.parseDate
import com.callbackdev.saldo.feature.transactions.importer.CsvFieldParsers.parseFlag
import java.math.BigDecimal
import java.text.Normalizer
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import javax.inject.Inject

/**
 * Everything the analyzer needs to resolve a row against the existing data,
 * gathered by the importer from the repositories. [existingSignatures] keys the
 * current ledger for duplicate detection (built with [MovementSignature]);
 * [typeLabels] and [columnLabels] carry the app's localized names so a file
 * exported in the user's language is recognized without relying on the aliases.
 */
data class ImportContext(
    val accounts: List<Account>,
    val categories: List<Category>,
    val tags: List<Tag>,
    /** How many movements of the ledger answer to each [MovementSignature]. */
    val existingSignatures: Map<String, Int>,
    val columnLabels: Map<CsvField, String>,
    val typeLabels: Map<TransactionType, String>,
    val defaultCurrency: Currency,
    /**
     * The user's own decimal separator (`.` or `,`), the tie-breaker for a file
     * whose amounts never settle their convention (only `"1,234"`-shaped cells
     * or plain integers): the same rule the quick text entry applies (ADR 42).
     */
    val localeDecimalMark: Char = '.',
    /** What the ledger did to each account, to find the rows already in it under other words. */
    val ledger: List<LedgerLine> = emptyList(),
    /** The movements the user filed under a category, to propose one for the rows without it. */
    val filed: List<FiledMovement> = emptyList(),
)

/**
 * Turns parsed CSV rows into an outcome per row: a ready-to-write movement, a
 * duplicate to skip, or an error with its reasons. It resolves accounts,
 * categories and tags by name against the existing data (scheduling the missing
 * ones for creation when allowed), normalizes amount signs to their movement
 * type, infers a missing type from the sign, keeps the counterparty and the two
 * flag columns within what the domain allows, detects the rows already in the
 * ledger, exactly or under other words, and proposes a category for the ones
 * without (ADR 67). It is pure: no I/O, no Android.
 */
class TransactionCsvAnalyzer @Inject constructor() {

    /** Largest magnitude accepted for an amount; guards the minor-unit conversion. */
    private val maxAmount = BigDecimal("1000000000000")

    /**
     * [decimalMark] forces the file's decimal convention (a saved or manual
     * mapping, Fase 39 F5); null lets the file settle it, see [decimalMarkOf].
     */
    fun analyze(
        dataRows: List<List<String>>,
        mapping: ColumnMapping,
        context: ImportContext,
        options: CsvImportOptions,
        decimalMark: Char? = null,
    ): CsvImportAnalysis {
        val run = Run(mapping, context, options, decimalMark ?: decimalMarkOf(dataRows, mapping, context))
        var rowNumber = 0
        for (row in dataRows) {
            if (row.all { it.isBlank() }) continue
            rowNumber++
            run.consume(rowNumber, row)
        }
        return run.build()
    }

    /** A destination for a movement leg, resolved or scheduled for creation. */
    private data class ResolvedAccount(val name: String, val currency: Currency, val isNew: Boolean)

    /** The transfer-only legs of a movement. */
    private data class TransferLegs(
        val toAccount: ResolvedAccount,
        val transferAmount: BigDecimal,
        val transferCurrency: Currency,
    )

    /** What a successfully parsed row would create, applied only if it is kept. */
    private data class Creations(
        val accounts: List<ResolvedAccount>,
        val category: PendingCategory?,
        val newTags: List<String>,
    )

    private data class Candidate(
        val movement: PendingMovement,
        val adjustments: List<RowAdjustmentCode>,
        val creations: Creations,
    )

    /** The resolved skeleton of a row, before categories, tags and notes. */
    private class RowShape(
        val type: TransactionType,
        val inferred: Boolean,
        val date: LocalDate,
        val amount: BigDecimal,
        val source: ResolvedAccount,
        val transfer: TransferLegs?,
    )

    /** Category name plus its pending creation, or null when there is none. */
    private data class CategoryResolution(val name: String, val pending: PendingCategory?)

    /** Kept tag names (existing plus newly created) and which of them are new. */
    private data class TagResolution(val kept: List<String>, val newNames: List<String>)

    /** The counterparty and the two flags of a row, already normalized to the domain. */
    private data class RowMarks(
        val counterparty: String?,
        val isExcludedFromStats: Boolean,
        val isRefund: Boolean,
    )

    /**
     * The decimal convention of the whole file, settled once from every amount
     * cell (the received-amount column included: one file, one convention) and
     * falling back to the user's locale when the cells leave it open. Per cell
     * the question is undecidable, `"1,234"` being one thousand in an English
     * export and one and a bit in an Italian one, and guessing per cell divided
     * such amounts by a thousand without a word.
     */
    private fun decimalMarkOf(
        dataRows: List<List<String>>,
        mapping: ColumnMapping,
        context: ImportContext,
    ): Char {
        val cells = dataRows.asSequence().flatMap { row ->
            listOfNotNull(
                mapping.rawValue(row, CsvField.AMOUNT),
                mapping.rawValue(row, CsvField.RECEIVED_AMOUNT),
            )
        }
        return CsvFieldParsers.inferDecimalMark(cells.asIterable()) ?: context.localeDecimalMark
    }

    /** Mutable state of a single [analyze] pass. */
    private inner class Run(
        private val mapping: ColumnMapping,
        private val context: ImportContext,
        private val options: CsvImportOptions,
        private val decimalMark: Char,
    ) {
        /** Two accounts may share a name: the one in use comes first, the row's currency decides. */
        private val accountsByName = context.accounts.sortedBy { it.isArchived }.groupBy { normalizeName(it.name) }
        private val categoriesByName = context.categories.associateBy { normalizeName(it.name) }
        private val tagsByName = context.tags.associateBy { normalizeName(it.name) }
        private val typeByAlias = buildTypeAliases(context.typeLabels)

        /**
         * The ledger's movements no row has matched yet. Each answers for one row
         * only: two equal rows are two movements (two coffees, two tickets), so
         * with one of them in the ledger the other is still to import, and a file
         * imported twice adds nothing. Rows are never compared with each other.
         */
        private val unmatched = context.existingSignatures.toMutableMap()

        /** The outcomes settled while reading, and the rows still to compare with the ledger, by row number. */
        private val outcomes = sortedMapOf<Int, RowOutcome>()
        private val candidates = linkedMapOf<Int, Candidate>()

        /** Signatures of the ledger's movements a row has answered for. */
        private val answered = mutableListOf<String>()
        private var rowsWithoutAccount = 0
        private val newAccounts = linkedMapOf<String, PendingAccount>()
        private val newCategories = linkedMapOf<String, PendingCategory>()
        private val newTags = linkedMapOf<String, String>()

        fun consume(rowNumber: Int, row: List<String>) {
            val errors = mutableListOf<RowErrorCode>()
            val candidate = parseRow(row, errors)
            if (candidate == null || errors.isNotEmpty()) {
                outcomes[rowNumber] = RowOutcome.Invalid(rowNumber, errors.distinct())
                return
            }
            classify(rowNumber, candidate)
        }

        /** Settles the exact duplicates; the other rows wait for the whole file, see [build]. */
        private fun classify(rowNumber: Int, candidate: Candidate) {
            val signature = candidate.movement.signature
            val left = unmatched[signature] ?: 0
            if (options.skipDuplicates && left > 0) {
                unmatched[signature] = left - 1
                answered += signature
                outcomes[rowNumber] = RowOutcome.Duplicate(rowNumber)
                return
            }
            candidates[rowNumber] = candidate
            // Right away: the rows that follow may name the same account. One to
            // create has no ledger, so its row is never skipped later.
            candidate.creations.accounts.filter { it.isNew }.forEach { account ->
                newAccounts.putIfAbsent(normalizeName(account.name), PendingAccount(account.name, account.currency))
            }
        }

        private fun register(creations: Creations) {
            creations.category?.let { created ->
                newCategories.merge(normalizeName(created.name), created) { first, other ->
                    // Used on both sides of the ledger: it has to be pickable on both.
                    if (first.type == other.type) first else first.copy(type = CategoryType.BOTH)
                }
            }
            creations.newTags.forEach { name -> newTags.putIfAbsent(normalizeName(name), name) }
        }

        private fun parseRow(row: List<String>, errors: MutableList<RowErrorCode>): Candidate? {
            val adjustments = mutableListOf<RowAdjustmentCode>()
            val amount = amountField(row, errors)
            val date = dateField(row, errors)
            if (amount == null || date == null) return null
            val rowCurrency = currencyField(row, errors)
            val (type, inferred) = resolveType(row, amount, adjustments)
            val source = resolveSource(accountField(row), rowCurrency, errors, adjustments) ?: return null
            val transfer = if (type == TransactionType.TRANSFER) {
                resolveTransfer(row, source.currency, amount, errors, adjustments) ?: return null
            } else {
                null
            }
            if (errors.isNotEmpty()) return null
            return buildCandidate(row, RowShape(type, inferred, date, amount, source, transfer), adjustments)
        }

        private fun buildCandidate(
            row: List<String>,
            shape: RowShape,
            adjustments: MutableList<RowAdjustmentCode>,
        ): Candidate {
            val signed = signedAmount(shape.type, shape.amount)
            if (!shape.inferred && signFlipped(shape.type, shape.amount)) {
                adjustments += RowAdjustmentCode.SIGN_NORMALIZED
            }
            val marks = resolveMarks(row, shape.type, adjustments)
            val category = resolveCategory(row, shape.type, marks.isRefund, adjustments)
            val tags = resolveTags(row, adjustments)
            val description = textValue(row, CsvField.DESCRIPTION)
            val movement = PendingMovement(
                type = shape.type,
                date = shape.date,
                amount = signed,
                currency = shape.source.currency,
                accountName = shape.source.name,
                toAccountName = shape.transfer?.toAccount?.name,
                transferAmount = shape.transfer?.transferAmount,
                transferCurrency = shape.transfer?.transferCurrency,
                categoryName = category?.name,
                description = description,
                note = textValue(row, CsvField.NOTE),
                tagNames = tags.kept,
                counterparty = marks.counterparty,
                isExcludedFromStats = marks.isExcludedFromStats,
                isRefund = marks.isRefund,
                // The signature deliberately ignores the three columns above: it
                // keys what makes two movements "the same", and widening it would
                // stop a file exported before they existed from matching the
                // movements it came from, re-importing them as new ones.
                signature = MovementSignature.of(
                    date = shape.date,
                    type = shape.type,
                    amount = signed,
                    currency = shape.source.currency,
                    accountName = shape.source.name,
                    toAccountName = shape.transfer?.toAccount?.name,
                    description = description,
                ),
            )
            val accounts = listOfNotNull(shape.source, shape.transfer?.toAccount)
            return Candidate(movement, adjustments.distinct(), Creations(accounts, category?.pending, tags.newNames))
        }

        private fun amountField(row: List<String>, errors: MutableList<RowErrorCode>): BigDecimal? {
            val raw = mapping.rawValue(row, CsvField.AMOUNT)?.trim().orEmpty()
            if (raw.isEmpty()) {
                errors += RowErrorCode.MISSING_AMOUNT
                return null
            }
            val amount = parseAmount(raw, decimalMark)
            if (amount == null) {
                errors += RowErrorCode.INVALID_AMOUNT
                return null
            }
            if (amount.abs() >= maxAmount) {
                errors += RowErrorCode.AMOUNT_OUT_OF_RANGE
                return null
            }
            return amount
        }

        private fun dateField(row: List<String>, errors: MutableList<RowErrorCode>): LocalDate? {
            val raw = mapping.rawValue(row, CsvField.DATE)?.trim().orEmpty()
            if (raw.isEmpty()) {
                errors += RowErrorCode.MISSING_DATE
                return null
            }
            val date = parseDate(raw)
            if (date == null) errors += RowErrorCode.INVALID_DATE
            return date
        }

        /** Row currency, or null when absent; a present-but-unknown code is an error. */
        private fun currencyField(row: List<String>, errors: MutableList<RowErrorCode>): Currency? {
            val raw = mapping.rawValue(row, CsvField.CURRENCY)?.trim().orEmpty()
            if (raw.isEmpty()) return null
            val currency = parseCurrency(raw)
            if (currency == null) errors += RowErrorCode.INVALID_CURRENCY
            return currency
        }

        private fun accountField(row: List<String>): String = textValue(row, CsvField.ACCOUNT).orEmpty()

        /** A text field trimmed and un-guarded (formula prefix removed), null when blank. */
        private fun textValue(row: List<String>, field: CsvField): String? =
            mapping.rawValue(row, field)?.trim()?.ifEmpty { null }?.let(CsvFormulaGuard::strip)

        private fun resolveType(
            row: List<String>,
            amount: BigDecimal,
            adjustments: MutableList<RowAdjustmentCode>,
        ): Pair<TransactionType, Boolean> {
            val raw = mapping.rawValue(row, CsvField.TYPE)?.trim().orEmpty()
            val explicit = if (raw.isEmpty()) null else typeByAlias[normalizeToken(raw)]
            if (explicit != null) return explicit to false
            adjustments += RowAdjustmentCode.TYPE_INFERRED
            val inferredType = if (amount.signum() > 0) TransactionType.INCOME else TransactionType.EXPENSE
            return inferredType to true
        }

        /** The row's own account; the one chosen for the whole file when the row names none. */
        private fun resolveSource(
            rawName: String,
            rowCurrency: Currency?,
            errors: MutableList<RowErrorCode>,
            adjustments: MutableList<RowAdjustmentCode>,
        ): ResolvedAccount? {
            if (rawName.isNotEmpty()) return resolveAccount(rawName, rowCurrency, errors, adjustments)
            rowsWithoutAccount++
            val target = context.accounts.firstOrNull { it.id == options.targetAccountId }
            return when {
                target == null -> {
                    errors += RowErrorCode.MISSING_ACCOUNT
                    null
                }

                rowCurrency != null && rowCurrency != target.currency -> {
                    errors += RowErrorCode.ACCOUNT_CURRENCY_MISMATCH
                    null
                }

                else -> ResolvedAccount(target.name, target.currency, isNew = false)
            }
        }

        @Suppress("LongParameterList") // Resolution needs the row, the intended currency and both sinks.
        private fun resolveAccount(
            rawName: String,
            rowCurrency: Currency?,
            errors: MutableList<RowErrorCode>,
            adjustments: MutableList<RowAdjustmentCode>,
        ): ResolvedAccount? {
            // An account an earlier row asked to create already has its currency
            // too, and holds that one alone like an existing account does.
            val name = normalizeName(rawName)
            val homonyms = accountsByName[name].orEmpty()
            val existing = homonyms.firstOrNull { it.currency == rowCurrency } ?: homonyms.firstOrNull()
            val known = existing?.let { ResolvedAccount(it.name, it.currency, isNew = false) }
                ?: newAccounts[name]?.let { ResolvedAccount(it.name, it.currency, isNew = true) }
            if (known != null) {
                if (rowCurrency != null && rowCurrency != known.currency) {
                    errors += RowErrorCode.ACCOUNT_CURRENCY_MISMATCH
                    return null
                }
                return known
            }
            if (!options.createMissingAccounts) {
                errors += RowErrorCode.UNKNOWN_ACCOUNT
                return null
            }
            if (rowCurrency == null) adjustments += RowAdjustmentCode.CURRENCY_DEFAULTED
            return ResolvedAccount(rawName, rowCurrency ?: context.defaultCurrency, isNew = true)
        }

        @Suppress("LongParameterList") // The transfer leg depends on the source currency and both sinks.
        private fun resolveTransfer(
            row: List<String>,
            sourceCurrency: Currency,
            amount: BigDecimal,
            errors: MutableList<RowErrorCode>,
            adjustments: MutableList<RowAdjustmentCode>,
        ): TransferLegs? {
            val toName = textValue(row, CsvField.TO_ACCOUNT).orEmpty()
            if (toName.isEmpty()) {
                errors += RowErrorCode.INCOMPLETE_TRANSFER
                return null
            }
            val receivedCurrency = mapping.rawValue(row, CsvField.RECEIVED_CURRENCY)?.trim()
                ?.takeIf { it.isNotEmpty() }?.let(::parseCurrency)
            val toAccount = resolveAccount(toName, receivedCurrency, errors, adjustments) ?: return null
            val transferCurrency = receivedCurrency ?: toAccount.currency
            val received = mapping.rawValue(row, CsvField.RECEIVED_AMOUNT)?.trim()
                ?.let { parseAmount(it, decimalMark) }
            if (received != null && received.abs() >= maxAmount) {
                errors += RowErrorCode.AMOUNT_OUT_OF_RANGE
                return null
            }
            val transferAmount = when {
                received != null -> received.abs()
                transferCurrency == sourceCurrency -> amount.abs()
                else -> {
                    errors += RowErrorCode.INCOMPLETE_TRANSFER
                    return null
                }
            }
            return TransferLegs(toAccount, transferAmount, transferCurrency)
        }

        private fun resolveCategory(
            row: List<String>,
            type: TransactionType,
            isRefund: Boolean,
            adjustments: MutableList<RowAdjustmentCode>,
        ): CategoryResolution? {
            if (type != TransactionType.EXPENSE && type != TransactionType.INCOME) return null
            val raw = textValue(row, CsvField.CATEGORY).orEmpty()
            if (raw.isEmpty()) return null
            val existing = categoriesByName[normalizeName(raw)]
            if (existing != null) return CategoryResolution(existing.name, null)
            if (!options.createMissingCategories) {
                adjustments += RowAdjustmentCode.CATEGORY_DROPPED
                return null
            }
            // A refund is filed under the category of the spend it offsets.
            val isIncome = type == TransactionType.INCOME && !isRefund
            val categoryType = if (isIncome) CategoryType.INCOME else CategoryType.EXPENSE
            return CategoryResolution(raw, PendingCategory(raw, categoryType))
        }

        private fun resolveTags(
            row: List<String>,
            adjustments: MutableList<RowAdjustmentCode>,
        ): TagResolution {
            val raw = textValue(row, CsvField.TAGS).orEmpty()
            if (raw.isEmpty()) return TagResolution(emptyList(), emptyList())
            val names = CsvTagList.split(raw).distinct()
            val kept = mutableListOf<String>()
            val created = mutableListOf<String>()
            var dropped = false
            for (name in names) {
                val existing = tagsByName[normalizeName(name)]
                when {
                    existing != null -> kept += existing.name
                    options.createMissingTags -> {
                        kept += name
                        created += name
                    }
                    else -> dropped = true
                }
            }
            if (dropped) adjustments += RowAdjustmentCode.TAGS_DROPPED
            return TagResolution(kept.distinct(), created.distinct())
        }

        /**
         * Reads the counterparty and the two flag columns under the same rules
         * the editor applies. Only an expense or an income can name a
         * counterparty, and naming one forces the exclusion from the statistics
         * on (ADR 34): lending is not spending, whatever the file says.
         *
         * A counterparty on a transfer or an adjustment is dropped *and*
         * reported, because a name really is lost. The two flags on those types
         * are normalized away silently instead, since neither carries meaning
         * there: transfers and adjustments are already out of the statistics by
         * construction, and only an income can be a refund.
         */
        private fun resolveMarks(
            row: List<String>,
            type: TransactionType,
            adjustments: MutableList<RowAdjustmentCode>,
        ): RowMarks {
            val named = textValue(row, CsvField.COUNTERPARTY)
            val canLend = type == TransactionType.EXPENSE || type == TransactionType.INCOME
            if (named != null && !canLend) adjustments += RowAdjustmentCode.COUNTERPARTY_DROPPED
            val counterparty = named?.takeIf { canLend }
            val excluded = flagValue(row, CsvField.EXCLUDED_FROM_STATS)
            return RowMarks(
                counterparty = counterparty,
                isExcludedFromStats = canLend && (excluded || counterparty != null),
                isRefund = type == TransactionType.INCOME && flagValue(row, CsvField.REFUND),
            )
        }

        private fun flagValue(row: List<String>, field: CsvField): Boolean =
            mapping.rawValue(row, field)?.let(::parseFlag) ?: false

        fun build(): CsvImportAnalysis {
            val matches = similarRows()
            val suggestions = suggestedCategories(skipped = matches.keys.filter(::isSkipped).toSet())
            candidates.forEach { (rowNumber, candidate) ->
                val match = matches[rowNumber]
                outcomes[rowNumber] = if (match != null && isSkipped(rowNumber)) {
                    RowOutcome.Similar(rowNumber, candidate.movement, match)
                } else {
                    register(candidate.creations)
                    val category = suggestions[rowNumber].takeIf { options.suggestCategories }
                    val movement = category?.let { candidate.movement.copy(categoryName = it) } ?: candidate.movement
                    RowOutcome.Importable(rowNumber, movement, candidate.adjustments, match)
                }
            }
            return CsvImportAnalysis(
                rows = outcomes.values.toList(),
                newAccounts = newAccounts.values.toList(),
                newCategories = newCategories.values.toList(),
                newTags = newTags.values.toList(),
                rowsWithoutAccount = rowsWithoutAccount,
                suggestedCategories = suggestions.values.groupingBy { it }.eachCount()
                    .entries.sortedByDescending { it.value }.associate { it.key to it.value },
            )
        }

        private fun isSkipped(rowNumber: Int): Boolean = options.skipSimilar && rowNumber !in options.importAnyway

        /**
         * The rows probably in the ledger under other words. Only what a bank
         * writes, an amount out or in; a row that is exactly a movement of the
         * ledger is the exact check's business, whatever its option says.
         */
        private fun similarRows(): Map<Int, LedgerLine> {
            val ledger = context.ledger.toMutableList()
            answered.forEach { signature ->
                val index = ledger.indexOfFirst { it.signature == signature }
                if (index >= 0) ledger.removeAt(index)
            }
            val rows = candidates.mapNotNull { (rowNumber, candidate) ->
                val movement = candidate.movement
                if (!movement.isSpendOrIncome || movement.signature in context.existingSignatures) {
                    return@mapNotNull null
                }
                SimilarMovements.Row(
                    number = rowNumber,
                    date = movement.date,
                    accountName = movement.accountName,
                    amount = movement.amount,
                    currency = movement.currency,
                    description = movement.description,
                )
            }
            return SimilarMovements.find(rows, ledger)
        }

        /** The category the ledger has for each row without one, by its name. */
        private fun suggestedCategories(skipped: Set<Int>): Map<Int, String> {
            val categoryById = context.categories.associateBy { it.id }
            val categorizer = StatementCategorizer(
                history = context.filed,
                descriptions = candidates.values.mapNotNull { it.movement.description },
            )
            return candidates.mapNotNull { (rowNumber, candidate) ->
                val movement = candidate.movement
                val description = movement.description
                if (rowNumber in skipped || description == null || !movement.wantsCategory) return@mapNotNull null
                categorizer.categoryFor(movement.type, description)
                    ?.let { categoryById[it] }
                    ?.let { rowNumber to it.name }
            }.toMap()
        }

        private val PendingMovement.isSpendOrIncome: Boolean
            get() = type == TransactionType.EXPENSE || type == TransactionType.INCOME

        /** A spend or an income the file gives no category; a loan to a person needs none. */
        private val PendingMovement.wantsCategory: Boolean
            get() = isSpendOrIncome && categoryName == null && counterparty == null
    }

    /** Domain sign convention of [PendingMovement.amount]; mirrors the editor. */
    private fun signedAmount(type: TransactionType, parsed: BigDecimal): BigDecimal = when (type) {
        TransactionType.EXPENSE, TransactionType.TRANSFER -> parsed.abs().negate()
        TransactionType.INCOME -> parsed.abs()
        TransactionType.ADJUSTMENT -> parsed
    }

    /** True when the raw sign disagreed with the type and had to be flipped. */
    private fun signFlipped(type: TransactionType, parsed: BigDecimal): Boolean = when (type) {
        TransactionType.EXPENSE, TransactionType.TRANSFER -> parsed.signum() > 0
        TransactionType.INCOME -> parsed.signum() < 0
        TransactionType.ADJUSTMENT -> false
    }

    private fun buildTypeAliases(labels: Map<TransactionType, String>): Map<String, TransactionType> {
        val aliases = mutableMapOf<String, TransactionType>()
        BUILT_IN_TYPE_ALIASES.forEach { (type, tokens) ->
            tokens.forEach { aliases[normalizeToken(it)] = type }
        }
        labels.forEach { (type, label) -> aliases[normalizeToken(label)] = type }
        return aliases
    }

    private fun normalizeName(text: String): String =
        text.trim().lowercase(Locale.ROOT).replace(WHITESPACE, " ")

    private fun normalizeToken(text: String): String =
        Normalizer.normalize(text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .filter { it.isLetterOrDigit() }

    private companion object {
        val WHITESPACE = "\\s+".toRegex()
        val DIACRITICS = "\\p{InCombiningDiacriticalMarks}+".toRegex()

        val BUILT_IN_TYPE_ALIASES: Map<TransactionType, List<String>> = mapOf(
            TransactionType.EXPENSE to listOf("spesa", "uscita", "expense", "debit", "addebito", "withdrawal"),
            TransactionType.INCOME to listOf("entrata", "income", "credit", "accredito", "deposit"),
            TransactionType.TRANSFER to listOf("trasferimento", "transfer", "giroconto", "bonifico"),
            TransactionType.ADJUSTMENT to listOf("rettifica", "adjustment", "correzione"),
        )
    }
}
