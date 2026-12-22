package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.CategoryTotal
import com.callbackdev.saldo.core.domain.model.DailyActivity
import com.callbackdev.saldo.core.domain.model.ForeignCategoryDayTotal
import com.callbackdev.saldo.core.domain.model.StatsPeriodTotals
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.model.localDate
import com.callbackdev.saldo.core.domain.rates.ConvertedAggregates
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import java.math.BigDecimal
import java.util.Currency

/**
 * The foreign half of a month's recap (ADR 40): its [movements] outside the
 * [target] currency, folded into the figures the queries computed in it.
 *
 * Sums convert per (currency, local day) bucket, spend and income apart, as
 * [ConvertedAggregates] does for the Statistics: converting one movement at a
 * time would drift from that screen by a rounding here and there.
 */
internal class RecapForeignFlows(
    movements: List<Transaction>,
    private val target: Currency,
    private val rates: RateTable,
) {
    private val converted = movements.filter {
        CurrencyConverter.canConvert(it.currency.currencyCode, target.currencyCode, rates)
    }

    private val spend = converted.filter { it.isSpend }
    private val income = converted.filterNot { it.isSpend }
    private val recurring = converted.filter { it.type == TransactionType.EXPENSE && it.recurringRuleId != null }

    val hasSpend: Boolean = spend.isNotEmpty()
    val hasIncome: Boolean = income.isNotEmpty()
    val hasRecurring: Boolean = recurring.isNotEmpty()

    /** Categories whose total includes a converted movement; null is the uncategorized bucket. */
    val spendCategoryIds: Set<Long?> = spend.mapTo(mutableSetOf()) { it.categoryId }

    /** Days whose spend includes a converted movement. */
    val spendDays = spend.mapTo(mutableSetOf()) { it.localDate }

    /** Movements in a currency no rate covers: in none of the figures. */
    val leftOutCount: Int = movements.size - converted.size

    fun addTo(totals: StatsPeriodTotals): StatsPeriodTotals = StatsPeriodTotals(
        expense = if (hasSpend) totals.expense.add(sum(spend)) else totals.expense,
        income = if (hasIncome) totals.income.add(sum(income)) else totals.income,
    )

    fun addTo(categoryTotals: List<CategoryTotal>): List<CategoryTotal> = ConvertedAggregates.mergeCategoryTotals(
        base = categoryTotals,
        foreign = spend.groupBy { Triple(it.categoryId, it.currency, it.localDate) }.map { (key, rows) ->
            ForeignCategoryDayTotal(key.first, key.second, key.third, rows.sumOf { it.amount }, rows.size)
        },
        target = target,
        rates = rates,
    ).value

    fun addToActivity(activity: List<DailyActivity>): List<DailyActivity> {
        val byDay = activity.associateBy { it.date }.toMutableMap()
        converted.groupBy { it.localDate }.forEach { (day, rows) ->
            val known = byDay[day] ?: DailyActivity(day, 0, BigDecimal.ZERO)
            byDay[day] = DailyActivity(
                date = day,
                count = known.count + rows.size,
                spend = known.spend.add(sum(rows.filter { it.isSpend })),
            )
        }
        return byDay.values.toList()
    }

    fun addToRecurring(total: BigDecimal): BigDecimal = if (hasRecurring) total.add(sum(recurring)) else total

    /** The biggest expense once converted, with its (negative) value in [target]; null without any. */
    val biggestExpense: Pair<Transaction, BigDecimal>? = converted
        .filter { it.type == TransactionType.EXPENSE }
        .mapNotNull { expense -> convert(expense.amount, expense)?.let { expense to it } }
        .minWithOrNull(compareBy({ it.second }, { it.first.id }))

    /** Refunds included: they net the spend they refund. */
    private val Transaction.isSpend: Boolean get() = type == TransactionType.EXPENSE || isRefund

    private fun sum(rows: List<Transaction>): BigDecimal = rows
        .groupBy { it.currency to it.localDate }
        .values
        .sumOf { bucket -> convert(bucket.sumOf { it.amount }, bucket.first()) ?: BigDecimal.ZERO }

    /** [amount] at the rate of the day of [like], whose currency it is in. */
    private fun convert(amount: BigDecimal, like: Transaction): BigDecimal? =
        CurrencyConverter.convertOn(amount, like.currency, target, like.localDate, rates)?.amount
}
