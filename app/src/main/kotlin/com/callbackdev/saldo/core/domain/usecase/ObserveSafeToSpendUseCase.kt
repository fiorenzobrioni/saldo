package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.budget.BudgetProgressCalculator
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.BudgetProgress
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.model.localDate
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.recurrence.UpcomingChargesCalculator
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDate
import java.util.Currency
import javax.inject.Inject

/**
 * What is still safely spendable in the budget's period. All magnitudes are
 * positive; [remaining] can go negative (the plan is already blown), and so can
 * [carriedOver].
 */
data class SafeToSpend(
    /** budget + carriedOver - spent - pendingCommitted - futureCommitted - upcomingRecurring; negative when over. */
    val remaining: BigDecimal,
    /** [remaining] spread over [daysLeft], floored; null when nothing remains. */
    val perDay: BigDecimal?,
    val budget: BigDecimal,
    /** Spent from the start of the period through today (statistics spend). */
    val spent: BigDecimal,
    /**
     * Pending recurring expenses: committed but not confirmed yet. Those of the
     * period, plus what the ones of the closed periods will take from the
     * carry-over once confirmed (ADR 59).
     */
    val pendingCommitted: BigDecimal,
    /** Fixed-amount recurring expense charges still due before the period ends. */
    val upcomingRecurring: BigDecimal,
    /** Days of the period left, today included. */
    val daysLeft: Int,
    /**
     * True when any leg includes amounts converted from other currencies
     * (ADR 40): the figure is an estimate and the UI declares it.
     */
    val includesEstimates: Boolean = false,
    /**
     * Confirmed expenses already dated between tomorrow and the end of the period (ADR 36):
     * booked in the ledger, not spent yet, so they are committed money rather
     * than part of [spent].
     */
    val futureCommitted: BigDecimal = BigDecimal.ZERO,
    /** What the previous periods left (positive) or overspent (negative); zero without carry-over (ADR 59). */
    val carriedOver: BigDecimal = BigDecimal.ZERO,
)

/**
 * The proactive dashboard figure: the overall budget of the current period,
 * with what the previous ones carried into it, minus what is already spent
 * (statistics spend through today, coherent with the budget card), minus the
 * period's pending recurring expenses (generated but unconfirmed: excluded
 * from spend and already behind the generation floor, so this is the only
 * place they can be accounted; with a carry-over, those of the closed periods
 * too, because confirming one lowers what is carried), minus the confirmed
 * expenses dated later in the period (in the ledger, not in any "so far"
 * figure, ADR 36), minus the fixed recurring expense charges still due before
 * it ends. Null when no overall budget exists in [currency]: the figure is
 * meaningless without a plan.
 *
 * Accounts excluded from the budget (`isIncludedInBudget = 0`) are left out of
 * every leg: their spend is already dropped by the spend query, and here their
 * pending, future and upcoming recurring charges are filtered out too, so an
 * excluded account never affects the figure.
 *
 * [SafeToSpend.perDay] divides the remainder over the days left (today
 * included), floored to the currency scale so it never suggests more than is
 * actually there.
 */
