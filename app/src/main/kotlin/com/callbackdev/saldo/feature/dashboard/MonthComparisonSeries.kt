package com.callbackdev.saldo.feature.dashboard

import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.util.Currency

/**
 * The two lines of the dashboard's month comparison: what had been spent by the end of each day,
 * for the previous month (complete) and the current one (up to today). The same spend as the
 * sentence above them, so the chart and the figure answer one question.
 */
data class MonthComparisonSeries(
    /** Spent by the end of each day of the previous month, first to last day. */
    val previous: List<BigDecimal>,
    /** Spent by the end of each day of the current month, first day through today. */
    val current: List<BigDecimal>,
    /** True when either line includes amounts converted at their own day's rate (ADR 40). */
    val includesConverted: Boolean = false,
)

/**
 * Builds the two lines from [days] of spend (expenses negative), which must cover the previous
 * month's start through [today]. A day without spending keeps the figure of the day before.
 */
internal fun buildMonthComparison(
    days: List<SpendDayTotal>,
    target: Currency,
    today: LocalDate,
    rates: RateTable,
): MonthComparisonSeries {
    var converted = false
    val spentByDay = mutableMapOf<LocalDate, BigDecimal>()
    days.forEach { day ->
        val amount = if (day.currency == target) {
            day.total
        } else {
            CurrencyConverter.convertOn(day.total, day.currency, target, day.day, rates)
                ?.amount
                ?.also { converted = true }
        }
        if (amount != null) spentByDay.merge(day.day, amount.negate(), BigDecimal::add)
    }
    val currentMonth = YearMonth.from(today)
    val previousMonth = currentMonth.minusMonths(1)
    return MonthComparisonSeries(
        previous = runningSpend(spentByDay, previousMonth, previousMonth.lengthOfMonth()),
        current = runningSpend(spentByDay, currentMonth, today.dayOfMonth),
        includesConverted = converted,
    )
}

/** What had been spent by the end of each of the first [days] days of [month]. */
private fun runningSpend(
    spentByDay: Map<LocalDate, BigDecimal>,
    month: YearMonth,
    days: Int,
): List<BigDecimal> = (1..days)
    .runningFold(BigDecimal.ZERO) { sum, day -> sum.add(spentByDay[month.atDay(day)] ?: BigDecimal.ZERO) }
    .drop(1)
