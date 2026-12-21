package com.callbackdev.saldo.core.domain.model

import java.math.BigDecimal

/** How far a budget is through its limit. */
enum class BudgetLevel {
    /** Below the warning threshold: on track. */
    UNDER,

    /** At or past 80% of the limit but still below it. */
    WARNING,

    /** At or past the limit. */
    OVER,
    ;

    companion object {
        private const val WARNING_NUMERATOR = 8L
        private const val WARNING_DENOMINATOR = 10L

        /**
         * Level from minor-unit magnitudes (both >= 0): integer arithmetic
         * only, so 79.99% is never rounded up to the warning band. A limit of
         * zero (a cap entirely eaten by the previous period's overspending) is
         * over from the first cent, but not before one is spent.
         */
        fun of(spentMinor: Long, limitMinor: Long): BudgetLevel = when {
            limitMinor <= 0L && spentMinor == 0L -> WARNING
            spentMinor >= limitMinor -> OVER
            spentMinor * WARNING_DENOMINATOR >= limitMinor * WARNING_NUMERATOR -> WARNING
            else -> UNDER
        }
    }
}

/**
 * A budget joined with the spend of its current period. [spent] is a positive
 * magnitude of the statistics spend (refunds netted, never below zero);
 * [fraction] is spent over [limit], deliberately not capped at 1 so the UI can
 * print overshoots ("112%"); [category] is null for the overall budget.
 */
data class BudgetProgress(
    val budget: Budget,
    val category: Category?,
    /** The period today falls in, the one [spent] measures. */
    val period: BudgetPeriod,
    val spent: BigDecimal,
    val fraction: Float,
    val level: BudgetLevel,
    /** What the previous periods left (positive) or overspent (negative); zero without carry-over. */
    val carriedOver: BigDecimal = BigDecimal.ZERO,
    /**
     * True when [spent] or [carriedOver] includes movements converted from
     * other currencies at the rate of their own day (ADR 40): the figure is an
     * estimate and the UI declares it.
     */
    val includesConvertedSpend: Boolean = false,
) {
    /** The cap of this period: the budget's amount plus [carriedOver], never below zero. */
    val limit: BigDecimal get() = budget.amount.add(carriedOver).max(BigDecimal.ZERO)

    /** [limit] minus [spent]; negative when over. */
    val remaining: BigDecimal get() = limit.subtract(spent)
}
