package com.callbackdev.saldo.feature.widget

import com.callbackdev.saldo.core.common.applock.AppLockRepository
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.usecase.ObserveBudgetProgressUseCase
import com.callbackdev.saldo.core.domain.usecase.ObserveConversionStateUseCase
import com.callbackdev.saldo.core.domain.usecase.ObserveSafeToSpendUseCase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Currency

/** What the cards read, through the real use cases (ADR 54, 59 and 61). */
class WidgetDataLoaderTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val usd: Currency = Currency.getInstance("USD")

    // A Wednesday: the week began on July 13th.
    private val clock: Clock = Clock.fixed(Instant.parse("2026-07-15T09:00:00Z"), ZoneId.of("Europe/Rome"))

    /** 400.00 € on July 2nd and 80.00 $ this week; one euro is two dollars. */
    private val spend = listOf(
        SpendDayTotal(eur, LocalDate.of(2026, 7, 2), BigDecimal("-400.00")),
        SpendDayTotal(usd, LocalDate.of(2026, 7, 14), BigDecimal("-80.00")),
    )

    /** Spent on an account left out of the budget. */
    private val outOfBudget = SpendDayTotal(eur, LocalDate.of(2026, 7, 14), BigDecimal("-5.00"))
    private val rates = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 7, 1), BigDecimal("2"))))

    private fun loader(budgetCurrency: Currency): WidgetDataLoader {
        val accounts = mockk<AccountRepository>()
        val transactions = mockk<TransactionRepository>()
        val rules = mockk<RecurringRuleRepository>()
        val budgets = mockk<BudgetRepository>()
        val categories = mockk<CategoryRepository>()
        val preferences = mockk<UserPreferencesRepository>()
        val appLock = mockk<AppLockRepository>()
        val conversion = mockk<ObserveConversionStateUseCase>()
        val checking = Account(
            id = 1L,
            name = "Checking",
            type = AccountType.CHECKING,
            currency = eur,
            initialBalance = BigDecimal.ZERO,
        )
        val weekly = Budget(
            id = 1L,
            categoryId = null,
            amount = BigDecimal("100.00"),
            currency = budgetCurrency,
            periodRule = BudgetPeriodRule(BudgetPeriodType.WEEK, 1),
        )
        every { accounts.observeAccountsWithBalance() } returns
            flowOf(listOf(AccountWithBalance(checking, BigDecimal.ZERO)))
        every { transactions.observeSpendByCurrencyDay(any(), any()) } returns flowOf(spend)
        // The month counts what the statistics do, an account out of the budget included (ADR 66).
        every { transactions.observeStatsSpendByCurrencyDay(any(), any()) } returns flowOf(spend + outOfBudget)
        every { transactions.observePendingTransactions() } returns flowOf(emptyList())
        every { transactions.observeTransactionsFrom(any()) } returns flowOf(emptyList())
        every { rules.observeRulesInForce() } returns flowOf(emptyList())
        every { budgets.observeBudgets() } returns flowOf(listOf(weekly))
        every { categories.observeCategories() } returns flowOf(emptyList())
        every { preferences.primaryCurrencyOverride } returns flowOf(eur)
        every { appLock.lockEnabled } returns flowOf(false)
        every { conversion() } returns flowOf(ConversionState(enabled = true, rates = rates))
        return WidgetDataLoader(
            accountRepository = accounts,
            transactionRepository = transactions,
            recurringRuleRepository = rules,
            userPreferences = preferences,
            appLockRepository = appLock,
            observeConversionState = conversion,
            observeBudgetProgress = ObserveBudgetProgressUseCase(budgets, transactions, categories, clock),
            observeSafeToSpend = ObserveSafeToSpendUseCase(budgets, transactions, rules, accounts, clock),
            clock = clock,
        )
    }

    @Test
    fun `a budget keeps its own period, and the month its own spend`() = runTest {
        val data = loader(budgetCurrency = eur).load()

        assertEquals(LocalDate.of(2026, 7, 13), data.overall?.period?.start)
        assertEquals(0, BigDecimal("40").compareTo(data.overall?.spent))
        assertEquals(0, BigDecimal("60").compareTo(data.safe?.remaining))
        assertEquals(0, BigDecimal("445").compareTo(data.month.spent.amount))
        assertTrue(data.month.spent.estimated)
    }

    @Test
    fun `the month's days run from the 1st through today`() = runTest {
        val days = loader(budgetCurrency = eur).load().month.days

        assertEquals(15, days.size)
        assertEquals(0, BigDecimal("400").compareTo(days[1]))
        assertEquals(0, BigDecimal("45").compareTo(days[13]))
        assertEquals(0, BigDecimal.ZERO.compareTo(days[14]))
    }

    @Test
    fun `an overall budget in another currency keeps its own, and is not safe to spend in the card's`() = runTest {
        val data = loader(budgetCurrency = usd).load()

        // 80.00 $ this week, never the month's 445 with a $ sign.
        assertEquals(usd, data.overall?.currency)
        assertEquals(0, BigDecimal("80").compareTo(data.overall?.spent))
        assertNull(data.safe)
        assertEquals(eur, data.currency)
        assertEquals(0, BigDecimal("445").compareTo(data.month.spent.amount))
    }
}
