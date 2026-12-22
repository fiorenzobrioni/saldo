package com.callbackdev.saldo.core.domain.budget

import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class BudgetPeriodCalculatorTest {

    private fun day(text: String): LocalDate = LocalDate.parse(text)

    private fun period(on: String, type: BudgetPeriodType, anchor: Int): BudgetPeriod =
        BudgetPeriodCalculator.periodContaining(day(on), BudgetPeriodRule(type, anchor))

    private fun assertPeriod(first: String, last: String, actual: BudgetPeriod) {
        assertEquals(day(first), actual.start)
        assertEquals(day(last), actual.lastDay)
    }

    @Test
    fun `the default rule is the calendar month`() {
        val july = BudgetPeriodCalculator.periodContaining(day("2026-07-12"), BudgetPeriodRule())

        assertEquals(BudgetPeriod.calendarMonthOf(day("2026-07-12")), july)
        assertTrue(july.isCalendarMonth)
    }

    @Test
    fun `a month from the 27th turns on the 27th, across the year too`() {
        assertPeriod("2026-12-27", "2027-01-26", period("2027-01-26", BudgetPeriodType.MONTH, 27))
        assertPeriod("2027-01-27", "2027-02-26", period("2027-01-27", BudgetPeriodType.MONTH, 27))
        assertFalse(period("2027-01-27", BudgetPeriodType.MONTH, 27).isCalendarMonth)
    }

    @Test
    fun `a start past the 28th falls on the last day of a shorter month and then comes back`() {
        listOf(29, 30, 31).forEach { anchor ->
            // 2026 is not a leap year: February ends on the 28th.
            assertPeriod("2026-01-$anchor", "2026-02-27", period("2026-02-27", BudgetPeriodType.MONTH, anchor))
            assertPeriod("2026-02-28", "2026-03-${anchor - 1}", period("2026-02-28", BudgetPeriodType.MONTH, anchor))
            assertEquals(day("2026-03-$anchor"), period("2026-03-$anchor", BudgetPeriodType.MONTH, anchor).start)
        }
        assertEquals(day("2028-02-29"), period("2028-02-29", BudgetPeriodType.MONTH, 31).start)
        assertEquals(day("2026-04-30"), period("2026-05-30", BudgetPeriodType.MONTH, 31).start)
    }

    @Test
    fun `a week starts on its own day`() {
        // July 12th 2026 is a Sunday.
        assertPeriod("2026-07-06", "2026-07-12", period("2026-07-12", BudgetPeriodType.WEEK, 1))
        assertPeriod("2026-07-12", "2026-07-18", period("2026-07-12", BudgetPeriodType.WEEK, 7))
    }

    @Test
    fun `a year starts on the 1st of its month`() {
        assertPeriod("2026-01-01", "2026-12-31", period("2026-07-12", BudgetPeriodType.YEAR, 1))
        assertPeriod("2025-09-01", "2026-08-31", period("2026-07-12", BudgetPeriodType.YEAR, 9))
    }

    @Test
    fun `no rule ever skips or repeats a day`() {
        BudgetPeriodType.entries.forEach { type ->
            type.anchors.forEach { anchor ->
                val rule = BudgetPeriodRule(type, anchor)
                var period = BudgetPeriodCalculator.periodContaining(day("2026-01-01"), rule)
                // Four years, a leap one included.
                while (period.start < day("2030-01-01")) {
                    assertEquals(period, BudgetPeriodCalculator.periodContaining(period.start, rule), "$rule")
                    assertEquals(period, BudgetPeriodCalculator.periodContaining(period.lastDay, rule), "$rule")
                    val next = BudgetPeriodCalculator.next(period, rule)
                    assertEquals(period.endExclusive, next.start, "$rule")
                    period = next
                }
            }
        }
    }

    @Test
    fun `the days left count today and never go below one`() {
        val period = period("2027-01-10", BudgetPeriodType.MONTH, 27)
        assertEquals(31, period.lengthInDays)
        assertEquals(17, period.daysLeft(day("2027-01-10")))
        assertEquals(15, period.daysElapsed(day("2027-01-10")))
        assertEquals(1, period.daysLeft(day("2027-01-26")))
        assertEquals(31, period.daysElapsed(day("2027-01-26")))
    }

    @Test
    fun `a start its type does not have is refused`() {
        assertThrows(IllegalArgumentException::class.java) { BudgetPeriodRule(BudgetPeriodType.WEEK, 8) }
        assertThrows(IllegalArgumentException::class.java) { BudgetPeriodRule(BudgetPeriodType.MONTH, 0) }
        assertThrows(IllegalArgumentException::class.java) { BudgetPeriodRule(BudgetPeriodType.YEAR, 13) }
    }
}
