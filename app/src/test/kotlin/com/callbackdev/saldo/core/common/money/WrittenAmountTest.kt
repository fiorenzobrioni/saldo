package com.callbackdev.saldo.core.common.money

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Amounts copied from a bank's page or a message, in an Italian phone unless said otherwise. */
class WrittenAmountTest {

    private fun find(text: String, digits: Int = 2, grouping: Char = '.', negative: Boolean = false): String? =
        WrittenAmount.find(text, digits, grouping, negative)

    @Test
    fun `both separators read the last one as decimal, whatever the locale`() {
        assertEquals("1234.56", find("1.234,56 €"))
        assertEquals("1234.56", find("$1,234.56"))
        assertEquals("1234567.80", find("1.234.567,80"))
    }

    @Test
    fun `a figure grouped by spaces or apostrophes is one figure`() {
        assertEquals("1234.56", find("1 234,56"))
        assertEquals("1234567.89", find("CHF 1'234'567.89"))
        assertEquals("1234.50", find("1\u202F234,50\u00A0€"))
    }

    @Test
    fun `a single separator follows the locale only where it can group`() {
        assertEquals("12.50", find("12,50"))
        assertEquals("12.50", find("12.50"))
        assertEquals("1234", find("1.234"))
        assertNull(find("1.234", grouping = ','))
    }

    @Test
    fun `decimals the currency cannot hold are refused, not dropped`() {
        assertNull(find("12.50", digits = 0))
        assertNull(find("1,234.567"))
        assertEquals("1234", find("1,234.00", digits = 0))
        assertEquals("1234.567", find("1,234.567", digits = 3))
    }

    @Test
    fun `the sign is kept only where the field takes one`() {
        assertEquals("-45.90", find("-45,90 €", negative = true))
        assertEquals("-45.90", find("€ \u221245,90", negative = true))
        assertEquals("45.90", find("-45,90 €"))
        assertEquals("45.90", find("ordine 2-A: 45,90".removePrefix("ordine 2-A: "), negative = true))
    }

    @Test
    fun `no figure, several figures or an endless one are no amount`() {
        assertNull(find("Pizza"))
        assertNull(find(""))
        assertNull(find("23/12/2026 45,00"))
        assertNull(find("1234567890123"))
    }
}
