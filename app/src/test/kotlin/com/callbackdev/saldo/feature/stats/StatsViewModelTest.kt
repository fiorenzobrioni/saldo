package com.callbackdev.saldo.feature.stats

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountTotal
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryTotal
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.CurrencyMovementCount
import com.callbackdev.saldo.core.domain.model.MonthlyTotal
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.TagSpendDayTotal
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.TagRepository
import com.callbackdev.saldo.core.domain.usecase.ObserveBalanceHistoryUseCase
import com.callbackdev.saldo.core.domain.usecase.ObserveConversionStateUseCase
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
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
import java.time.YearMonth
import java.time.ZoneId
import java.util.Currency

@ExtendWith(MainDispatcherExtension::class)
class StatsViewModelTest {

    private val eur = Currency.getInstance("EUR")

    private val clock = Clock.fixed(
        Instant.parse("2026-07-10T10:15:00Z"),
        ZoneId.of("Europe/Rome"),
    )

    private val accountRepository = mockk<AccountRepository>()
    private val userPreferences = mockk<UserPreferencesRepository>()
    private val transactionRepository = mockk<TransactionRepository>()
    private val categoryRepository = mockk<CategoryRepository>()
    private val tagRepository = mockk<TagRepository>()
    private val balanceHistory = mockk<ObserveBalanceHistoryUseCase>()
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
    private val transport = Category(
        id = 11L,
        name = "Transport",
        type = CategoryType.EXPENSE,
        color = 0x42A5F5,
        icon = "commute",
    )

    private fun viewModel(
        categoryTotals: List<CategoryTotal> = emptyList(),
        accountTotals: List<AccountTotal> = emptyList(),
        monthlyTotals: List<MonthlyTotal> = emptyList(),
        accounts: List<Account> = listOf(checking),
        currencyOverride: Currency? = null,
        expectedCurrency: Currency = eur,
        otherCurrencyCount: Int = 0,
        otherCurrencies: List<CurrencyMovementCount> =
            if (otherCurrencyCount > 0) listOf(CurrencyMovementCount("USD", otherCurrencyCount)) else emptyList(),
        conversion: ConversionState = ConversionState.INACTIVE,
        tagDays: List<TagSpendDayTotal> = emptyList(),
        tags: List<Tag> = emptyList(),
        loanDays: List<SpendDayTotal> = emptyList(),
        hasStatistics: Boolean = categoryTotals.isNotEmpty() || accountTotals.isNotEmpty() || monthlyTotals.isNotEmpty(),
    ): StatsViewModel {
        every { transactionRepository.observeHasStatistics(any()) } returns flowOf(hasStatistics)
        every {
            transactionRepository.observeOtherCurrencyCounts(any(), any(), expectedCurrency)
        } returns flowOf(otherCurrencies)
        every { transactionRepository.observeForeignCategoryTotals(any(), any(), any()) } returns flowOf(emptyList())
        every { transactionRepository.observeForeignAccountSpendTotals(any(), any(), any()) } returns
            flowOf(emptyList())
        every { transactionRepository.observeForeignMonthlyTotals(any(), any(), any()) } returns flowOf(emptyList())
        every { transactionRepository.observeTagSpendByCurrencyDay(any(), any()) } returns flowOf(tagDays)
        every { tagRepository.observeTags() } returns flowOf(tags)
        every { transactionRepository.observeLoanPaymentsByCurrencyDay(any(), any()) } returns flowOf(loanDays)
        every { observeConversionState() } returns flowOf(conversion)
        every { accountRepository.observeAccountsWithBalance() } returns
            flowOf(accounts.map { AccountWithBalance(it, BigDecimal.ZERO) })
        every { userPreferences.primaryCurrencyOverride } returns flowOf(currencyOverride)
        every { transactionRepository.observeCategoryTotals(any(), any(), expectedCurrency) } returns
            flowOf(categoryTotals)
        every { transactionRepository.observeAccountSpendTotals(any(), any(), expectedCurrency) } returns
            flowOf(accountTotals)
        every { transactionRepository.observeMonthlyTotals(any(), any(), expectedCurrency) } returns
            flowOf(monthlyTotals)
        every { balanceHistory(expectedCurrency, any(), any(), any()) } returns flowOf(emptyList())
        every { categoryRepository.observeCategories() } returns
            flowOf(listOf(groceries, transport))
        return StatsViewModel(
            accountRepository = accountRepository,
            userPreferences = userPreferences,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            tagRepository = tagRepository,
            observeBalanceHistory = balanceHistory,
            observeConversionState = observeConversionState,
            clock = clock,
        )
    }

    private suspend fun ReceiveTurbine<StatsUiState>.loaded(): StatsUiState {
        var state = awaitItem()
        while (state.isLoading) state = awaitItem()
        return state
    }

