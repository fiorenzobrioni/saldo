package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetCarryOver
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Currency

class ObserveSafeToSpendUseCaseTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val zone: ZoneId = ZoneId.of("Europe/Rome")

    // Fixed "now" = 12 July 2026: 20 days left in the month, today included.
    private val clock: Clock = Clock.fixed(Instant.parse("2026-07-12T09:00:00Z"), zone)

    private val budgetRepository = mockk<BudgetRepository>()
    private val transactionRepository = mockk<TransactionRepository>()
    private val recurringRuleRepository = mockk<RecurringRuleRepository>()
    private val accountRepository = mockk<AccountRepository>()

    /** The `[start, end)` window the spend leg was asked for, captured per run. */
    private val spendWindow = mutableListOf<LocalDate>()

    private fun useCase(
        budgets: List<Budget> = listOf(overallBudget("500.00")),
        totalSpend: BigDecimal = BigDecimal.ZERO,
        closedSpend: List<SpendDayTotal> = emptyList(),
        pending: List<Transaction> = emptyList(),
        future: List<Transaction> = emptyList(),
        rules: List<RecurringRule> = emptyList(),
        accounts: List<AccountWithBalance> = emptyList(),
        clock: Clock = this.clock,
    ): ObserveSafeToSpendUseCase {
        every { budgetRepository.observeBudgets() } returns flowOf(budgets)
        every {
            transactionRepository.observeSpendByCurrencyDay(capture(spendWindow), capture(spendWindow))
        } returns flowOf(closedSpend + SpendDayTotal(eur, LocalDate.now(clock), totalSpend))
        every { transactionRepository.observePendingTransactions() } returns flowOf(pending)
        every { transactionRepository.observeTransactionsFrom(any()) } returns flowOf(future)
        every { recurringRuleRepository.observeRulesInForce() } returns flowOf(rules)
        every { accountRepository.observeAccountsWithBalance() } returns flowOf(accounts)
        return ObserveSafeToSpendUseCase(
            budgetRepository = budgetRepository,
            transactionRepository = transactionRepository,
            recurringRuleRepository = recurringRuleRepository,
            accountRepository = accountRepository,
            clock = clock,
        )
    }

    private fun account(id: Long, includedInBudget: Boolean) = AccountWithBalance(
        account = Account(
            id = id,
            name = "Account $id",
            type = AccountType.CHECKING,
            currency = eur,
            initialBalance = BigDecimal.ZERO,
            isIncludedInBudget = includedInBudget,
        ),
        balance = BigDecimal.ZERO,
    )

    private fun overallBudget(amount: String) =
        Budget(id = 1L, categoryId = null, amount = BigDecimal(amount), currency = eur)

    private fun pendingExpense(
        amount: String,
        day: LocalDate = LocalDate.of(2026, 7, 10),
        currency: Currency = eur,
        type: TransactionType = TransactionType.EXPENSE,
    ) = Transaction(
        type = type,
        amount = BigDecimal(amount),
        currency = currency,
        accountId = 1L,
        timestamp = LocalDateTime.of(day, java.time.LocalTime.NOON).toInstant(ZoneOffset.UTC),
        zoneOffset = ZoneOffset.UTC,
        isPending = true,
        recurringRuleId = 9L,
    )

    /** A confirmed expense already dated in the future (ADR 36). */
    private fun futureExpense(
        amount: String,
        day: LocalDate,
        accountId: Long = 1L,
        type: TransactionType = TransactionType.EXPENSE,
    ) = Transaction(
        type = type,
        amount = BigDecimal(amount),
        currency = eur,
        accountId = accountId,
        timestamp = LocalDateTime.of(day, java.time.LocalTime.NOON).toInstant(ZoneOffset.UTC),
        zoneOffset = ZoneOffset.UTC,
    )

    private fun monthlyExpenseRule(amount: String, dayOfMonth: Int) = RecurringRule(
        id = 5L,
        name = "Netflix",
        type = TransactionType.EXPENSE,
        currency = eur,
        accountId = 1L,
        frequency = RecurrenceFrequency.MONTHLY,
        startDate = LocalDate.of(2026, 1, dayOfMonth),
        amount = BigDecimal(amount),
        dayOfReference = dayOfMonth,
    )

    @Test
    fun `null without an overall budget in the currency`() = runTest {
        assertNull(useCase(budgets = emptyList()).invoke(eur).first())
        assertNull(
            useCase(
                budgets = listOf(
                    Budget(id = 2L, categoryId = 7L, amount = BigDecimal.TEN, currency = eur),
                ),
            ).invoke(eur).first(),
        )
    }

    @Test
    fun `remaining subtracts spend, pending and upcoming exactly once`() = runTest {
        val safeToSpend = useCase(
            totalSpend = BigDecimal("-200.00"),
            // The generated-but-pending charge: excluded from spend, behind the
            // generation floor, so only pendingCommitted may carry it.
            pending = listOf(pendingExpense("-30.00")),
            rules = listOf(
                monthlyExpenseRule("30.00", dayOfMonth = 10)
                    .copy(lastGeneratedDate = LocalDate.of(2026, 7, 10)),
                monthlyExpenseRule("15.00", dayOfMonth = 25).copy(id = 6L),
            ),
        ).invoke(eur).first()!!

        assertEquals(BigDecimal("200.00"), safeToSpend.spent)
        assertEquals(BigDecimal("30.00"), safeToSpend.pendingCommitted)
        // Only the charge still ahead (the 25th); the generated one is not re-counted.
        assertEquals(BigDecimal("15.00"), safeToSpend.upcomingRecurring)
        // 500 - 200 - 30 - 15
        assertEquals(BigDecimal("255.00"), safeToSpend.remaining)
        assertEquals(20, safeToSpend.daysLeft)
        // 255 / 20 = 12.75, floored at currency scale.
        assertEquals(BigDecimal("12.75"), safeToSpend.perDay)
    }

    @Test
    fun `the spend leg stops at the end of today, not at the end of the month`() = runTest {
        useCase(totalSpend = BigDecimal("-200.00")).invoke(eur).first()

        // 12 July 2026 in Europe/Rome: the window is [1 July, 13 July).
        assertEquals(LocalDate.of(2026, 7, 1), spendWindow[0])
        assertEquals(LocalDate.of(2026, 7, 13), spendWindow[1])
    }

    @Test
    fun `a confirmed expense dated later this month is committed, not spent`() = runTest {
        val safeToSpend = useCase(
            totalSpend = BigDecimal("-200.00"),
            future = listOf(
                futureExpense("-80.00", day = LocalDate.of(2026, 7, 25)),
                // Next month's bill is not this month's commitment.
                futureExpense("-60.00", day = LocalDate.of(2026, 8, 2)),
                // Incomes and transfers dated ahead are not spending.
                futureExpense("300.00", day = LocalDate.of(2026, 7, 27), type = TransactionType.INCOME),
            ),
        ).invoke(eur).first()!!

        assertEquals(BigDecimal("200.00"), safeToSpend.spent)
        assertEquals(BigDecimal("80.00"), safeToSpend.futureCommitted)
        // 500 - 200 - 80
        assertEquals(BigDecimal("220.00"), safeToSpend.remaining)
    }

    @Test
    fun `a movement written in another timezone is committed in the month of its own day`() = runTest {
        // 21:00 on July 31st in New York is already August in Rome, and 05:00
        // on August 1st in Tokyo is still July there: each keeps its own day.
        fun written(amount: String, at: LocalDateTime, offset: ZoneOffset) =
            futureExpense(amount, at.toLocalDate()).copy(timestamp = at.toInstant(offset), zoneOffset = offset)
        val safeToSpend = useCase(
            future = listOf(
                written("-40.00", LocalDateTime.of(2026, 7, 31, 21, 0), ZoneOffset.ofHours(-4)),
                written("-90.00", LocalDateTime.of(2026, 8, 1, 5, 0), ZoneOffset.ofHours(9)),
            ),
        ).invoke(eur).first()!!

        assertEquals(BigDecimal("40.00"), safeToSpend.futureCommitted)
    }

    @Test
    fun `a future expense on a budget-excluded account does not count`() = runTest {
        val safeToSpend = useCase(
            future = listOf(futureExpense("-80.00", day = LocalDate.of(2026, 7, 25), accountId = 2L)),
            accounts = listOf(account(id = 2L, includedInBudget = false)),
        ).invoke(eur).first()!!

        assertEquals(BigDecimal.ZERO, safeToSpend.futureCommitted)
        assertEquals(BigDecimal("500.00"), safeToSpend.remaining)
    }

    @Test
    fun `an expense out of the statistics is not committed, as it is not spend`() = runTest {
        // A loan to a person (ADR 34) leaves the account, never the budget.
        val safeToSpend = useCase(
            pending = listOf(pendingExpense("-30.00").copy(isExcludedFromStats = true)),
            future = listOf(
                futureExpense("-80.00", day = LocalDate.of(2026, 7, 25)).copy(isExcludedFromStats = true),
            ),
        ).invoke(eur).first()!!

        assertEquals(0, safeToSpend.pendingCommitted.signum())
        assertEquals(0, safeToSpend.futureCommitted.signum())
        assertEquals(BigDecimal("500.00"), safeToSpend.remaining)
    }

    @Test
    fun `per day floors instead of rounding up`() = runTest {
        val safeToSpend = useCase(totalSpend = BigDecimal("-400.01")).invoke(eur).first()!!

        // 99.99 / 20 = 4.9995 -> 4.99, never 5.00.
        assertEquals(BigDecimal("4.99"), safeToSpend.perDay)
    }

    @Test
    fun `negative remaining keeps the figure and drops the per day`() = runTest {
        val safeToSpend = useCase(totalSpend = BigDecimal("-620.00")).invoke(eur).first()!!

        assertEquals(BigDecimal("-120.00"), safeToSpend.remaining)
        assertNull(safeToSpend.perDay)
    }

    @Test
    fun `pending in other currencies, months or types does not count`() = runTest {
        val usd = Currency.getInstance("USD")
        val safeToSpend = useCase(
            pending = listOf(
                pendingExpense("-10.00", currency = usd),
                pendingExpense("-10.00", day = LocalDate.of(2026, 6, 10)),
                pendingExpense("10.00", type = TransactionType.INCOME),
            ),
        ).invoke(eur).first()!!

        assertEquals(BigDecimal.ZERO, safeToSpend.pendingCommitted)
        assertEquals(BigDecimal("500.00"), safeToSpend.remaining)
    }

    @Test
    fun `pending and upcoming on a budget-excluded account do not count`() = runTest {
        val safeToSpend = useCase(
            // pendingExpense and monthlyExpenseRule both use accountId = 1L.
            pending = listOf(pendingExpense("-30.00")),
            rules = listOf(monthlyExpenseRule("15.00", dayOfMonth = 25).copy(id = 6L)),
            accounts = listOf(account(id = 1L, includedInBudget = false)),
        ).invoke(eur).first()!!

        assertEquals(BigDecimal.ZERO, safeToSpend.pendingCommitted)
        assertEquals(BigDecimal.ZERO, safeToSpend.upcomingRecurring)
        assertEquals(BigDecimal("500.00"), safeToSpend.remaining)
    }

    @Test
    fun `last day of the month divides by one`() = runTest {
        val endOfMonthClock = Clock.fixed(Instant.parse("2026-07-31T09:00:00Z"), zone)
        val safeToSpend = useCase(
            totalSpend = BigDecimal("-400.00"),
            clock = endOfMonthClock,
        ).invoke(eur).first()!!

        assertEquals(1, safeToSpend.daysLeft)
        assertEquals(BigDecimal("100.00"), safeToSpend.perDay)
    }

    @Test
    fun `everything follows the period of the budget, not the calendar month`() = runTest {
        // A month from the 27th: on July 12th it runs from June 27th to July 26th.
        val safeToSpend = useCase(
            budgets = listOf(
                overallBudget("500.00").copy(periodRule = BudgetPeriodRule(BudgetPeriodType.MONTH, 27)),
            ),
            totalSpend = BigDecimal("-200.00"),
            pending = listOf(
                pendingExpense("-10.00", day = LocalDate.of(2026, 6, 28)),
                pendingExpense("-99.00", day = LocalDate.of(2026, 6, 26)),
            ),
            future = listOf(
                futureExpense("-20.00", day = LocalDate.of(2026, 7, 26)),
                futureExpense("-99.00", day = LocalDate.of(2026, 7, 27)),
            ),
            rules = listOf(
                monthlyExpenseRule("15.00", dayOfMonth = 25),
                monthlyExpenseRule("99.00", dayOfMonth = 28).copy(id = 6L),
            ),
        ).invoke(eur).first()!!

        assertEquals(LocalDate.of(2026, 6, 27), spendWindow[0])
        assertEquals(BigDecimal("10.00"), safeToSpend.pendingCommitted)
        assertEquals(BigDecimal("20.00"), safeToSpend.futureCommitted)
        assertEquals(BigDecimal("15.00"), safeToSpend.upcomingRecurring)
        assertEquals(15, safeToSpend.daysLeft)
        assertEquals(BigDecimal("255.00"), safeToSpend.remaining)
    }

    /** 100.00 a month carried over since June, on July 12th. */
    private val carrying = overallBudget("100.00").copy(carryOver = BudgetCarryOver(since = LocalDate.of(2026, 6, 1)))

    @Test
    fun `confirming an expense of a closed period leaves what is carried over where it was`() = runTest {
        val june = LocalDate.of(2026, 6, 28)
        val awaiting = useCase(
            budgets = listOf(carrying),
            pending = listOf(pendingExpense("-80.00", day = june)),
        ).invoke(eur).first()!!
        val confirmed = useCase(
            budgets = listOf(carrying),
            closedSpend = listOf(SpendDayTotal(eur, june, BigDecimal("-80.00"))),
        ).invoke(eur).first()!!

        // 100 + 100 left by June - 80 still to confirm.
        assertEquals(BigDecimal("100.00"), awaiting.carriedOver)
        assertEquals(BigDecimal("80.00"), awaiting.pendingCommitted)
        assertEquals(BigDecimal("120.00"), awaiting.remaining)
        assertEquals(confirmed.remaining, awaiting.remaining)
        assertEquals(confirmed.perDay, awaiting.perDay)
    }

    @Test
    fun `an expense of a closed period takes at most what the carry-over lets it`() = runTest {
        // June would go 900.00 over; only one whole period is handed on.
        val safeToSpend = useCase(
            budgets = listOf(carrying),
            pending = listOf(
                pendingExpense("-1000.00", day = LocalDate.of(2026, 6, 28)),
                // Before the carry-over started: confirming it changes nothing.
                pendingExpense("-30.00", day = LocalDate.of(2026, 5, 28)),
            ),
        ).invoke(eur).first()!!

        assertEquals(BigDecimal("200.00"), safeToSpend.pendingCommitted)
        assertEquals(0, safeToSpend.remaining.signum())
    }

    @Test
    fun `an expense of a closed period that is no budget spend does not count`() = runTest {
        val expense = pendingExpense("-80.00", day = LocalDate.of(2026, 6, 28))
        val onExcludedAccount = useCase(
            budgets = listOf(carrying),
            pending = listOf(expense),
            accounts = listOf(account(id = 1L, includedInBudget = false)),
        ).invoke(eur).first()!!
        val outOfStatistics = useCase(
            budgets = listOf(carrying),
            pending = listOf(expense.copy(isExcludedFromStats = true)),
        ).invoke(eur).first()!!

        listOf(onExcludedAccount, outOfStatistics).forEach { safeToSpend ->
            assertEquals(0, safeToSpend.pendingCommitted.signum())
            assertEquals(BigDecimal("200.00"), safeToSpend.remaining)
        }
    }

    @Test
    fun `what was carried over is spendable, and shown apart from the budget`() = runTest {
        val carried = overallBudget("500.00").copy(
            carryOver = BudgetCarryOver(since = LocalDate.of(2026, 7, 1), opening = BigDecimal("-50.00")),
        )
        val safeToSpend = useCase(budgets = listOf(carried), totalSpend = BigDecimal("-200.00")).invoke(eur).first()!!

        assertEquals(BigDecimal("500.00"), safeToSpend.budget)
        assertEquals(BigDecimal("-50.00"), safeToSpend.carriedOver)
        assertEquals(BigDecimal("250.00"), safeToSpend.remaining)
    }
}
