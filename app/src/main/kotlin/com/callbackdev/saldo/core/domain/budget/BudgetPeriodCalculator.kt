package com.callbackdev.saldo.core.domain.budget

import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * Pure budget period arithmetic (ADR 59), the twin of the credit card's
 * billing cycle. Consecutive periods never skip or overlap a day: a start on
 * the 29th, 30th or 31st falls back to the last day of a shorter month and
 * returns to its own day in the next, because every start is worked out from
 * the rule and never from the previous one.
 */
object BudgetPeriodCalculator {

    /** The period of [rule] that [day] falls in. */
    fun periodContaining(day: LocalDate, rule: BudgetPeriodRule): BudgetPeriod = when (rule.type) {
        BudgetPeriodType.WEEK -> {
            val start = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.of(rule.anchor)))
            BudgetPeriod(start, start.plusWeeks(1))
        }

        BudgetPeriodType.MONTH -> {
            val month = YearMonth.from(day)
            val startMonth = if (day < month.startAt(rule.anchor)) month.minusMonths(1) else month
            BudgetPeriod(startMonth.startAt(rule.anchor), startMonth.plusMonths(1).startAt(rule.anchor))
        }

        BudgetPeriodType.YEAR -> {
            val thisYear = LocalDate.of(day.year, rule.anchor, 1)
            val start = if (day < thisYear) thisYear.minusYears(1) else thisYear
            BudgetPeriod(start, start.plusYears(1))
        }
    }

    /** The period right after [period]. */
    fun next(period: BudgetPeriod, rule: BudgetPeriodRule): BudgetPeriod =
        periodContaining(period.endExclusive, rule)

    private fun YearMonth.startAt(anchor: Int): LocalDate = atDay(minOf(anchor, lengthOfMonth()))
}
