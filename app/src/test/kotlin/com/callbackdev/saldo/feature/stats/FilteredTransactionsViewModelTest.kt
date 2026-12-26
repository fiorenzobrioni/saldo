package com.callbackdev.saldo.feature.stats

import app.cash.turbine.test
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryTotal
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.model.ForeignCategoryDayTotal
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.rates.ConvertedAggregates
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.TagRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.usecase.ObserveConversionStateUseCase
import com.callbackdev.saldo.navigation.FilteredTransactionsRoute
import com.callbackdev.saldo.navigation.StatsCurrencies
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Currency

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class FilteredTransactionsViewModelTest {

    private val eur = Currency.getInstance("EUR")

    private val clock = Clock.fixed(
        Instant.parse("2026-07-10T10:15:00Z"),
        ZoneId.of("Europe/Rome"),
    )

    private val transactionRepository = mockk<TransactionRepository>()
    private val accountRepository = mockk<AccountRepository>()
    private val categoryRepository = mockk<CategoryRepository>()
    private val tagRepository = mockk<TagRepository>()
    private val userPreferences = mockk<UserPreferencesRepository>()
    private val observeConversionState = mockk<ObserveConversionStateUseCase>()

    private val checking = Account(
        id = 1L,
        name = "Checking",
        type = AccountType.CHECKING,
        currency = eur,
        initialBalance = BigDecimal.ZERO,
    )

    private val groceries = Category(
        id = 10L,
        name = "Groceries",
        type = CategoryType.EXPENSE,
        color = 0x66BB6A,
        icon = "shopping_cart",
    )

    private fun transaction(
        id: Long,
        day: LocalDate,
        amount: String = "-10.00",
        categoryId: Long? = groceries.id,
        accountId: Long = checking.id,
    ) = Transaction(
        id = id,
        type = TransactionType.EXPENSE,
        amount = BigDecimal(amount),
        currency = eur,
        accountId = accountId,
        timestamp = day.atTime(12, 0).toInstant(ZoneOffset.UTC),
        zoneOffset = ZoneOffset.UTC,
        categoryId = categoryId,
    )

    private fun viewModel(
        route: FilteredTransactionsRoute,
        transactions: List<Transaction>,
        conversion: ConversionState = ConversionState.INACTIVE,
        accounts: List<Account> = listOf(checking),
        tagged: Map<Long, Set<Long>> = emptyMap(),
    ): FilteredTransactionsViewModel {
        every { transactionRepository.observeTransactionsBetween(any(), any()) } returns
            flowOf(transactions)
        every { accountRepository.observeAccountsWithBalance() } returns
            flowOf(accounts.map { AccountWithBalance(it, BigDecimal.ZERO) })
        every { categoryRepository.observeCategories() } returns flowOf(listOf(groceries))
        every { tagRepository.observeTagAssignments() } returns flowOf(tagged)
        every { tagRepository.observeTags() } returns flowOf(listOf(Tag(id = 5L, name = "Holiday")))
        every { userPreferences.primaryCurrencyOverride } returns flowOf(null)
        every { observeConversionState() } returns flowOf(conversion)
        return FilteredTransactionsViewModel(
            route = route,
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            categoryRepository = categoryRepository,
            tagRepository = tagRepository,
            userPreferences = userPreferences,
            observeConversionState = observeConversionState,
            clock = clock,
            defaultDispatcher = UnconfinedTestDispatcher(),
        )
    }

    private fun julyRoute(categoryId: Long? = null, accountId: Long? = null) =
        FilteredTransactionsRoute(
            startEpochDay = LocalDate.of(2026, 7, 1).toEpochDay(),
            endEpochDayExclusive = LocalDate.of(2026, 8, 1).toEpochDay(),
            categoryId = categoryId,
            accountId = accountId,
        )

    /** The Dashboard's month card is the month of the statistics (ADR 66), and so is its list. */
    @Test
    fun `the dashboard's list counts like the statistics, a refund inside the expenses`() = runTest {
        val closed = checking.copy(id = 2L, name = "Closed", isArchived = true)
        val day = LocalDate.of(2026, 7, 5)
        val movements = listOf(
            transaction(id = 1L, day = day, amount = "-50.00"),
            transaction(id = 2L, day = day, accountId = closed.id),
            transaction(id = 3L, day = day, amount = "20.00").copy(type = TransactionType.INCOME, isRefund = true),
            transaction(id = 4L, day = day, amount = "900.00").copy(type = TransactionType.INCOME),
            transaction(id = 5L, day = day, amount = "-300.00")
                .copy(counterparty = "Luca", isExcludedFromStats = true),
        )

        val state = viewModel(
            route = julyRoute().copy(statsScope = true),
            transactions = movements,
            accounts = listOf(checking, closed),
        ).loaded()

        assertEquals(setOf(1L, 2L, 3L, 4L), state.days.flatMap { it.items }.map { it.id }.toSet())
        val total = state.totals.single()
        assertEquals(BigDecimal("-40.00"), total.expenses)
        assertEquals(BigDecimal("900.00"), total.incomes)
    }

    @Test
    fun `the installments open on the transfers into a loan, with their sum`() = runTest {
        val day = LocalDate.of(2026, 7, 5)
        val loan = checking.copy(id = 2L, name = "Mortgage", type = AccountType.LOAN, isArchived = true)
        val other = checking.copy(id = 3L, name = "Car", type = AccountType.LOAN)
        val savings = checking.copy(id = 4L, name = "Savings", type = AccountType.SAVINGS)
        fun transfer(id: Long, from: Long, to: Long, amount: String) =
            transaction(id = id, day = day, amount = amount, accountId = from, categoryId = null)
                .copy(type = TransactionType.TRANSFER, transferAccountId = to)
        val state = viewModel(
            route = julyRoute().copy(loanPayments = true),
            transactions = listOf(
                transfer(1L, from = checking.id, to = loan.id, amount = "-700.00"),
                transfer(2L, from = checking.id, to = savings.id, amount = "-200.00"),
                transfer(3L, from = other.id, to = loan.id, amount = "-900.00"),
                transfer(4L, from = savings.id, to = other.id, amount = "-50.00"),
                transaction(id = 5L, day = day),
            ),
            accounts = listOf(checking, loan, other, savings),
        ).loaded()

        assertEquals(setOf(1L, 4L), state.days.flatMap { it.items }.map { it.id }.toSet())
        val total = state.totals.single()
        assertEquals(BigDecimal("-750.00"), total.net)
        assertFalse(total.isSplit)
        assertTrue(state.isLoanPayments)
    }

    @Test
    fun `a tag opens on its spending, under its name`() = runTest {
        val day = LocalDate.of(2026, 7, 5)
        val state = viewModel(
            route = julyRoute().copy(statsScope = true, tagId = 5L),
            transactions = listOf(
                transaction(id = 1L, day = day),
                transaction(id = 2L, day = day),
                transaction(id = 3L, day = day, amount = "90.00").copy(type = TransactionType.INCOME),
            ),
            tagged = mapOf(1L to setOf(5L), 3L to setOf(5L)),
        ).loaded()

        assertEquals("Holiday", state.title)
        assertEquals(listOf(1L), state.days.flatMap { it.items }.map { it.id })
    }

    @Test
    fun `route window and category seed the filters and resolve the title`() = runTest {
        val inside = transaction(id = 1L, day = LocalDate.of(2026, 7, 5))
        val outsideWindow = transaction(id = 2L, day = LocalDate.of(2026, 6, 30))
        val otherCategory = transaction(id = 3L, day = LocalDate.of(2026, 7, 6), categoryId = 99L)
        val viewModel = viewModel(
            route = julyRoute(categoryId = groceries.id),
            transactions = listOf(inside, outsideWindow, otherCategory),
        )

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.isLoading) state = awaitItem()
            assertEquals("Groceries", state.title)
            assertEquals(listOf(1L), state.days.single().items.map { it.id })
            assertEquals(1, state.count)
            assertEquals(BigDecimal("-10.00"), state.totals.single().net)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a window matching nothing is flagged empty`() = runTest {
        val viewModel = viewModel(
            route = julyRoute(accountId = 42L),
            transactions = listOf(transaction(id = 1L, day = LocalDate.of(2026, 7, 5))),
        )

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.isLoading) state = awaitItem()
            assertTrue(state.isEmpty)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `stats scope drops excluded and foreign-currency rows like the queries do`() = runTest {
        val counted = transaction(id = 1L, day = LocalDate.of(2026, 7, 5))
        val excluded = transaction(id = 2L, day = LocalDate.of(2026, 7, 6))
            .copy(isExcludedFromStats = true)
        val foreign = transaction(id = 3L, day = LocalDate.of(2026, 7, 7))
            .copy(currency = Currency.getInstance("USD"))
        val viewModel = viewModel(
            route = julyRoute(categoryId = groceries.id).copy(statsScope = true),
            transactions = listOf(counted, excluded, foreign),
        )

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.isLoading) state = awaitItem()
            assertEquals(listOf(1L), state.days.flatMap { it.items }.map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** 1 EUR = 3 USD, so that a single rounding per movement would show. */
    private val conversion = ConversionState(
        enabled = true,
        rates = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 7, 1), BigDecimal("3")))),
    )

    private suspend fun FilteredTransactionsViewModel.loaded(): FilteredTransactionsUiState =
        uiState.first { !it.isLoading }

    @Test
    fun `with conversion on a slice lists the converted movements and totals like its figure`() = runTest {
        val day = LocalDate.of(2026, 7, 7)
        val usd = Currency.getInstance("USD")
        val rows = listOf(
            transaction(id = 1L, day = LocalDate.of(2026, 7, 5)),
            transaction(id = 2L, day = day, amount = "-0.50").copy(currency = usd),
            transaction(id = 3L, day = day, amount = "-0.50").copy(currency = usd),
            // No rate for it: the figure leaves it out, so does the list.
            transaction(id = 4L, day = day).copy(currency = Currency.getInstance("CHF")),
            transaction(id = 5L, day = day).copy(currency = usd, isExcludedFromStats = true),
        )

        val state = viewModel(julyRoute(categoryId = groceries.id).copy(statsScope = true), rows, conversion).loaded()

        assertEquals(setOf(1L, 2L, 3L), state.days.flatMap { it.items }.map { it.id }.toSet())
        // What the slice itself computes: the day's dollar converted once, not
        // twice 0.17.
        val slice = ConvertedAggregates.mergeCategoryTotals(
            base = listOf(CategoryTotal(groceries.id, BigDecimal("-10.00"), count = 1)),
            foreign = listOf(ForeignCategoryDayTotal(groceries.id, usd, day, BigDecimal("-1.00"), count = 2)),
            target = eur,
            rates = conversion.rates,
        ).value.single()
        val total = state.totals.single()
        assertEquals(BigDecimal("-10.33"), total.net)
        assertEquals(slice.total, total.net)
        assertEquals(eur, total.currency)
        assertTrue(total.isEstimated)
    }

    @Test
    fun `a foreign account opens on its movements, refunds netted`() = runTest {
        val usd = Currency.getInstance("USD")
        val dollars = checking.copy(id = 2L, name = "Dollars", currency = usd)
        val day = LocalDate.of(2026, 7, 7)
        fun dollar(id: Long, amount: String) =
            transaction(id = id, day = day, amount = amount, accountId = 2L).copy(currency = usd)
        val rows = listOf(
            dollar(1L, "-30.00"),
            dollar(2L, "3.00").copy(type = TransactionType.INCOME, isRefund = true),
            dollar(3L, "90.00").copy(type = TransactionType.INCOME),
        )

        val state = viewModel(
            route = julyRoute(accountId = 2L).copy(statsScope = true),
            transactions = rows,
            conversion = conversion,
            accounts = listOf(checking, checking.copy(id = 3L), dollars),
        ).loaded()

        assertEquals("Dollars", state.title)
        assertEquals(setOf(1L, 2L), state.days.flatMap { it.items }.map { it.id }.toSet())
        val total = state.totals.single()
        assertEquals(BigDecimal("-9.00"), total.expenses)
        assertEquals(0, total.incomes.signum())
        assertEquals(BigDecimal("-9.00"), total.net)
    }

    @Test
    fun `a month bar lists converted incomes too, and an all-euro one is no estimate`() = runTest {
        val usd = Currency.getInstance("USD")
        val spend = transaction(id = 1L, day = LocalDate.of(2026, 7, 5))
        val income = transaction(id = 2L, day = LocalDate.of(2026, 7, 6), amount = "90.00", categoryId = null)
            .copy(type = TransactionType.INCOME, currency = usd)
        val route = julyRoute().copy(statsScope = true)

        val mixed = viewModel(route, listOf(spend, income), conversion).loaded()
        assertEquals(2, mixed.count)
        assertEquals(BigDecimal("30.00"), mixed.totals.single().incomes)
        assertEquals(BigDecimal("-10.00"), mixed.totals.single().expenses)

        val euros = viewModel(route, listOf(spend), conversion).loaded()
        assertFalse(euros.totals.single().isEstimated)
    }

    @Test
    fun `each currency notice opens on the movements it counts, every currency on its own`() = runTest {
        val day = LocalDate.of(2026, 7, 7)
        val rows = listOf(
            transaction(id = 1L, day = day),
            transaction(id = 2L, day = day, amount = "-30.00").copy(currency = Currency.getInstance("USD")),
            transaction(id = 3L, day = day, amount = "-40.00").copy(currency = Currency.getInstance("ARS")),
        )
        suspend fun open(currencies: StatsCurrencies, conversion: ConversionState) = viewModel(
            route = julyRoute().copy(statsScope = true, currencies = currencies),
            transactions = rows,
            conversion = conversion,
        ).loaded()
        fun FilteredTransactionsUiState.ids() = days.flatMap { it.items }.map { it.id }.toSet()

        val converted = open(StatsCurrencies.CONVERTED, conversion)
        assertEquals(setOf(2L), converted.ids())
        assertTrue(converted.isOtherCurrencies)
        assertEquals("USD", converted.totals.single().currency.currencyCode)
        assertEquals(BigDecimal("-30.00"), converted.totals.single().net)
        assertFalse(converted.totals.single().isEstimated)

        assertEquals(setOf(3L), open(StatsCurrencies.LEFT_OUT, conversion).ids())
        // With conversion off nothing foreign is counted.
        assertEquals(setOf(2L, 3L), open(StatsCurrencies.LEFT_OUT, ConversionState.INACTIVE).ids())
    }

    @Test
    fun `stats-scoped account drill-down keeps spend rows only`() = runTest {
        val spend = transaction(id = 1L, day = LocalDate.of(2026, 7, 5))
        val refund = transaction(id = 2L, day = LocalDate.of(2026, 7, 6))
            .copy(type = TransactionType.INCOME, amount = BigDecimal("3.00"), isRefund = true)
        val pureIncome = transaction(id = 3L, day = LocalDate.of(2026, 7, 7))
            .copy(type = TransactionType.INCOME, amount = BigDecimal("500.00"))
        val adjustment = transaction(id = 4L, day = LocalDate.of(2026, 7, 8))
            .copy(type = TransactionType.ADJUSTMENT, categoryId = null)
        val viewModel = viewModel(
            route = julyRoute(accountId = checking.id).copy(statsScope = true),
            transactions = listOf(spend, refund, pureIncome, adjustment),
        )

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.isLoading) state = awaitItem()
            assertEquals(listOf(1L, 2L), state.days.flatMap { it.items }.map { it.id }.sorted())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `uncategorized drill-down keeps only rows without a category`() = runTest {
        val uncategorized = transaction(id = 1L, day = LocalDate.of(2026, 7, 5), categoryId = null)
        val categorized = transaction(id = 2L, day = LocalDate.of(2026, 7, 6))
        val viewModel = viewModel(
            route = julyRoute().copy(statsScope = true, uncategorizedOnly = true),
            transactions = listOf(uncategorized, categorized),
        )

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.isLoading) state = awaitItem()
            assertTrue(state.isUncategorized)
            assertEquals(listOf(1L), state.days.flatMap { it.items }.map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }
}
