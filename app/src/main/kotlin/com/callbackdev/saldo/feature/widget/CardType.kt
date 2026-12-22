package com.callbackdev.saldo.feature.widget

import kotlin.math.floor

/*
 * The arithmetic of type on a home-screen card, in dp and sp as plain floats so it stays pure: a
 * launcher draws a card in its own system face, which only a process with a screen can measure
 * ([CardMeasure]). What is measured (how wide a figure is, in ems; how many lines a sentence takes)
 * comes in as a number, and everything decided from it is in RingFit.kt and WordsFit.kt.
 */

/**
 * The height one line of a `TextView` occupies, font padding on: about 1.32 em in the system face,
 * times the reader's font scale, and the pixel the face's metrics are rounded up to.
 */
internal fun lineHeight(sizeSp: Float, fontScale: Float): Float = sizeSp * LineBoxEm * fontScale + LineRounding

/** The height of [lines] lines: the font's padding is paid once, not between two of them. */
internal fun linesHeight(sizeSp: Float, lines: Int, fontScale: Float): Float =
    if (lines <= 0) 0f else lineHeight(sizeSp, fontScale) + sizeSp * BareBoxEm * fontScale * (lines - 1)

/**
 * A line as the family's band counts it under a tall circle: its em box at the reader's text size,
 * nothing more. A `TextView`'s second line takes less than its first, which is the slack a
 * launcher's rounding takes.
 */
internal fun bandLine(sizeSp: Float, fontScale: Float): Float = sizeSp * LineBoxEm * fontScale

/** [lineHeight] read backwards: the largest size whose line fits [room]. */
internal fun sizeForLine(room: Float, fontScale: Float): Float =
    ((room - LineRounding) / (LineBoxEm * fontScale)).coerceAtLeast(0f)

/** The largest size at which a line [em] wide fits [width] whole. */
internal fun spThatFits(width: Float, em: Float, fontScale: Float): Float =
    (width - FitSlack).coerceAtLeast(0f) / (em.coerceAtLeast(MinEm) * fontScale)

/** How wide a line [em] wide is at [sizeSp], with the slack a measured width is given. */
internal fun widthOf(em: Float, sizeSp: Float, fontScale: Float): Float = em * sizeSp * fontScale + FitSlack

/** Rounds a size down to a quarter of a point, so a size that grows with the card does not jitter. */
internal fun quarterPoint(sp: Float): Float = floor(sp * 4f) / 4f

internal const val LineBoxEm = 1.32f
private const val BareBoxEm = 1.2f
private const val LineRounding = 1f
private const val FitSlack = 4f
private const val MinEm = 0.1f
