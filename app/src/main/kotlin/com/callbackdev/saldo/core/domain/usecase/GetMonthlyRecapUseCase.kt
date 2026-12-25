package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.budget.BudgetProgressCalculator
import com.callbackdev.saldo.core.domain.model.CategoryTotal
import com.callbackdev.saldo.core.domain.model.DailyActivity
import com.callbackdev.saldo.core.domain.model.MonthlyRecap
import com.callbackdev.saldo.core.domain.model.RecapBiggestExpense
import com.callbackdev.saldo.core.domain.model.RecapBusiestDay
import com.callbackdev.saldo.core.domain.model.RecapCategoryShare
import com.callbackdev.saldo.core.domain.model.RecapOriginalAmount
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.localDate
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.first
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.util.Currency
import javax.inject.Inject

/**
 * Assembles the [MonthlyRecap] of one completed month in the primary currency.
 * Every figure comes from the statistics queries (ADR 8 exclusions, refunds
 * netted) plus the month's foreign movements converted the way the Statistics
 * convert them (ADR 40, [RecapForeignFlows]), so the recap always agrees with
 * that screen. With an empty rate table (conversion off, or nothing cached)
 * the foreign movements are not even read. Month
 * windows are calendar months in the device zone, the same approximation the
 * dashboard uses; selection logic (top categories, busiest day, percentages)
 * lives here so it is unit-testable (ADR 12).
 */
class GetMonthlyRecapUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        month: YearMonth,
        currency: Currency,
        rates: RateTable = RateTable.EMPTY,
    ): MonthlyRecap {
        val start = month.atDay(1)
        val end = month.plusMonths(1).atDay(1)
        val previousStart = month.minusMonths(1).atDay(1)

        val (foreignNow, foreignBefore) = if (rates.isEmpty) {
            Pair(emptyList(), emptyList())
        } else {
            transactionRepository.getForeignStatsMovements(previousStart, end, currency)
                .partition { it.localDate >= start }
        }
        val foreign = RecapForeignFlows(foreignNow, currency, rates)
        val previousForeign = RecapForeignFlows(foreignBefore, currency, rates)

        val totals = foreign.addTo(transactionRepository.getStatsPeriodTotals(start, end, currency))
        val categoryTotals = foreign.addTo(transactionRepository.getCategoryTotals(start, end, currency))
        val activity = foreign.addToActivity(transactionRepository.getDailyActivity(start, end, currency))
        val recurringSpend =
            foreign.addToRecurring(transactionRepository.getRecurringSpendTotal(start, end, currency))
        // The baseline exists only when the previous month has statistics rows
        // at all: a spend of zero in a tracked month is a real comparison, an
        // untracked month is not (same guard as the dashboard comparison).
        val hasPrevious = previousForeign.hasSpend ||
            transactionRepository.getCategoryTotals(previousStart, start, currency).isNotEmpty()
        val previousExpense = if (hasPrevious) {
            previousForeign.addTo(transactionRepository.getStatsPeriodTotals(previousStart, start, currency))
                .expense.negate().max(BigDecimal.ZERO)
        } else {
            null
        }

        val expenseTotal = totals.expense.negate().max(BigDecimal.ZERO)
        val incomeTotal = totals.income.max(BigDecimal.ZERO)
        val loans = BudgetProgressCalculator.spendIn(
            target = currency,
            days = transactionRepository.observeLoanPaymentsByCurrencyDay(start, end).first(),
            rates = rates,
        )
        return MonthlyRecap(
            month = month,
            currency = currency,
            expenseTotal = expenseTotal,
            incomeTotal = incomeTotal,
            previousExpenseTotal = previousExpense,
            topCategories = topCategories(categoryTotals, foreign.spendCategoryIds),
            biggestExpense = biggestExpense(
                own = transactionRepository.getBiggestExpense(start, end, currency),
                foreign = foreign.biggestExpense,
            ),
            busiestDay = busiestDay(activity, foreign.spendDays),
            recurringSpend = recurringSpend.negate().max(BigDecimal.ZERO),
            dailyAverageSpend = expenseTotal.divide(
                BigDecimal(month.lengthOfMonth()),
                MoneyMapper.fractionDigits(currency),
                RoundingMode.HALF_UP,
            ),
            movementCount = activity.sumOf { it.count },
            savingsRatePercent = savingsRatePercent(expenseTotal.add(loans.amount), incomeTotal),
            loanPayments = loans.amount,
            isLoanPaymentsEstimated = loans.includesConverted,
            isExpenseEstimated = foreign.hasSpend,
            isIncomeEstimated = foreign.hasIncome,
            isPreviousExpenseEstimated = previousForeign.hasSpend,
            isRecurringEstimated = foreign.hasRecurring,
            leftOutCount = foreign.leftOutCount,
        )
    }

    /** The bigger of the two, both signed; on a tie the lower id, as in the query. */
    private fun biggestExpense(own: Transaction?, foreign: Pair<Transaction, BigDecimal>?): RecapBiggestExpense? {
        val candidates = listOfNotNull(own?.let { it to it.amount }, foreign)
        val (expense, value) = candidates.minWithOrNull(compareBy({ it.second }, { it.first.id })) ?: return null
        return RecapBiggestExpense(
            amount = value.negate(),
            description = expense.description,
            categoryId = expense.categoryId,
            date = expense.localDate,
            original = RecapOriginalAmount(expense.amount.negate(), expense.currency).takeIf { expense != own },
        )
    }

    /**
     * Categories with positive net spend, biggest first, capped at
     * [MonthlyRecap.TOP_CATEGORIES]. Percentages are BigDecimal math over the
     * whole month's spend (not only the top slice), mirroring the ring.
     */
    private fun topCategories(totals: List<CategoryTotal>, estimated: Set<Long?>): List<RecapCategoryShare> {
        val spends = totals
            .filter { it.total.signum() < 0 }
            .map { Triple(it.categoryId, it.total.negate(), it.count) }
            .sortedByDescending { it.second }
        val overall = spends.fold(BigDecimal.ZERO) { acc, (_, amount, _) -> acc.add(amount) }
        if (overall.signum() <= 0) return emptyList()
        return spends.take(MonthlyRecap.TOP_CATEGORIES).map { (categoryId, amount, count) ->
            val share = amount.divide(overall, FRACTION_SCALE, RoundingMode.HALF_UP)
            RecapCategoryShare(
                categoryId = categoryId,
                amount = amount,
                fraction = share.toFloat(),
                percent = share.multiply(ONE_HUNDRED).setScale(0, RoundingMode.HALF_UP).toInt(),
                count = count,
                isEstimated = categoryId in estimated,
            )
        }
    }

    /**
     * The day with the most movements; ties break on the higher spend (the
     * more negative signed figure), then on the earlier date, for determinism.
     */
    private fun busiestDay(activity: List<DailyActivity>, estimated: Set<LocalDate>): RecapBusiestDay? =
        activity
            .sortedWith(
                compareByDescending<DailyActivity> { it.count }
                    .thenBy { it.spend }
                    .thenBy { it.date },
            )
            .firstOrNull()
            ?.let { day ->
                RecapBusiestDay(
                    date = day.date,
                    count = day.count,
                    spend = day.spend.negate().max(BigDecimal.ZERO),
                    isEstimated = day.date in estimated,
                )
            }

    /** Floor percent of the income left once [gone] is out of it; null when nothing is. */
    private fun savingsRatePercent(gone: BigDecimal, incomeTotal: BigDecimal): Int? {
        val net = incomeTotal.subtract(gone)
        return if (incomeTotal.signum() > 0 && net.signum() > 0) {
            net.multiply(ONE_HUNDRED).divide(incomeTotal, 0, RoundingMode.FLOOR).toInt()
        } else {
            null
        }
    }

    private companion object {
        const val FRACTION_SCALE = 4
        val ONE_HUNDRED: BigDecimal = BigDecimal(100)
    }
}
