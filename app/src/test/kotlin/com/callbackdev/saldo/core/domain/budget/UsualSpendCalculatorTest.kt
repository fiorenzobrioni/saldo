package com.callbackdev.saldo.core.domain.budget

import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** The reader's usual month, which «At a glance» compares the one under way with (ADR 61). */
class UsualSpendCalculatorTest {

    private val eur = Currency.getInstance("EUR")
    private val today = LocalDate.of(2026, 9, 24)

    private fun spent(date: String, amount: String, currency: Currency = eur) =
        SpendDayTotal(currency, LocalDate.parse(date), BigDecimal(amount).negate())

    private fun usual(vararg days: SpendDayTotal, on: LocalDate = today, rates: RateTable = RateTable.EMPTY) =
        UsualSpendCalculator.usual(eur, days.toList(), on, rates)

    private fun assertAmount(expected: String, actual: BigDecimal?) =
        assertEquals(0, BigDecimal(expected).compareTo(actual), "expected $expected, was $actual")

    @Test
    fun `the average of the last three complete months, whole and by today`() {
        val usual = usual(
            spent("2026-05-02", "9000.00"),
            spent("2026-06-10", "1000.00"), spent("2026-06-28", "200.00"),
            spent("2026-07-24", "1500.00"), spent("2026-07-25", "300.00"),
            spent("2026-08-01", "900.00"),
            spent("2026-09-03", "5000.00"),
        )
        // June 1,200, July 1,800, August 900: neither May, a month too far, nor September, under way.
        assertAmount("1300.00", usual?.month)
        assertAmount("1133.33", usual?.byToday)
        assertEquals(3, usual?.months)
    }

    @Test
    fun `on the last day of a month every month counts whole, however long`() {
        val usual = usual(spent("2026-07-01", "100.00"), spent("2026-07-31", "50.00"), on = LocalDate.of(2026, 9, 30))
        assertAmount("150.00", usual?.byToday)
    }

    @Test
    fun `the last days of February are not lost to a month that has more`() {
        val usual = usual(spent("2027-02-01", "100.00"), spent("2027-02-28", "40.00"), on = LocalDate.of(2027, 3, 30))
        assertAmount("140.00", usual?.byToday)
    }

    @Test
    fun `half a month recorded is not a usual month`() {
        // The ledger began on the 20th of August: nothing yet to compare with.
        assertNull(usual(spent("2026-08-20", "400.00"), spent("2026-08-30", "100.00")))
        // Begun on the 5th, near enough to its start.
        assertAmount("500.00", usual(spent("2026-08-05", "400.00"), spent("2026-08-30", "100.00"))?.month)
    }

    @Test
    fun `a month the ledger was not kept is a gap, not a month of zero`() {
        val usual = usual(spent("2026-05-03", "1.00"), spent("2026-06-20", "600.00"), spent("2026-08-20", "1000.00"))
        assertAmount("800.00", usual?.month)
        assertEquals(2, usual?.months)
    }

    @Test
    fun `a month before the ledger is no comparison`() {
        assertNull(usual())
        assertNull(usual(spent("2026-09-02", "80.00")))
        // Refunds alone leave nothing spent, and a share of nothing.
        assertNull(usual(spent("2026-05-01", "1.00"), spent("2026-08-02", "-30.00")))
    }

    @Test
    fun `another currency counts at its own day's rate, and says so`() {
        val usd = Currency.getInstance("USD")
        val rates = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 8, 1), BigDecimal("2"))))
        val days = arrayOf(spent("2026-08-02", "100.00"), spent("2026-08-03", "80.00", usd))
        val converted = usual(*days, rates = rates)
        assertAmount("140.00", converted?.month)
        assertTrue(converted?.includesConverted == true)
        val exact = usual(*days)
        assertAmount("100.00", exact?.month)
        assertFalse(exact?.includesConverted == true)
    }

    @Test
    fun `the days it needs reach a month past the ones it averages`() {
        assertEquals(LocalDate.of(2026, 5, 1), UsualSpendCalculator.firstDay(today))
    }

    // --- The pace of a day, which the end-of-month estimate subtracts (ADR 30) ---

    private fun pace(vararg days: SpendDayTotal, on: LocalDate = today, rates: RateTable = RateTable.EMPTY) =
        UsualSpendCalculator.dailyPace(eur, days.toList(), on, rates)

    @Test
    fun `the pace is that of the complete months, over their own days`() {
        // July and August, 62 days: the fridge of September is not a habit.
        val pace = pace(
            spent("2026-07-02", "310.00"), spent("2026-08-15", "310.00"), spent("2026-09-03", "900.00"),
        )
        assertAmount("10.00", pace)
    }

    @Test
    fun `before a complete month the pace is that of the days since the ledger began`() {
        // From the 20th of August to the 24th of September: 36 days.
        assertAmount("5.00", pace(spent("2026-08-20", "100.00"), spent("2026-09-10", "80.00")))
    }

    @Test
    fun `less than a week recorded has no pace`() {
        assertNull(pace())
        assertNull(pace(spent("2026-09-19", "900.00")))
        assertAmount("10.00", pace(spent("2026-09-18", "70.00")))
    }

    @Test
    fun `refunds lower the pace, never below zero`() {
        assertAmount("2.00", pace(spent("2026-08-01", "100.00"), spent("2026-08-09", "-38.00")))
        assertAmount("0.00", pace(spent("2026-08-01", "10.00"), spent("2026-08-09", "-38.00")))
    }
}
