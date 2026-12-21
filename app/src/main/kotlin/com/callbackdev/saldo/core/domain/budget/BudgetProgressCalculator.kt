package com.callbackdev.saldo.core.domain.budget

import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetLevel
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.BudgetProgress
import com.callbackdev.saldo.core.domain.model.CategorySpendDayTotal
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** The spend of a set of days in one currency, and whether any of it is an estimate (ADR 40). */
data class ConvertedSpend(
    /** Positive magnitude, never below zero: days of refunds only read as nothing spent. */
    val amount: BigDecimal,
    val includesConverted: Boolean,
)

/**
 * Where a budget stands, from the spend of each day: the one arithmetic behind
 * the budget cards, the threshold notifications, safe-to-spend and the month
 * widgets, so none of them can disagree with another.
 *
 * Pure: the callers read the days (from [firstDay] through today) and the
 * rates. An empty [RateTable] is conversion switched off, and leaves out every
 * day in a currency other than the budget's.
 */
object BudgetProgressCalculator {

    /** The first day whose spend [budgets] need, back to where a carry-over starts; null with no budget. */
    fun firstDay(budgets: List<Budget>, today: LocalDate): LocalDate? = budgets.minOfOrNull { budget ->
        val current = BudgetPeriodCalculator.periodContaining(today, budget.periodRule).start
        budget.carryOver?.let { minOf(it.since, current) } ?: current
    }

    /** The progress of [budget] on [today]; [overall] and [byCategory] may hold more than it needs. */
    fun progressOf(
        budget: Budget,
        today: LocalDate,
        overall: List<SpendDayTotal>,
        byCategory: Map<Long, List<CategorySpendDayTotal>>,
        rates: RateTable,
    ): BudgetProgress {
        val days = when (val categoryId = budget.categoryId) {
            null -> overall
            else -> byCategory[categoryId].orEmpty().map { SpendDayTotal(it.currency, it.day, it.total) }
        }
        return progressOf(budget, today, days, rates)
    }

    /** The progress of [budget] on [today] from the [days] of its own spend. */
    fun progressOf(
        budget: Budget,
        today: LocalDate,
        days: List<SpendDayTotal>,
        rates: RateTable,
    ): BudgetProgress {
        val period = BudgetPeriodCalculator.periodContaining(today, budget.periodRule)
        val carried = carriedInto(period, budget, days, rates)
        val spent = spendIn(budget.currency, days.filter { it.day in period && it.day <= today }, rates)
        val limit = budget.amount.add(carried.amount).max(BigDecimal.ZERO)
        val spentMinor = MoneyMapper.toMinorUnits(spent.amount, budget.currency)
        val limitMinor = MoneyMapper.toMinorUnits(limit, budget.currency)
        return BudgetProgress(
            budget = budget,
            category = null,
            period = period,
            spent = spent.amount,
            // With nothing to spend the bar is full, whatever was spent.
            fraction = if (limitMinor > 0) spentMinor.toFloat() / limitMinor.toFloat() else 1f,
            level = BudgetLevel.of(spentMinor, limitMinor),
            carriedOver = carried.amount,
            includesConvertedSpend = spent.includesConverted || carried.includesConverted,
        )
    }

    /** The spend of [days] in [target]: its own days exactly, the others at the rate of their day. */
    fun spendIn(target: Currency, days: List<SpendDayTotal>, rates: RateTable): ConvertedSpend {
        var total = BigDecimal.ZERO
        var converted = false
        days.forEach { day ->
            if (day.currency == target) {
                total = total.add(day.total)
            } else {
                CurrencyConverter.convertOn(day.total, day.currency, target, day.day, rates)?.let {
                    total = total.add(it.amount)
                    converted = true
                }
            }
        }
        // Signed convention: expenses negative, refunds positive.
        return ConvertedSpend(total.negate().max(BigDecimal.ZERO), converted)
    }

    /**
     * What the closed periods since the carry-over started leave to [current]:
     * each one's own cap minus its spend, handed to the next. An overspend is
     * handed on too, but takes at most one whole period: the cap reaches zero
     * and what is past it is let go, so one exceptional expense does not close
     * a budget for months.
     */
    private fun carriedInto(
        current: BudgetPeriod,
        budget: Budget,
        days: List<SpendDayTotal>,
        rates: RateTable,
    ): Carried {
        val carryOver = budget.carryOver ?: return Carried(BigDecimal.ZERO, false)
        val floor = budget.amount.negate()
        val daysByPeriod = days.groupBy {
            BudgetPeriodCalculator.periodContaining(it.day, budget.periodRule).start
        }
        var amount = carryOver.opening.max(floor)
        var converted = false
        var period = BudgetPeriodCalculator.periodContaining(carryOver.since, budget.periodRule)
        while (period.start < current.start) {
            val spent = spendIn(budget.currency, daysByPeriod[period.start].orEmpty(), rates)
            amount = budget.amount.add(amount).subtract(spent.amount).max(floor)
            converted = converted || spent.includesConverted
            period = BudgetPeriodCalculator.next(period, budget.periodRule)
        }
        return Carried(amount, converted)
    }

    private data class Carried(val amount: BigDecimal, val includesConverted: Boolean)
}
