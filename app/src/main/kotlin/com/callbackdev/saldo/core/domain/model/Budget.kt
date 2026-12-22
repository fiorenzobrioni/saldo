package com.callbackdev.saldo.core.domain.model

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/**
 * A spending cap over a period. A budget with a null [categoryId] is the
 * overall budget (at most one exists, enforced by the repository); otherwise
 * it caps a single expense category.
 *
 * [amount] is a positive magnitude in [currency], the cap of every period;
 * progress against it uses the statistics spend figure (refunds net the spend,
 * transfers/adjustments/excluded/pending movements never count), so category
 * budgets always match the statistics aggregates. The two watermarks record
 * the first day of the last period each threshold notification was posted for
 * (once per threshold per period).
 */
data class Budget(
    val id: Long = 0L,
    val categoryId: Long?,
    val amount: BigDecimal,
    val currency: Currency,
    val periodRule: BudgetPeriodRule = BudgetPeriodRule(),
    /** Set when the leftover of a period moves into the next one; null when each starts afresh. */
    val carryOver: BudgetCarryOver? = null,
    val lastNotified80Period: LocalDate? = null,
    val lastNotified100Period: LocalDate? = null,
) {
    val isOverall: Boolean get() = categoryId == null
}

/**
 * Where the carry-over of a budget starts from (ADR 59). The amount carried
 * into today's period is never stored: it is worked out from the movements of
 * every period since [since], like an account's balance from its initial one.
 *
 * [opening] is what the period starting on [since] already received. It is zero
 * when the carry-over is switched on, and holds the amount reached so far when
 * the cap changes: the closed periods were measured against the old cap, and
 * working them out again with the new one would invent money never left over.
 */
data class BudgetCarryOver(
    /** First day of the period the carry-over starts from. */
    val since: LocalDate,
    /** Signed: positive raises the cap of that period, negative lowers it. */
    val opening: BigDecimal = BigDecimal.ZERO,
)