class ObserveSafeToSpendUseCase @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val accountRepository: AccountRepository,
    private val clock: Clock,
) {

    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(
        currency: Currency,
        conversion: ConversionState = ConversionState.INACTIVE,
    ): Flow<SafeToSpend?> {
        val today = LocalDate.now(clock)
        return budgetRepository.observeBudgets()
            .map { budgets -> budgets.firstOrNull { it.isOverall && it.currency == currency } }
            .distinctUntilChanged()
            .flatMapLatest { overall ->
                if (overall == null) flowOf(null) else safeToSpend(overall, today, conversion)
            }
    }

    private fun safeToSpend(overall: Budget, today: LocalDate, conversion: ConversionState): Flow<SafeToSpend> {
        val rates = if (conversion.active) conversion.rates else RateTable.EMPTY
        val start = checkNotNull(BudgetProgressCalculator.firstDay(listOf(overall), today))
        // The two committed-but-not-spent sources travel together: the typed
        // combine stops at five flows.
        val committedLeg = combine(
            transactionRepository.observePendingTransactions(),
            transactionRepository.observeTransactionsFrom(today.plusDays(1)),
            ::Pair,
        )
        return combine(
            transactionRepository.observeSpendByCurrencyDay(start, today.plusDays(1)),
            committedLeg,
            recurringRuleRepository.observeRulesInForce(),
            accountRepository.observeAccountsWithBalance(),
        ) { days, (pending, future), rules, accounts ->
            val currency = overall.currency
            // The budget card's own arithmetic, so the two agree to the cent.
            val progress = BudgetProgressCalculator.progressOf(overall, today, days, rates)
            val budgetExcludedAccountIds = accounts
                .filterNot { it.account.isIncludedInBudget }
                .map { it.account.id }
                .toSet()
            val (pendingCommitted, pendingConverted) =
                committedExpenses(pending, progress.period, currency, budgetExcludedAccountIds, rates)
            val (closedPending, closedPendingConverted) =
                pendingOfClosedPeriods(progress, today, days, pending, budgetExcludedAccountIds, rates)
            val (futureCommitted, futureConverted) =
                committedExpenses(future, progress.period, currency, budgetExcludedAccountIds, rates)
            val budgetedRules = rules.filterNot { it.accountId in budgetExcludedAccountIds }
            val foreignRules = budgetedRules.any { it.currency != currency }
            val upcoming = UpcomingChargesCalculator
                .remainingExpenseCharges(budgetedRules, today, progress.period.lastDay, currency, rates)
            val remaining = progress.remaining
                .subtract(pendingCommitted)
                .subtract(closedPending)
                .subtract(futureCommitted)
                .subtract(upcoming)
            val daysLeft = progress.period.daysLeft(today)
            SafeToSpend(
                remaining = remaining,
                perDay = perDay(remaining, daysLeft, currency),
                budget = overall.amount,
                carriedOver = progress.carriedOver,
                spent = progress.spent,
                pendingCommitted = pendingCommitted.add(closedPending),
                upcomingRecurring = upcoming,
                daysLeft = daysLeft,
                includesEstimates = progress.includesConvertedSpend || pendingConverted ||
                    closedPendingConverted || futureConverted || (conversion.active && foreignRules),
                futureCommitted = futureCommitted,
            )
        }
    }

    /**
     * How much the limit of [progress] drops once the pending expenses of the
     * closed periods are confirmed: they keep their own day, so they will lower
     * the carry-over. Worked out as if they already were, so that confirming one
     * leaves the figure where it is; zero without a carry-over.
     */
    private fun pendingOfClosedPeriods(
        progress: BudgetProgress,
        today: LocalDate,
        days: List<SpendDayTotal>,
        pending: List<Transaction>,
        budgetExcludedAccountIds: Set<Long>,
        rates: RateTable,
    ): Pair<BigDecimal, Boolean> {
        if (progress.budget.carryOver == null) return BigDecimal.ZERO to false
        val closed = pending
            .filter { transaction ->
                transaction.isBudgetSpend(budgetExcludedAccountIds) &&
                    transaction.localDate < progress.period.start
            }
            .map { SpendDayTotal(it.currency, it.localDate, it.amount) }
        val confirmed = BudgetProgressCalculator.progressOf(progress.budget, today, days + closed, rates)
        return progress.limit.subtract(confirmed.limit) to confirmed.includesConvertedSpend
    }

    /**
     * The period's expenses among [transactions] (pending occurrences, or
     * confirmed movements dated later in the period) as a positive magnitude,
     * excluding what will never be budget spend: the movements out of the
     * statistics (a loan to a person among them, ADR 34) and those charged to
     * accounts left out of the budget. Foreign ones enter at the rate of their
     * own day (ADR 40) or stay out without rates.
     */
    private fun committedExpenses(
        transactions: List<Transaction>,
        period: BudgetPeriod,
        currency: Currency,
        budgetExcludedAccountIds: Set<Long>,
        rates: RateTable,
    ): Pair<BigDecimal, Boolean> {
        var converted = false
        val committed = transactions
            .filter { transaction ->
                transaction.isBudgetSpend(budgetExcludedAccountIds) && transaction.localDate in period
            }
            // Signed convention: pending expenses are negative, like confirmed ones.
            .fold(BigDecimal.ZERO) { acc, transaction ->
                if (transaction.currency == currency) {
                    acc.subtract(transaction.amount)
                } else {
                    val estimate = CurrencyConverter
                        .convertOn(transaction.amount, transaction.currency, currency, transaction.localDate, rates)
                        ?: return@fold acc
                    converted = true
                    acc.subtract(estimate.amount)
                }
            }
            .max(BigDecimal.ZERO)
        return committed to converted
    }

    /** Whether this will be budget spend once confirmed and due: the filters of the spend query. */
    private fun Transaction.isBudgetSpend(budgetExcludedAccountIds: Set<Long>): Boolean =
        type == TransactionType.EXPENSE && !isExcludedFromStats && accountId !in budgetExcludedAccountIds

    private fun perDay(remaining: BigDecimal, daysLeft: Int, currency: Currency): BigDecimal? {
        if (remaining.signum() <= 0 || daysLeft <= 0) return null
        return remaining.divide(
            BigDecimal(daysLeft),
            MoneyMapper.fractionDigits(currency),
            RoundingMode.FLOOR,
        )
    }
}
