package com.callbackdev.saldo.feature.dashboard

import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

class MonthComparisonTest {

    private val eur = Currency.getInstance("EUR")
    private val usd = Currency.getInstance("USD")

    private fun spend(day: LocalDate, amount: String, currency: Currency = eur) =
        SpendDayTotal(currency, day, BigDecimal(amount).negate())

    @Test
    fun `each month adds up its own days, and a quiet day keeps the figure before it`() {
        val today = LocalDate.of(2026, 8, 4)
        val comparison = buildMonthComparison(
            days = listOf(
                spend(LocalDate.of(2026, 7, 1), "10.00"),
                spend(LocalDate.of(2026, 7, 31), "5.00"),
                spend(LocalDate.of(2026, 8, 2), "3.00"),
                spend(LocalDate.of(2026, 8, 3), "4.00"),
            ),
            target = eur,
            today = today,
            rates = RateTable.EMPTY,
        )

        assertEquals(31, comparison.previous.size)
        assertEquals(BigDecimal("10.00"), comparison.previous.first())
        assertEquals(BigDecimal("10.00"), comparison.previous[29])
        assertEquals(BigDecimal("15.00"), comparison.previous.last())
        // August leaves from nothing, not from where July ended, and stops at today.
        assertEquals(listOf("0", "3.00", "7.00", "7.00").map(::BigDecimal), comparison.current)
        assertFalse(comparison.includesConverted)
    }

    @Test
    fun `the lines have the length of their own month`() {
        val comparison = buildMonthComparison(emptyList(), eur, LocalDate.of(2026, 3, 1), RateTable.EMPTY)

        assertEquals(28, comparison.previous.size)
        assertEquals(1, comparison.current.size)
    }

    @Test
    fun `a foreign day enters at its rate, and stays out without one`() {
        val today = LocalDate.of(2026, 8, 2)
        val days = listOf(
            spend(today, "1.00"),
            spend(today, "20.00", usd),
        )

        val without = buildMonthComparison(days, eur, today, RateTable.EMPTY)
        assertEquals(BigDecimal("1.00"), without.current.last())
        assertFalse(without.includesConverted)

        val rates = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 7, 31), BigDecimal("2"))))
        val converted = buildMonthComparison(days, eur, today, rates)
        assertEquals(BigDecimal("11.00"), converted.current.last())
        assertTrue(converted.includesConverted)
    }
}