    @Test
    fun `explicit currency override drives every stats query`() = runTest {
        val usd = Currency.getInstance("USD")
        val viewModel = viewModel(currencyOverride = usd, expectedCurrency = usd)

        viewModel.uiState.test {
            val state = loaded()
            // The mocks above only answer for USD: reaching a loaded state
            // proves every query ran with the override, not the plurality.
            assertEquals(usd, state.currency)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `slices carry BigDecimal percentages of the period spend, biggest first`() = runTest {
        val viewModel = viewModel(
            categoryTotals = listOf(
                CategoryTotal(groceries.id, BigDecimal("-25.00"), count = 3),
                CategoryTotal(transport.id, BigDecimal("-75.00"), count = 1),
            ),
        )

        viewModel.uiState.test {
            val state = loaded()
            assertEquals(listOf("Transport", "Groceries"), state.slices.map { it.category?.name })
            assertEquals(listOf(75, 25), state.slices.map { it.percent })
            assertEquals(BigDecimal("100.00"), state.periodSpendTotal)
            assertTrue(state.hasData)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `uncategorized spend becomes its own slice and counts in the center total`() = runTest {
        val viewModel = viewModel(
            categoryTotals = listOf(
                CategoryTotal(groceries.id, BigDecimal("-60.00"), count = 2),
                CategoryTotal(null, BigDecimal("-40.00"), count = 1),
            ),
        )

        viewModel.uiState.test {
            val state = loaded()
            assertEquals(BigDecimal("100.00"), state.periodSpendTotal)
            val uncategorized = state.slices.single { it.category == null }
            assertEquals(BigDecimal("40.00"), uncategorized.amount)
            assertEquals(40, uncategorized.percent)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the installments are beside their month's figures and in none of them`() = runTest {
        val viewModel = viewModel(
            monthlyTotals = listOf(MonthlyTotal(YearMonth.of(2026, 6), BigDecimal("-300.00"), BigDecimal("2000.00"))),
            loanDays = listOf(
                SpendDayTotal(eur, LocalDate.of(2026, 6, 1), BigDecimal("-700.00")),
                SpendDayTotal(eur, LocalDate.of(2026, 6, 20), BigDecimal("-50.00")),
                SpendDayTotal(Currency.getInstance("USD"), LocalDate.of(2026, 6, 20), BigDecimal("-9.00")),
            ),
        )

        viewModel.uiState.test {
            val state = loaded()
            val june = state.monthlyTotals.single { it.month == YearMonth.of(2026, 6) }
            assertEquals(BigDecimal("750.00"), june.loanPayments.amount)
            assertEquals(BigDecimal("300.00"), june.expense)
            assertEquals(BigDecimal("2000.00"), june.income)
            assertTrue(state.hasLoanPayments)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `each tag is a share of the whole spend, refunds netted, foreign days only when converted`() = runTest {
        val usd = Currency.getInstance("USD")
        val day = LocalDate.of(2026, 7, 5)
        fun spent(tag: Long, amount: String, currency: Currency = eur) =
            TagSpendDayTotal(tag, SpendDayTotal(currency, day, BigDecimal(amount)))
        val viewModel = viewModel(
            categoryTotals = listOf(CategoryTotal(groceries.id, BigDecimal("-200.00"), count = 3)),
            tags = listOf(Tag(id = 1L, name = "Holiday"), Tag(id = 2L, name = "Work"), Tag(id = 3L, name = "Returned")),
            tagDays = listOf(
                spent(1L, "-40.00"), spent(1L, "-30.00", usd),
                spent(2L, "-100.00"), spent(2L, "20.00"),
                spent(3L, "15.00"),
                // Its tag is gone from the list: nothing to show.
                spent(9L, "-10.00"),
            ),
        )

        viewModel.uiState.test {
            val spends = loaded().tagSpends
            assertEquals(listOf("Work", "Holiday"), spends.map { it.tag.name })
            assertEquals(listOf(40, 20), spends.map { it.percent })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a category net-refunded above zero is not a slice`() = runTest {
        val viewModel = viewModel(
            categoryTotals = listOf(
                CategoryTotal(groceries.id, BigDecimal("-40.00"), count = 2),
                // Refund larger than the period's expenses: positive net.
                CategoryTotal(transport.id, BigDecimal("15.00"), count = 2),
            ),
        )

        viewModel.uiState.test {
            val state = loaded()
            assertEquals(listOf("Groceries"), state.slices.map { it.category?.name })
            assertEquals(listOf(100), state.slices.map { it.percent })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `monthly points cover a fixed 12-month axis, zero-filled and clamped`() = runTest {
        val viewModel = viewModel(
            monthlyTotals = listOf(
                MonthlyTotal(YearMonth.of(2026, 6), BigDecimal("-80.00"), BigDecimal("120.00")),
                // Refund-heavy month: positive expense sum, clamped to zero.
                MonthlyTotal(YearMonth.of(2026, 5), BigDecimal("12.00"), BigDecimal.ZERO),
            ),
        )

        viewModel.uiState.test {
            val state = loaded()
            assertEquals(12, state.monthlyTotals.size)
            assertEquals(YearMonth.of(2025, 8), state.monthlyTotals.first().month)
            assertEquals(YearMonth.of(2026, 7), state.monthlyTotals.last().month)

            val june = state.monthlyTotals.single { it.month == YearMonth.of(2026, 6) }
            assertEquals(BigDecimal("80.00"), june.expense)
            assertEquals(BigDecimal("120.00"), june.income)

            val may = state.monthlyTotals.single { it.month == YearMonth.of(2026, 5) }
            assertEquals(BigDecimal.ZERO, may.expense)

            val empty = state.monthlyTotals.single { it.month == YearMonth.of(2026, 1) }
            assertEquals(BigDecimal.ZERO, empty.expense)
            assertEquals(BigDecimal.ZERO, empty.income)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `accounts are shares of what was spent, like the categories`() = runTest {
        val savings = checking.copy(id = 2L, name = "Savings")
        val viewModel = viewModel(
            accountTotals = listOf(
                AccountTotal(checking.id, BigDecimal("-200.00"), count = 5),
                AccountTotal(savings.id, BigDecimal("-50.00"), count = 1),
            ),
            accounts = listOf(checking, savings),
        )

        viewModel.uiState.test {
            val state = loaded()
            assertEquals(listOf("Checking", "Savings"), state.accountSpends.map { it.account.name })
            assertEquals(listOf(0.8f, 0.2f), state.accountSpends.map { it.fraction })
            assertEquals(listOf(80, 20), state.accountSpends.map { it.percent })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `period selection anchors month and year on today and steps back`() = runTest {
        val viewModel = viewModel()

        viewModel.uiState.test {
            var state = loaded()
            assertEquals(StatsPeriod.Month(YearMonth.of(2026, 7)), state.period)

            viewModel.previousPeriod()
            state = awaitItem()
            assertEquals(StatsPeriod.Month(YearMonth.of(2026, 6)), state.period)

            viewModel.selectYearMode()
            state = awaitItem()
            assertEquals(StatsPeriod.Year(2026), state.period)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** An old ledger, just imported: the period selector is the only way to it. */
    @Test
    fun `movements older than the trend and the period are data all the same`() = runTest {
        val viewModel = viewModel(hasStatistics = true)

        viewModel.uiState.test {
            val state = loaded()
            assertFalse(state.isEmpty)
            assertTrue(state.isTrendEmpty)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `no data anywhere flags the empty state`() = runTest {
        val viewModel = viewModel()

        viewModel.uiState.test {
            val state = loaded()
            assertTrue(state.isEmpty)
            assertFalse(state.hasData)
            // Nothing at all, in any currency: no notice to show either.
            assertFalse(state.showsOtherCurrencyNotice)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `movements in other currencies surface as a notice next to the figures`() = runTest {
        val viewModel = viewModel(
            categoryTotals = listOf(CategoryTotal(groceries.id, BigDecimal("-40.00"), 2)),
            otherCurrencyCount = 3,
        )

        viewModel.uiState.test {
            val state = loaded()
            assertEquals(3, state.otherCurrencyCount)
            assertTrue(state.showsOtherCurrencyNotice)
            // The charts themselves stay scoped to the primary currency.
            assertEquals(eur, state.currency)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the euro is converted, not left out, when the primary currency is another`() = runTest {
        val usd = Currency.getInstance("USD")
        val viewModel = viewModel(
            currencyOverride = usd,
            expectedCurrency = usd,
            otherCurrencies = listOf(CurrencyMovementCount("EUR", 4), CurrencyMovementCount("ARS", 1)),
            conversion = ConversionState(
                enabled = true,
                rates = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 7, 1), BigDecimal("1.1")))),
            ),
        )

        viewModel.uiState.test {
            val state = loaded()
            assertEquals(4, state.convertedCurrencyCount)
            assertEquals(1, state.otherCurrencyCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a period holding only other currencies is empty but still explains itself`() = runTest {
        val viewModel = viewModel(otherCurrencyCount = 2)

        viewModel.uiState.test {
            val state = loaded()
            // The worst version of this bug: "you recorded nothing this month"
            // on a month with two movements in it.
            assertTrue(state.isEmpty)
            assertTrue(state.showsOtherCurrencyNotice)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a single-currency ledger shows no notice`() = runTest {
        val viewModel = viewModel(
            categoryTotals = listOf(CategoryTotal(groceries.id, BigDecimal("-40.00"), 2)),
            otherCurrencyCount = 0,
        )

        viewModel.uiState.test {
            assertFalse(loaded().showsOtherCurrencyNotice)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
