package com.callbackdev.saldo.core.domain.budget

import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.callbackdev.saldo.core.domain.rates.RateTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Currency

/** What the reader spends in a month of theirs: over the whole of it, and by a day of it. */
data class UsualSpend(
    val month: BigDecimal,
    /** By the same day of the month as today, today included. */
    val byToday: BigDecimal,
    /** How many months it is the average of. */
    val months: Int,
    /** True when it includes amounts converted at their own day's rate (ADR 40). */
    val includesConverted: Boolean,
)

/**
 * The reader's usual month: the average of the last [MONTHS] complete ones, against which
 * «At a glance» reads the one under way (ADR 61). The spend of the statistics, like the month it
 * is compared with (ADR 66), added up with the budgets' arithmetic (`BudgetProgressCalculator.spendIn`).
 *
 * A month counts only if the ledger was kept through it: one with no spend at all is a gap, not a
 * month of zero, and the first month of the ledger counts only when it was begun in its first
 * [FIRST_DAYS] days, since half a month recorded is not half a month's spending.
 */
object UsualSpendCalculator {

    /** The first day whose spend is needed: a month before the ones averaged, to know if the ledger began in them. */
    fun firstDay(today: LocalDate): LocalDate = YearMonth.from(today).minusMonths(MONTHS + 1L).atDay(1)

    /** The usual month from [days] of spend, which may hold more than it needs; null before a month to compare with. */
    fun usual(target: Currency, days: List<SpendDayTotal>, today: LocalDate, rates: RateTable): UsualSpend? {
        val current = YearMonth.from(today)
        val byMonth = days.groupBy { YearMonth.from(it.day) }
        val complete = completeMonths(byMonth, current)
        if (complete.isEmpty()) return null
        val wholes = complete.map { BudgetProgressCalculator.spendIn(target, byMonth.getValue(it), rates) }
        // The last day of a month is the last day of every one, however long each is.
        val lastDay = today.dayOfMonth == current.lengthOfMonth()
        val parts = complete.map { month ->
            val until = byMonth.getValue(month).filter { lastDay || it.day.dayOfMonth <= today.dayOfMonth }
            BudgetProgressCalculator.spendIn(target, until, rates)
        }
        val month = average(wholes, target)
        if (month.signum() <= 0) return null
        return UsualSpend(
            month = month,
            byToday = average(parts, target),
            months = complete.size,
            includesConverted = wholes.any { it.includesConverted },
        )
    }

    /**
     * What goes out on an ordinary day, from [days] of spend that may hold more than it needs: the
     * complete months averaged over their own days, so an exceptional expense of the month under
     * way is not taken for a habit. Before there is one, every day since the ledger began. Null
     * until those are [FIRST_DAYS]: a pace taken from two or three days says nothing.
     */
    fun dailyPace(target: Currency, days: List<SpendDayTotal>, today: LocalDate, rates: RateTable): BigDecimal? {
        val recorded = days.filter { it.day <= today }
        val byMonth = recorded.groupBy { YearMonth.from(it.day) }
        val complete = completeMonths(byMonth, YearMonth.from(today))
        val (spent, over) = if (complete.isEmpty()) {
            val begun = recorded.minOfOrNull { it.day } ?: return null
            val elapsed = ChronoUnit.DAYS.between(begun, today) + 1
            if (elapsed < FIRST_DAYS) return null
            BudgetProgressCalculator.spendIn(target, recorded, rates).amount to elapsed
        } else {
            complete.fold(BigDecimal.ZERO) { sum, month ->
                sum.add(BudgetProgressCalculator.spendIn(target, byMonth.getValue(month), rates).amount)
            } to complete.sumOf { it.lengthOfMonth().toLong() }
        }
        return spent.divide(BigDecimal(over), MoneyMapper.fractionDigits(target), RoundingMode.HALF_UP)
    }

    /** The last [MONTHS] months before [current] the ledger was kept through. */
    private fun completeMonths(byMonth: Map<YearMonth, List<SpendDayTotal>>, current: YearMonth): List<YearMonth> {
        val begun = byMonth.keys.minOrNull() ?: return emptyList()
        return (1L..MONTHS)
            .map(current::minusMonths)
            .filter { month ->
                val spends = byMonth[month].orEmpty()
                spends.isNotEmpty() && (month > begun || spends.minOf { it.day.dayOfMonth } <= FIRST_DAYS)
            }
    }

    private fun average(spends: List<ConvertedSpend>, currency: Currency): BigDecimal =
        spends.fold(BigDecimal.ZERO) { sum, spend -> sum.add(spend.amount) }
            .divide(BigDecimal(spends.size), MoneyMapper.fractionDigits(currency), RoundingMode.HALF_UP)

    const val MONTHS = 3L
    private const val FIRST_DAYS = 7
}
