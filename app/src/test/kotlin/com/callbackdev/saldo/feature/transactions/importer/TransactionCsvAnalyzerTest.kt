package com.callbackdev.saldo.feature.transactions.importer

import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.TransactionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

class TransactionCsvAnalyzerTest {

    private val analyzer = TransactionCsvAnalyzer()
    private val eur: Currency = Currency.getInstance("EUR")

    private val checking = Account(id = 1L, name = "Checking", type = AccountType.CHECKING, currency = eur, initialBalance = BigDecimal.ZERO)
    private val savings = Account(id = 2L, name = "Savings", type = AccountType.SAVINGS, currency = eur, initialBalance = BigDecimal.ZERO)
    private val groceries = Category(id = 10L, name = "Groceries", type = CategoryType.EXPENSE, color = 0, icon = "x")
    private val holiday = Tag(id = 100L, name = "holiday")

    private val columnLabels = mapOf(
        CsvField.DATE to "Date", CsvField.TYPE to "Type", CsvField.CATEGORY to "Category",
        CsvField.DESCRIPTION to "Description", CsvField.ACCOUNT to "Account",
        CsvField.TO_ACCOUNT to "To account", CsvField.AMOUNT to "Amount",
        CsvField.CURRENCY to "Currency", CsvField.RECEIVED_AMOUNT to "Amount received",
        CsvField.RECEIVED_CURRENCY to "Currency received", CsvField.TAGS to "Tags",
        CsvField.NOTE to "Note", CsvField.COUNTERPARTY to "Counterparty",
        CsvField.EXCLUDED_FROM_STATS to "Excluded from stats", CsvField.REFUND to "Refund",
    )
    private val typeLabels = mapOf(
        TransactionType.EXPENSE to "Expense", TransactionType.INCOME to "Income",
        TransactionType.TRANSFER to "Transfer", TransactionType.ADJUSTMENT to "Adjustment",
    )
    private val header = listOf(
        "Date", "Type", "Category", "Description", "Account", "To account",
        "Amount", "Currency", "Amount received", "Currency received", "Tags", "Note",
        "Counterparty", "Excluded from stats", "Refund",
    )
    private val mapping = CsvHeaderMapper.map(header, columnLabels)!!

    @Suppress("LongParameterList")
    private fun row(
        date: String = "2026-07-08", type: String = "Expense", category: String = "",
        description: String = "", account: String = "Checking", toAccount: String = "",
        amount: String = "-10,00", currency: String = "EUR", receivedAmount: String = "",
        receivedCurrency: String = "", tags: String = "", note: String = "",
        counterparty: String = "", excluded: String = "", refund: String = "",
    ) = listOf(
        date, type, category, description, account, toAccount, amount, currency,
        receivedAmount, receivedCurrency, tags, note, counterparty, excluded, refund,
    )

    private fun context(
        accounts: List<Account> = listOf(checking, savings),
        categories: List<Category> = listOf(groceries),
        tags: List<Tag> = listOf(holiday),
        signatures: Map<String, Int> = emptyMap(),
        localeDecimalMark: Char = ',',
        ledger: List<LedgerLine> = emptyList(),
        filed: List<FiledMovement> = emptyList(),
    ) = ImportContext(
        accounts, categories, tags, signatures, columnLabels, typeLabels, eur, localeDecimalMark, ledger, filed,
    )

    private fun analyze(rows: List<List<String>>, context: ImportContext = context(), options: CsvImportOptions = CsvImportOptions()) =
        analyzer.analyze(rows, mapping, context, options)

    @Test
    fun `a clean expense row becomes an importable movement`() {
        val analysis = analyze(listOf(row(category = "Groceries", description = "Pizza", amount = "-12,50")))
        assertEquals(1, analysis.importableCount)
        val movement = analysis.importable.single().movement
        assertEquals(TransactionType.EXPENSE, movement.type)
        assertEquals("Checking", movement.accountName)
        assertEquals("Groceries", movement.categoryName)
        assertEquals(0, movement.amount.compareTo(BigDecimal("-12.50")))
    }

