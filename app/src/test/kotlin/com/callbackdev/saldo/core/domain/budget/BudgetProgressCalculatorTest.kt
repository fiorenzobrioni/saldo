package com.callbackdev.saldo.core.domain.budget

import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetCarryOver
import com.callbackdev.saldo.core.domain.model.BudgetLevel
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.rates.RateTable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** The carry-over (ADR 59): what one period leaves to the next, always worked out from the movements. */
class BudgetProgressCalculatorTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val usd: Currency = Currency.getInstance("USD")
    private val today: LocalDate = LocalDate.of(2026, 7, 12)

    private fun budget(
        amount: String = "100.00",
        since: String? = null,
        opening: String = "0.00",
        rule: BudgetPeriodRule = BudgetPeriodRule(),
    ) = Budget(
        id = 1L,
        categoryId = null,
        amount = BigDecimal(amount),
        currency = eur,
        periodRule = rule,
        carryOver = since?.let { BudgetCarryOver(LocalDate.parse(it), BigDecimal(opening)) },
    )

    private fun spend(day: String, amount: String, currency: Currency = eur) =
        SpendDayTotal(currency, LocalDate.parse(day), BigDecimal(amount))

    private fun progress(budget: Budget, vararg days: SpendDayTotal) =
        BudgetProgressCalculator.progressOf(budget, today, days.toList(), RateTable.EMPTY)

    @Test
    fun `without carry-over every period starts afresh`() {
        val progress = progress(budget(), spend("2026-06-10", "-20.00"), spend("2026-07-03", "-30.00"))

        assertEquals(0, progress.carriedOver.signum())
        assertEquals(BigDecimal("100.00"), progress.limit)
        assertEquals(BigDecimal("30.00"), progress.spent)
    }

    @Test
    fun `what is left raises the next cap, period after period, empty ones included`() {
        // April leaves 60, May (nothing spent) 100 more, June 90 more.
        val progress = progress(
            budget(since = "2026-04-01"),
            spend("2026-04-10", "-40.00"),
            spend("2026-06-30", "-10.00"),
            spend("2026-07-01", "-30.00"),
        )

        assertEquals(BigDecimal("250.00"), progress.carriedOver)
        assertEquals(BigDecimal("350.00"), progress.limit)
        assertEquals(BigDecimal("320.00"), progress.remaining)
    }

    @Test
    fun `overspending lowers the next cap`() {
        val progress = progress(budget(since = "2026-06-01"), spend("2026-06-10", "-130.00"))

        assertEquals(BigDecimal("-30.00"), progress.carriedOver)
        assertEquals(BigDecimal("70.00"), progress.limit)
    }

    @Test
    fun `an exceptional expense takes one period at most, not months`() {
        // May overspends by 900: June has nothing, and July is whole again.
        val inJune = BudgetProgressCalculator.progressOf(
            budget(since = "2026-05-01"),
            LocalDate.of(2026, 6, 15),
            listOf(spend("2026-05-10", "-1000.00")),
            RateTable.EMPTY,
        )
        assertEquals(0, inJune.limit.signum())
        assertEquals(1f, inJune.fraction)
        // Nothing to spend, but nothing overspent either.
        assertEquals(BudgetLevel.WARNING, inJune.level)

        val inJuly = progress(budget(since = "2026-05-01"), spend("2026-05-10", "-1000.00"))
        assertEquals(0, inJuly.carriedOver.signum())
        assertEquals(BigDecimal("100.00"), inJuly.limit)
    }

    @Test
    fun `with no room the first cent is over`() {
        val progress = progress(
            budget(since = "2026-07-01", opening = "-100.00"),
            spend("2026-07-02", "-0.01"),
        )
        assertEquals(BudgetLevel.OVER, progress.level)
        assertEquals(BigDecimal("-0.01"), progress.remaining)
    }

    @Test
    fun `the opening counts and the days before the start do not`() {
        val progress = progress(
            budget(since = "2026-06-01", opening = "25.00"),
            spend("2026-05-20", "-500.00"),
            spend("2026-06-10", "-80.00"),
        )
        // 25 carried into June, plus the 20 June leaves.
        assertEquals(BigDecimal("45.00"), progress.carriedOver)
    }

    @Test
    fun `a period of refunds only leaves its whole cap, no more`() {
        val progress = progress(budget(since = "2026-06-01"), spend("2026-06-10", "50.00"))
        assertEquals(BigDecimal("100.00"), progress.carriedOver)
    }

    @Test
    fun `a movement edited in a closed period moves the cap of this one`() {
        val before = progress(budget(since = "2026-06-01"), spend("2026-06-10", "-60.00"))
        val after = progress(budget(since = "2026-06-01"), spend("2026-06-10", "-70.00"))
        assertEquals(BigDecimal("40.00"), before.carriedOver)
        assertEquals(BigDecimal("30.00"), after.carriedOver)
    }

    @Test
    fun `the carry-over follows the budget's own periods`() {
        // Weeks from Monday: June 29th leaves 5, July 6th to 12th is the current one.
        val weekly = budget(amount = "20.00", since = "2026-06-29", rule = BudgetPeriodRule(BudgetPeriodType.WEEK, 1))
        val progress = progress(weekly, spend("2026-07-05", "-15.00"), spend("2026-07-06", "-4.00"))

        assertEquals(BigDecimal("5.00"), progress.carriedOver)
        assertEquals(BigDecimal("4.00"), progress.spent)
    }

    @Test
    fun `a future day of the period is not spent yet, and another currency needs a rate`() {
        val progress = progress(
            budget(since = "2026-06-01"),
            spend("2026-06-10", "-60.00", usd),
            spend("2026-07-12", "-10.00"),
            spend("2026-07-13", "-99.00"),
            spend("2026-07-01", "-50.00", usd),
        )
        assertEquals(BigDecimal("10.00"), progress.spent)
        assertEquals(BigDecimal("100.00"), progress.carriedOver)
        assertFalse(progress.includesConvertedSpend)
    }

    @Test
    fun `the days to read go back to the earliest start`() {
        assertNull(BudgetProgressCalculator.firstDay(emptyList(), today))
        assertEquals(
            LocalDate.of(2026, 6, 27),
            BudgetProgressCalculator.firstDay(
                listOf(budget(), budget(rule = BudgetPeriodRule(BudgetPeriodType.MONTH, 27))),
                today,
            ),
        )
        assertEquals(
            LocalDate.of(2026, 3, 1),
            BudgetProgressCalculator.firstDay(listOf(budget(since = "2026-03-01"), budget()), today),
        )
    }
}
