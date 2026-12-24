package com.callbackdev.saldo.feature.stats

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Currency

class AmountScaleTest {

    private val eur = Currency.getInstance("EUR")
    private val yen = Currency.getInstance("JPY")

    @Test
    fun `the axis runs from zero in a few round steps`() {
        // 2,450.00 at most: 0, 1000, 2000, 3000.
        assertEquals(AmountScale(0, 300_000, 100_000), amountScale(listOf(0, 42_000, 245_000), eur))
        assertEquals(AmountScale(0, 80_000, 20_000), amountScale(listOf(80_000), eur))
    }

    @Test
    fun `a balance below zero keeps zero on the axis`() {
        assertEquals(AmountScale(-50_000, 150_000, 50_000), amountScale(listOf(-30_000, 120_000), eur))
        assertEquals(AmountScale(-20_000, 0, 5_000), amountScale(listOf(-17_000), eur))
    }

    @Test
    fun `the step is never less than a whole unit, whatever the currency`() {
        assertEquals(AmountScale(0, 100, 100), amountScale(listOf(35), eur))
        assertEquals(AmountScale(0, 4, 1), amountScale(listOf(4), yen))
    }

    @Test
    fun `nothing but zeros still has an axis`() {
        assertEquals(AmountScale(0, 100, 100), amountScale(listOf(0, 0), eur))
        assertEquals(AmountScale(0, 100, 100), amountScale(emptyList(), eur))
    }

    @Test
    fun `every value is inside, in four steps at most`() {
        for (value in listOf(1L, 99L, 100L, 401L, 12_345L, 999_999L, 1_000_001L, 87_654_321L)) {
            for (values in listOf(listOf(value), listOf(-value), listOf(-value, value / 3))) {
                val scale = amountScale(values, eur)
                assertTrue(values.all { it in scale.min..scale.max }, "$values in $scale")
                assertTrue((scale.max - scale.min) / scale.step <= 4, "$values on $scale")
                assertEquals(0L, scale.min % scale.step)
            }
        }
    }
}
