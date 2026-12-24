package com.callbackdev.saldo.feature.stats

import com.callbackdev.saldo.core.domain.money.MoneyMapper
import java.util.Currency

/** The y axis of a chart of amounts, in minor units: from [min] to [max] in whole [step]s. */
internal data class AmountScale(val min: Long, val max: Long, val step: Long)

/**
 * The axis for [valuesMinor]: zero always on it, at most [MAX_STEPS] steps of 1, 2 or 5 times a
 * power of ten whole units, so there are few lines and every label is a round figure.
 */
internal fun amountScale(valuesMinor: List<Long>, currency: Currency): AmountScale {
    val low = minOf(0L, valuesMinor.minOrNull() ?: 0L)
    val high = maxOf(0L, valuesMinor.maxOrNull() ?: 0L)
    val steps = roundSteps(currency)
    val step = steps.first { ceilDiv(high, it) - Math.floorDiv(low, it) <= MAX_STEPS }
    val max = ceilDiv(high, step) * step
    val min = Math.floorDiv(low, step) * step
    // Nothing but zeros still needs an axis to lie on.
    return AmountScale(min = min, max = if (max == min) min + step else max, step = step)
}

/** [Math.ceilDiv] is newer than the oldest Android the app runs on. */
private fun ceilDiv(value: Long, divisor: Long): Long = -Math.floorDiv(-value, divisor)

/** One, two and five units, ten, twenty and fifty, and so on, in minor units. */
private fun roundSteps(currency: Currency): Sequence<Long> {
    val unit = (1..MoneyMapper.fractionDigits(currency)).fold(1L) { acc, _ -> acc * TEN }
    return generateSequence(unit) { it * TEN }.flatMap { power -> STEP_MULTIPLES.map { it * power } }
}

private const val TEN = 10L
private const val MAX_STEPS = 4L
private val STEP_MULTIPLES = listOf(1L, 2L, 5L)
