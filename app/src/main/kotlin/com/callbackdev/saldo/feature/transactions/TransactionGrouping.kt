package com.callbackdev.saldo.feature.transactions

import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import java.math.BigDecimal
import java.util.Currency

/**
 * Day-grouping and totals of a list of movements, shared by the ledger tab and
 * the drill-down list. Pure functions, JVM-testable.
 */

/** Groups [items] into calendar days (per-movement offset, ADR 7), newest first. */
internal fun buildDayGroups(items: List<TransactionListItem>): List<TransactionDayGroup> = items
    .groupBy { it.transaction.localDate }
    .map { (date, dayItems) -> TransactionDayGroup(date, dayTotals(dayItems), dayItems) }
    .sortedByDescending { it.date }

/**
 * Net of expenses and incomes per currency; transfers and adjustments move
 * money around but are not spending, so they stay out of the day total.
 */
internal fun dayTotals(items: List<TransactionListItem>): List<DayTotal> = items
    .filter { it.transaction.type.isSpendingOrIncome }
    .groupBy { it.transaction.currency }
    .map { (currency, dayItems) ->
        DayTotal(
            amount = dayItems.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.transaction.amount) },
            currency = currency,
        )
    }
    .sortedBy { it.currency.currencyCode }

/**
 * Per-currency expense and income totals of the whole (filtered) view, for the
 * always-visible summary bar. Same exclusion rule as [dayTotals].
 */
internal fun filteredTotals(items: List<TransactionListItem>): List<FilteredTotal> = items
    .filter { it.transaction.type.isSpendingOrIncome }
    .groupBy { it.transaction.currency }
    .map { (currency, currencyItems) ->
        val (incomes, expenses) = currencyItems.partition { it.transaction.amount.signum() >= 0 }
        FilteredTotal(
            currency = currency,
            expenses = expenses.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.transaction.amount) },
            incomes = incomes.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.transaction.amount) },
        )
    }
    .sortedBy { it.currency.currencyCode }

/**
 * The whole view as one total in [currency], foreign movements converted: what
 * a statistics figure adds up to. It sums and rounds the way the statistics do
 * ([com.callbackdev.saldo.core.domain.rates.ConvertedAggregates]: one bucket
 * per currency and day, refunds netted into the spend), so the net matches the
 * figure to the cent instead of drifting by a rounding per movement. The
 * expenses and incomes split follows the sign, like [filteredTotals].
 */
internal fun convertedTotals(
    items: List<TransactionListItem>,
    currency: Currency,
    rates: RateTable,
): List<FilteredTotal> {
    val buckets = items
        .map { it.transaction }
        .filter { it.type.isSpendingOrIncome }
        .groupBy { it.currency to it.localDate }
        .mapNotNull { (key, bucket) ->
            val (from, day) = key
            fun converted(part: List<Transaction>): BigDecimal? = CurrencyConverter
                .convertOn(part.sumOf { it.amount }, from, currency, day, rates)?.amount
            val (income, spend) = bucket.partition { it.type == TransactionType.INCOME && !it.isRefund }
            val net = converted(spend)?.add(converted(income) ?: return@mapNotNull null)
                ?: return@mapNotNull null
            val positive = converted(bucket.filter { it.amount.signum() > 0 }) ?: return@mapNotNull null
            FilteredTotal(
                currency = currency,
                expenses = net.subtract(positive),
                incomes = positive,
                isEstimated = from != currency,
            )
        }
    if (buckets.isEmpty()) return emptyList()
    return listOf(
        FilteredTotal(
            currency = currency,
            expenses = buckets.sumOf { it.expenses },
            incomes = buckets.sumOf { it.incomes },
            isEstimated = buckets.any { it.isEstimated },
        ),
    )
}

private val TransactionType.isSpendingOrIncome: Boolean
    get() = this == TransactionType.EXPENSE || this == TransactionType.INCOME
