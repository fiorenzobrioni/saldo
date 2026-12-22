package com.callbackdev.saldo.core.domain.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How often a budget starts again. [anchors] are the values its starting point can take. */
enum class BudgetPeriodType(val anchors: IntRange) {
    /** Starts on a day of the week: 1 is Monday, 7 is Sunday (ISO). */
    WEEK(1..7),

    /** Starts on a day of the month, clamped in shorter months (31 is "the last day"). */
    MONTH(1..31),

    /** Starts on the 1st of a month: 1 is January. */
    YEAR(1..12),
}

/**
 * When a budget starts again: [type] and the point it starts from. The default,
 * a month from the 1st, is the calendar month every budget had before periods
 * could be chosen (ADR 59).
 */
data class BudgetPeriodRule(
    val type: BudgetPeriodType = BudgetPeriodType.MONTH,
    val anchor: Int = type.anchors.first,
) {
    init {
        require(anchor in type.anchors) { "$anchor is not a valid start for a $type budget" }
    }
}

/** One concrete period of a budget: the local days in `[start, endExclusive)`. */
data class BudgetPeriod(
    val start: LocalDate,
    val endExclusive: LocalDate,
) {
    val lastDay: LocalDate get() = endExclusive.minusDays(1)

    /** Exactly one calendar month, which the UI calls by its name instead of by its days. */
    val isCalendarMonth: Boolean get() = start.dayOfMonth == 1 && endExclusive == start.plusMonths(1)

    operator fun contains(day: LocalDate): Boolean = day >= start && day < endExclusive

    /** Days from [today] to the end of the period, today included: 1 on the last day. */
    fun daysLeft(today: LocalDate): Int =
        ChronoUnit.DAYS.between(today, endExclusive).toInt().coerceAtLeast(1)

    /** Days of the period gone by at the end of [today]. */
    fun daysElapsed(today: LocalDate): Int = lengthInDays - daysLeft(today) + 1

    val lengthInDays: Int get() = ChronoUnit.DAYS.between(start, endExclusive).toInt()

    companion object {
        fun calendarMonthOf(day: LocalDate): BudgetPeriod {
            val start = day.withDayOfMonth(1)
            return BudgetPeriod(start, start.plusMonths(1))
        }
    }
}