    @Test
    fun `a thousands separator without decimals follows the convention the file settles`() {
        // "-1.234,56" fixes the comma as the decimal mark for the whole file, so
        // "-2.500" is two thousand five hundred, not two and a half.
        val analysis = analyze(
            listOf(
                row(description = "Rent", amount = "-1.234,56"),
                row(description = "Car", amount = "-2.500"),
            ),
            context(localeDecimalMark = '.'),
        )
        val amounts = analysis.importable.map { it.movement.amount }
        assertEquals(0, amounts[0].compareTo(BigDecimal("-1234.56")))
        assertEquals(0, amounts[1].compareTo(BigDecimal("-2500")))
    }

    @Test
    fun `an english file with grouping commas keeps its thousands`() {
        val analysis = analyze(
            listOf(
                row(description = "Salary", type = "Income", amount = "2,345.10"),
                row(description = "Laptop", amount = "-1,299"),
            ),
            context(localeDecimalMark = ','),
        )
        val amounts = analysis.importable.map { it.movement.amount }
        assertEquals(0, amounts[0].compareTo(BigDecimal("2345.10")))
        assertEquals(0, amounts[1].compareTo(BigDecimal("-1299")))
    }

    @Test
    fun `when the file never settles the convention the user's locale decides`() {
        val rows = listOf(row(description = "Laptop", amount = "-1,299"))
        val italian = analyze(rows, context(localeDecimalMark = ',')).importable.single().movement.amount
        val english = analyze(rows, context(localeDecimalMark = '.')).importable.single().movement.amount
        assertEquals(0, italian.compareTo(BigDecimal("-1.299")))
        assertEquals(0, english.compareTo(BigDecimal("-1299")))
    }

    @Test
    fun `a forced decimal mark overrides both the file and the locale`() {
        // "-2.500" alone settles nothing: Italian reads two thousand five hundred,
        // a forced dot reads two and a half.
        val rows = listOf(row(description = "Car", amount = "-2.500"))
        val auto = analyze(rows, context(localeDecimalMark = ',')).importable.single().movement.amount
        val forced = analyzer
            .analyze(rows, mapping, context(localeDecimalMark = ','), CsvImportOptions(), decimalMark = '.')
            .importable.single().movement.amount
        assertEquals(0, auto.compareTo(BigDecimal("-2500")))
        assertEquals(0, forced.compareTo(BigDecimal("-2.500")))
    }

    @Test
    fun `the received amount of a transfer follows the same convention`() {
        val analysis = analyze(
            listOf(
                row(description = "Rent", amount = "-1.234,56"),
                row(
                    type = "Transfer", toAccount = "Savings", amount = "-2.000",
                    receivedAmount = "2.000", receivedCurrency = "EUR",
                ),
            ),
            context(localeDecimalMark = '.'),
        )
        val transfer = analysis.importable.map { it.movement }.single { it.type == TransactionType.TRANSFER }
        assertEquals(0, transfer.amount.compareTo(BigDecimal("-2000")))
        assertEquals(0, transfer.transferAmount!!.compareTo(BigDecimal("2000")))
    }

    @Test
    fun `a duplicate of an existing ledger movement is skipped`() {
        val signature = MovementSignature.of(
            LocalDate.of(2026, 7, 8), TransactionType.EXPENSE, BigDecimal("-12.50"), eur, "Checking", null, "Pizza",
        )
        val analysis = analyze(
            listOf(row(description = "Pizza", amount = "-12,50")),
            context(signatures = mapOf(signature to 1)),
        )
        assertEquals(0, analysis.importableCount)
        assertEquals(1, analysis.duplicateCount)
    }

