package com.callbackdev.saldo.core.domain.model

import java.math.BigDecimal
import java.time.LocalDate

/** Net expense/income of a time window. */
data class PeriodTotals(
    /** Sum of expenses and refunds: negative, above zero only when refunds outweigh the expenses. */
    val spend: BigDecimal = BigDecimal.ZERO,
    /** Sum of incomes, refunds excluded (>= 0). */
    val income: BigDecimal = BigDecimal.ZERO,
) {
    val net: BigDecimal get() = spend.add(income)

    val isEmpty: Boolean get() = spend.signum() == 0 && income.signum() == 0
}

/**
 * The dashboard's aggregate figures, computed by the database in a single
 * query (never by loading the ledger in memory).
 */
data class DashboardTotals(
    val today: PeriodTotals = PeriodTotals(),
    val month: PeriodTotals = PeriodTotals(),
    /** Spent from the 1st of the month through today, positive; below zero when refunds outweigh it. */
    val monthToDateSpend: BigDecimal = BigDecimal.ZERO,
    /** Positive magnitude spent by this same day last month. */
    val previousMonthToDateSpend: BigDecimal = BigDecimal.ZERO,
    /** Whether [today] holds amounts converted from another currency (ADR 40). */
    val isTodayEstimated: Boolean = false,
    /** Whether [month] does. */
    val isMonthEstimated: Boolean = false,
)

/**
 * The day windows behind [DashboardTotals], matched against each movement's own
 * local day (ADR 7). Every `End` is exclusive.
 */
data class DashboardWindows(
    val todayStart: LocalDate,
    val todayEnd: LocalDate,
    val monthStart: LocalDate,
    val previousStart: LocalDate,
    val previousToDateEnd: LocalDate,
) {
    companion object {
        fun around(today: LocalDate): DashboardWindows {
            val monthStart = today.withDayOfMonth(1)
            // minusMonths clamps short months (Jul 31 -> Jun 30), matching the
            // "by this same day last month" reading.
            val previousToDate = today.minusMonths(1)
            return DashboardWindows(
                todayStart = today,
                todayEnd = today.plusDays(1),
                monthStart = monthStart,
                previousStart = previousToDate.withDayOfMonth(1),
                previousToDateEnd = previousToDate.plusDays(1),
            )
        }
    }
}
