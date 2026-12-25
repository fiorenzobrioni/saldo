package com.callbackdev.saldo.feature.transactions.importer

import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.TagRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRunner
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Currency

/** The write phase: names of the file resolved to the right account and category ids. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsCsvImporterCommitTest {

    private val eur = Currency.getInstance("EUR")
    private val usd = Currency.getInstance("USD")

    private fun account(id: Long, currency: Currency, archived: Boolean = false) = Account(
        id = id, name = "Cash", type = AccountType.CASH, currency = currency,
        initialBalance = BigDecimal.ZERO, isArchived = archived,
    )

    private fun category(id: Long, type: CategoryType) =
        Category(id = id, name = "Other", type = type, color = 0, icon = "x")

    private fun movement(
        type: TransactionType,
        currency: Currency = eur,
        category: String? = null,
        isRefund: Boolean = false,
        transferCurrency: Currency? = null,
    ) = PendingMovement(
        type = type, date = LocalDate.of(2026, 7, 8), amount = BigDecimal("-1.00"), currency = currency,
        accountName = "Cash", toAccountName = transferCurrency?.let { "Cash" },
        transferAmount = transferCurrency?.let { BigDecimal.ONE }, transferCurrency = transferCurrency,
        categoryName = category, description = null, note = null, tagNames = emptyList(), counterparty = null,
        isExcludedFromStats = false, isRefund = isRefund, signature = "",
    )

    private suspend fun commit(
        movements: List<PendingMovement>,
        newAccounts: List<PendingAccount> = emptyList(),
        accounts: List<Account> = listOf(account(3L, eur), account(1L, eur, archived = true), account(2L, usd)),
    ): List<Transaction> {
        val written = mutableListOf<Transaction>()
        val transactions = mockk<TransactionRepository> { coEvery { upsert(capture(written)) } returns 1L }
        val importer = TransactionsCsvImporter(
            context = mockk(),
            accountRepository = mockk<AccountRepository> {
                every { observeAccountsWithBalance() } returns
                    flowOf(accounts.map { AccountWithBalance(it, BigDecimal.ZERO) })
                coEvery { upsert(any()) } returns 50L
            },
            categoryRepository = mockk<CategoryRepository> {
                every { observeCategories() } returns
                    flowOf(listOf(category(10L, CategoryType.EXPENSE), category(11L, CategoryType.INCOME)))
            },
            tagRepository = mockk<TagRepository> { every { observeTags() } returns flowOf(emptyList()) },
            transactionRepository = transactions,
            transactionRunner = object : TransactionRunner {
                override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
            },
            userPreferences = mockk(),
            analyzer = mockk(),
            mappingStore = mockk(),
            clock = Clock.fixed(Instant.parse("2026-07-08T10:00:00Z"), ZoneId.of("Europe/Rome")),
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        importer.commit(
            CsvImportAnalysis(
                rows = movements.mapIndexed { index, movement -> RowOutcome.Importable(index + 1, movement, emptyList()) },
                newAccounts = newAccounts,
                newCategories = emptyList(),
                newTags = emptyList(),
            ),
            CsvImportOptions(),
        )
        return written
    }

    @Test
    fun `accounts sharing a name are told apart by currency, the one in use first`() = runTest {
        val written = commit(
            listOf(
                movement(TransactionType.EXPENSE, eur),
                movement(TransactionType.EXPENSE, usd),
                movement(TransactionType.TRANSFER, eur, transferCurrency = usd),
            ),
        )

        assertEquals(listOf(3L, 2L, 3L), written.map { it.accountId })
        assertEquals(2L, written.last().transferAccountId)
    }

    @Test
    fun `a created account receives its movements`() = runTest {
        val written = commit(
            listOf(movement(TransactionType.EXPENSE, eur)),
            newAccounts = listOf(PendingAccount("cash", eur)),
            accounts = emptyList(),
        )

        assertEquals(50L, written.single().accountId)
    }

    @Test
    fun `categories sharing a name are told apart by the side of the ledger`() = runTest {
        val written = commit(
            listOf(
                movement(TransactionType.EXPENSE, category = "other"),
                movement(TransactionType.INCOME, category = "Other"),
                movement(TransactionType.INCOME, category = "Other", isRefund = true),
            ),
        )

        assertEquals(listOf(10L, 11L, 10L), written.map { it.categoryId })
    }
}