    /** A bank's statement: one account, never named. */
    @Test
    fun `rows that name no account go to the one chosen for the file`() {
        val rows = listOf(row(account = ""), row(account = "Savings"), row(account = "", currency = "USD"))
        val without = analyze(rows)
        assertEquals(2, without.rowsWithoutAccount)
        assertEquals(listOf("Savings"), without.importable.map { it.movement.accountName })

        val analysis = analyze(rows, options = CsvImportOptions(targetAccountId = checking.id))
        assertEquals(listOf("Checking", "Savings"), analysis.importable.map { it.movement.accountName })
        assertEquals(2, analysis.rowsWithoutAccount)
        // The third says it is in another currency than the account.
        assertEquals(1, analysis.invalidCount)
    }

    @Test
    fun `two equal rows of a file are two movements`() {
        val analysis = analyze(listOf(row(description = ""), row(description = ""), row(description = "Pizza"), row(description = "Pizza")))
        assertEquals(4, analysis.importableCount)
        assertEquals(0, analysis.duplicateCount)
    }

    @Test
    fun `each ledger movement answers for one row only`() {
        val signature = MovementSignature.of(
            LocalDate.of(2026, 7, 8), TransactionType.EXPENSE, BigDecimal("-12.50"), eur, "Checking", null, "Pizza",
        )
        val rows = List(3) { row(description = "Pizza", amount = "-12,50") }
        val once = analyze(rows, context(signatures = mapOf(signature to 1)))
        assertEquals(2, once.importableCount)
        assertEquals(1, once.duplicateCount)
        // The same file again: every row finds its own movement.
        assertEquals(0, analyze(rows, context(signatures = mapOf(signature to 3))).importableCount)
    }

    @Test
    fun `an expense with a positive amount has its sign normalized`() {
        val analysis = analyze(listOf(row(type = "Expense", amount = "12,50")))
        val importable = analysis.importable.single()
        assertTrue(importable.movement.amount.signum() < 0)
        assertTrue(RowAdjustmentCode.SIGN_NORMALIZED in importable.adjustments)
    }

    @Test
    fun `a missing type is inferred from the amount sign without a sign adjustment`() {
        val analysis = analyze(listOf(row(type = "", amount = "40,00")))
        val importable = analysis.importable.single()
        assertEquals(TransactionType.INCOME, importable.movement.type)
        assertTrue(RowAdjustmentCode.TYPE_INFERRED in importable.adjustments)
        assertTrue(RowAdjustmentCode.SIGN_NORMALIZED !in importable.adjustments)
    }

    @Test
    fun `an unknown account is scheduled for creation when allowed`() {
        val analysis = analyze(listOf(row(account = "Wallet", currency = "EUR")))
        assertEquals(1, analysis.importableCount)
        assertEquals(listOf("Wallet"), analysis.newAccounts.map { it.name })
    }

    @Test
    fun `of two accounts with one name the row's currency picks`() {
        val usd = Currency.getInstance("USD")
        val accounts = listOf(checking, checking.copy(id = 9L, currency = usd))
        val analysis = analyze(listOf(row(currency = "EUR"), row(currency = "USD")), context(accounts = accounts))

        assertEquals(listOf(eur, usd), analysis.importable.map { it.movement.currency })
    }

    @Test
    fun `a new category serves every side of the ledger that uses it`() {
        val analysis = analyze(
            listOf(
                row(description = "a", category = "Books"),
                row(description = "b", type = "Income", amount = "5", category = "Books"),
                row(description = "c", type = "Income", amount = "5", category = "Shoes", refund = "yes"),
            ),
        )

        assertEquals(
            mapOf("Books" to CategoryType.BOTH, "Shoes" to CategoryType.EXPENSE),
            analysis.newCategories.associate { it.name to it.type },
        )
    }

