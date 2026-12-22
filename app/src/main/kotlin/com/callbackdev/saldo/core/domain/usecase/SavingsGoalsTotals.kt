package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.SavingsGoalProgress
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import java.math.BigDecimal
import java.util.Currency

/**
 * What a set of savings goals adds up to in one currency, shared by the goals
 * screen and the dashboard card so the two never disagree.
 */
data class SavingsGoalsTotals(
    val saved: BigDecimal = BigDecimal.ZERO,
    val target: BigDecimal = BigDecimal.ZERO,
    /** True when converted foreign goals are part of the figures (ADR 40). */
    val isEstimated: Boolean = false,
    /** True when some goals are in another currency and had no usable rate. */
    val hasLeftOut: Boolean = false,
)

/**
 * Sums the goals in [currency]. Saved amounts are balances, so foreign goals
 * enter at the latest known rate (ADR 40, stock rule); without a rate they
 * stay out, target included. An empty [rates] converts nothing.
 */
fun List<SavingsGoalProgress>.totalsIn(currency: Currency, rates: RateTable): SavingsGoalsTotals =
    fold(SavingsGoalsTotals()) { totals, progress ->
        val from = progress.goal.currency
        val saved = progress.saved.max(BigDecimal.ZERO)
        val target = progress.goal.targetAmount
        if (from == currency) {
            return@fold totals.copy(saved = totals.saved.add(saved), target = totals.target.add(target))
        }
        val convertedSaved = CurrencyConverter.convertAtLatest(saved, from, currency, rates)
        val convertedTarget = CurrencyConverter.convertAtLatest(target, from, currency, rates)
        if (convertedSaved == null || convertedTarget == null) {
            totals.copy(hasLeftOut = true)
        } else {
            totals.copy(
                saved = totals.saved.add(convertedSaved.amount),
                target = totals.target.add(convertedTarget.amount),
                isEstimated = true,
            )
        }
    }
