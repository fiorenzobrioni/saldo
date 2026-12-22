package com.callbackdev.saldo.core.common.money

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency
import java.util.Locale

class MoneyFormatterTest {

    private val eur = Currency.getInstance("EUR")
    private val jpy = Currency.getInstance("JPY")

    @Test
    fun `formats with the locale grouping and decimal separators`() {
        val italian = MoneyFormatter.format(BigDecimal("1234.56"), eur, Locale.ITALY)
        assertTrue(italian.contains("1.234,56"), italian)
        assertTrue(italian.contains("€"), italian)

        val us = MoneyFormatter.format(BigDecimal("1234.56"), eur, Locale.US)
        assertTrue(us.contains("1,234.56"), us)
    }

    @Test
    fun `a card's figure is in whole units, but for small change`() {
        fun whole(amount: String, rounding: RoundingMode = RoundingMode.HALF_UP) =
            MoneyFormatter.formatWhole(BigDecimal(amount), eur, Locale.US, rounding)
        assertEquals("€1,448", whole("1448.49"))
        assertEquals("€1,449", whole("1448.50"))
        // What is left to spend is never rounded up, nor what is over down.
        assertEquals("€551", whole("551.80", RoundingMode.DOWN))
        assertEquals("€12", whole("11.40", RoundingMode.UP))
        // Under ten the cents are the figure; round amounts have none to keep.
        assertEquals("€3.50", whole("3.50"))
        assertEquals("€3", whole("3.00"))
        assertEquals("€0", whole("0"))
        assertEquals("-€105", whole("-105.11"))
        // The exact format is not disturbed by the whole one.
        assertEquals("€1,448.49", MoneyFormatter.format(BigDecimal("1448.49"), eur, Locale.US))
    }

    @Test
    fun `uses the currency fraction digits`() {
        val yen = MoneyFormatter.format(BigDecimal("1250"), jpy, Locale.US)
        assertTrue(yen.contains("1,250"), yen)
        assertFalse(yen.contains("1,250."), yen)
    }

    @Test
    fun `signed format adds an explicit plus only for positive amounts`() {
        val positive = MoneyFormatter.formatSigned(BigDecimal("5.50"), eur, Locale.ITALY)
        assertTrue(positive.startsWith("+"), positive)

        val negative = MoneyFormatter.formatSigned(BigDecimal("-5.50"), eur, Locale.ITALY)
        assertFalse(negative.startsWith("+"), negative)
        assertTrue(negative.contains("5,50"), negative)

        val zero = MoneyFormatter.formatSigned(BigDecimal.ZERO, eur, Locale.ITALY)
        assertFalse(zero.startsWith("+"), zero)
    }
}