    @Test
    fun `a received amount out of range is an error of its row, not of the import`() {
        val analysis = analyze(
            listOf(row(type = "Transfer", toAccount = "Savings", receivedAmount = "99999999999999999999")),
        )
        val invalid = analysis.rows.single() as RowOutcome.Invalid
        assertTrue(RowErrorCode.AMOUNT_OUT_OF_RANGE in invalid.errors)
    }

    @Test
    fun `an unknown account is an error when creation is off`() {
        val analysis = analyze(
            listOf(row(account = "Wallet")),
            options = CsvImportOptions(createMissingAccounts = false),
        )
        assertEquals(0, analysis.importableCount)
        val invalid = analysis.rows.single() as RowOutcome.Invalid
        assertTrue(RowErrorCode.UNKNOWN_ACCOUNT in invalid.errors)
    }

    @Test
    fun `a currency that mismatches an existing account is rejected`() {
        val analysis = analyze(listOf(row(account = "Checking", currency = "USD")))
        val invalid = analysis.rows.single() as RowOutcome.Invalid
        assertTrue(RowErrorCode.ACCOUNT_CURRENCY_MISMATCH in invalid.errors)
    }

    @Test
    fun `a new account holds the currency of its first row and no other`() {
        val analysis = analyze(
            listOf(
                row(description = "a", account = "Wallet", currency = "USD"),
                row(description = "b", account = "wallet", currency = "EUR"),
                // No currency of its own: it takes the account's, like on an existing one.
                row(description = "c", account = "Wallet", currency = ""),
                row(
                    description = "d", type = "Transfer", toAccount = "Wallet",
                    receivedAmount = "10,00", receivedCurrency = "EUR",
                ),
            ),
        )

        assertEquals(listOf("USD"), analysis.newAccounts.map { it.currency.currencyCode })
        assertEquals(listOf("USD", "USD"), analysis.importable.map { it.movement.currency.currencyCode })
        val invalid = analysis.rows.filterIsInstance<RowOutcome.Invalid>()
        assertEquals(2, invalid.size)
        assertTrue(invalid.all { RowErrorCode.ACCOUNT_CURRENCY_MISMATCH in it.errors })
    }

    @Test
    fun `an expense with the minus after the currency symbol stays an expense`() {
        val movement = analyze(listOf(row(type = "", amount = "€ -50,00"))).importable.single().movement
        assertEquals(TransactionType.EXPENSE, movement.type)
        assertEquals(0, movement.amount.compareTo(BigDecimal("-50.00")))
    }

    @Test
    fun `missing amount and invalid date are both reported`() {
        val analysis = analyze(listOf(row(date = "nope", amount = "")))
        val invalid = analysis.rows.single() as RowOutcome.Invalid
        assertTrue(RowErrorCode.MISSING_AMOUNT in invalid.errors)
        assertTrue(RowErrorCode.INVALID_DATE in invalid.errors)
    }

    @Test
    fun `a new category and new tag are scheduled and the tag is kept on the movement`() {
        val analysis = analyze(
            listOf(row(category = "Hobbies", amount = "-9,00", tags = "gaming, holiday")),
        )
        val importable = analysis.importable.single()
        assertEquals(listOf("Hobbies"), analysis.newCategories.map { it.name })
        assertEquals(listOf("gaming"), analysis.newTags)
        assertTrue("holiday" in importable.movement.tagNames && "gaming" in importable.movement.tagNames)
    }

    @Test
    fun `an unknown tag is dropped when tag creation is off`() {
        val analysis = analyze(
            listOf(row(amount = "-9,00", tags = "gaming, holiday")),
            options = CsvImportOptions(createMissingTags = false),
        )
        val importable = analysis.importable.single()
        assertEquals(listOf("holiday"), importable.movement.tagNames)
        assertTrue(RowAdjustmentCode.TAGS_DROPPED in importable.adjustments)
        assertTrue(analysis.newTags.isEmpty())
    }

    @Test
    fun `a same-currency transfer derives its received amount from the source`() {
        val analysis = analyze(
            listOf(row(type = "Transfer", account = "Checking", toAccount = "Savings", amount = "-100,00")),
        )
        val movement = analysis.importable.single().movement
        assertEquals(TransactionType.TRANSFER, movement.type)
        assertEquals("Savings", movement.toAccountName)
        assertEquals(0, movement.transferAmount!!.compareTo(BigDecimal("100.00")))
        assertEquals(eur, movement.transferCurrency)
    }

    @Test
    fun `a transfer without a destination is incomplete`() {
        val analysis = analyze(listOf(row(type = "Transfer", toAccount = "", amount = "-100,00")))
        val invalid = analysis.rows.single() as RowOutcome.Invalid
        assertTrue(RowErrorCode.INCOMPLETE_TRANSFER in invalid.errors)
    }

    @Test
    fun `blank lines are ignored and not counted`() {
        val analysis = analyze(listOf(row(description = "Pizza"), List(15) { "" }))
        assertEquals(1, analysis.totalRows)
    }

    @Test
    fun `a formula-guarded text field is stripped back on import`() {
        val analysis = analyze(listOf(row(description = "'=SUM(A1)", amount = "-5,00")))
        assertEquals("=SUM(A1)", analysis.importable.single().movement.description)
    }

    @Test
    fun `a category on a transfer is not created`() {
        val analysis = analyze(
            listOf(row(type = "Transfer", account = "Checking", toAccount = "Savings", amount = "-5,00", category = "Nope")),
        )
        assertNull(analysis.importable.single().movement.categoryName)
        assertTrue(analysis.newCategories.isEmpty())
    }

    @Test
    fun `a counterparty forces the exclusion from the statistics even without the flag`() {
        val analysis = analyze(listOf(row(amount = "-50,00", counterparty = "Luca", excluded = "")))
        val movement = analysis.importable.single().movement
        assertEquals("Luca", movement.counterparty)
        assertTrue(movement.isExcludedFromStats)
    }

    @Test
    fun `a repayment coming back in keeps its counterparty`() {
        val analysis = analyze(
            listOf(row(type = "Income", amount = "20,00", counterparty = " Luca ")),
        )
        val movement = analysis.importable.single().movement
        assertEquals(TransactionType.INCOME, movement.type)
        assertEquals("Luca", movement.counterparty)
        assertTrue(movement.isExcludedFromStats)
    }

    @Test
    fun `a counterparty on a transfer is dropped and reported`() {
        val analysis = analyze(
            listOf(
                row(
                    type = "Transfer", account = "Checking", toAccount = "Savings",
                    amount = "-100,00", counterparty = "Luca",
                ),
            ),
        )
        val importable = analysis.importable.single()
        assertNull(importable.movement.counterparty)
        assertFalse(importable.movement.isExcludedFromStats)
        assertTrue(RowAdjustmentCode.COUNTERPARTY_DROPPED in importable.adjustments)
    }

    @Test
    fun `the exclusion flag stands on its own without a counterparty`() {
        val analysis = analyze(listOf(row(amount = "-30,00", excluded = "Sì")))
        val movement = analysis.importable.single().movement
        assertNull(movement.counterparty)
        assertTrue(movement.isExcludedFromStats)
    }

    @Test
    fun `a refund is read on an income and normalized away on an expense`() {
        val analysis = analyze(
            listOf(
                row(type = "Income", amount = "30,00", description = "Reso", refund = "Yes"),
                row(type = "Expense", amount = "-30,00", description = "Spesa", refund = "Yes"),
            ),
        )
        val movements = analysis.importable.map { it.movement }
        assertTrue(movements.first().isRefund)
        assertFalse(movements.last().isRefund)
    }

    @Test
    fun `an unrecognized flag token never turns the flag on`() {
        val analysis = analyze(listOf(row(amount = "-30,00", excluded = "boh", refund = "boh")))
        val movement = analysis.importable.single().movement
        assertFalse(movement.isExcludedFromStats)
        assertFalse(movement.isRefund)
    }

    @Test
    fun `the counterparty does not change the duplicate signature`() {
        // The same movement exported before the column existed must still match.
        val signature = MovementSignature.of(
            LocalDate.of(2026, 7, 8), TransactionType.EXPENSE, BigDecimal("-50.00"), eur, "Checking", null, "Anticipo",
        )
        val analysis = analyze(
            listOf(row(amount = "-50,00", description = "Anticipo", counterparty = "Luca")),
            context(signatures = mapOf(signature to 1)),
        )
        assertEquals(0, analysis.importableCount)
        assertEquals(1, analysis.duplicateCount)
    }

    // --- A bank's statement against the ledger (ADR 67) ---

    private fun line(date: String, amount: String, description: String?, signature: String? = null) = LedgerLine(
        date = LocalDate.parse(date), accountName = "Checking", amount = BigDecimal(amount), currency = eur,
        description = description, label = description, signature = signature,
    )

    @Test
    fun `a row already recorded in other words is skipped, and imported when asked`() {
        val rows = listOf(
            row(date = "2026-07-10", description = "POS 08/07 CARTA 1234 PIZZERIA DA GINO", amount = "-12,50", category = "Eating out"),
            row(date = "2026-07-10", description = "POS LIBRERIA", amount = "-20,00"),
        )
        val context = context(ledger = listOf(line("2026-07-08", "-12.50", "Pizza")))

        val analysis = analyze(rows, context)
        assertEquals(1, analysis.importableCount)
        assertEquals(1, analysis.similarSkippedCount)
        assertEquals("Pizza", analysis.similar.single().match.label)
        // What only a skipped row would have needed is not created.
        assertEquals(emptyList<PendingCategory>(), analysis.newCategories)

        val chosen = analyze(rows, context, CsvImportOptions(importAnyway = setOf(1)))
        assertEquals(2, chosen.importableCount)
        assertEquals(0, chosen.similarSkippedCount)
        assertTrue(chosen.similar.single().isImported)

        assertEquals(2, analyze(rows, context, CsvImportOptions(skipSimilar = false)).importableCount)
    }

    @Test
    fun `a movement that answered for its exact row answers for no other`() {
        val signature = MovementSignature.of(
            LocalDate.of(2026, 7, 8), TransactionType.EXPENSE, BigDecimal("-12.50"), eur, "Checking", null, "Pizza",
        )
        val analysis = analyze(
            listOf(
                row(date = "2026-07-08", description = "Pizza", amount = "-12,50"),
                row(date = "2026-07-09", description = "POS BAR SPORT", amount = "-12,50"),
            ),
            context(signatures = mapOf(signature to 1), ledger = listOf(line("2026-07-08", "-12.50", "Pizza", signature))),
        )
        assertEquals(1, analysis.duplicateCount)
        assertEquals(0, analysis.similarSkippedCount)
        assertEquals(1, analysis.importableCount)
    }

    @Test
    fun `a row without a category takes the one its words were filed under`() {
        val filed = List(3) { FiledMovement(TransactionType.EXPENSE, "Esselunga", groceries.id) }
        val rows = listOf(
            row(description = "POS 08/07 ESSELUNGA MILANO", amount = "-45,00"),
            row(description = "POS 09/07 FERRAMENTA", amount = "-9,00"),
            row(description = "Esselunga", amount = "-5,00", counterparty = "Luca"),
        )

        val analysis = analyze(rows, context(filed = filed))
        assertEquals(listOf("Groceries", null, null), analysis.importable.map { it.movement.categoryName })
        assertEquals(mapOf("Groceries" to 1), analysis.suggestedCategories)

        val off = analyze(rows, context(filed = filed), CsvImportOptions(suggestCategories = false))
        assertEquals(listOf(null, null, null), off.importable.map { it.movement.categoryName })
        assertEquals(1, off.suggestedCount)
    }
}
