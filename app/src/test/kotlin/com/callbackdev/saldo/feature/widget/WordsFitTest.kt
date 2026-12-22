package com.callbackdev.saldo.feature.widget

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The arithmetic of «In words» at the reference grants (ADR 61). */
class WordsFitTest {

    private fun spec(width: Float, height: Float, scale: Float = 1f, charges: Int = 4) = WordsSpec(
        width = width,
        height = height,
        fontScale = scale,
        heroEm = 2.8f,
        eyebrowEms = listOf(10.3f, 6.8f),
        sentenceEms = listOf(12f, 6.5f),
        sentenceTwoLineEms = listOf(6.6f, 4f),
        factEm = 9f,
        factTwoLineEm = 6f,
        charges = charges,
    )

    @Test
    fun `each grant has its form`() {
        fun form(width: Float, height: Float, charges: Int = 4) = WordsFit.plan(spec(width, height, charges = charges)).form
        assertEquals(WordsForm.LINE, form(85f, 85f))
        assertEquals(WordsForm.LINE, form(159f, 85f))
        assertEquals(WordsForm.ROW, form(250f, 85f))
        assertEquals(WordsForm.ROW, form(340f, 85f))
        assertEquals(WordsForm.STACK, form(159f, 189f))
        assertEquals(WordsForm.TABLE, form(250f, 189f))
        assertEquals(WordsForm.TABLE, form(340f, 189f))
        // With no charge ahead there is no table to leave room for.
        assertEquals(WordsForm.STACK, form(340f, 189f, charges = 0))
    }

    @Test
    fun `a two-row table lists two charges on three cells and three on four`() {
        assertEquals(2, WordsFit.plan(spec(250f, 189f)).rows)
        assertEquals(3, WordsFit.plan(spec(340f, 189f)).rows)
        assertEquals(1, WordsFit.plan(spec(340f, 189f, charges = 1)).rows)
    }

    @Test
    fun `beside the figure a long sentence takes two lines`() {
        val plan = WordsFit.plan(spec(340f, 189f))
        assertEquals(0, plan.sentence)
        assertEquals(2, plan.sentenceLines)
        assertTrue(plan.farWidth > 0f)
    }

    @Test
    fun `what the charges leave grows the figure`() {
        assertTrue(WordsFit.plan(spec(250f, 293f)).heroSp > WordsFit.plan(spec(250f, 189f, charges = 2)).heroSp)
        assertTrue(WordsFit.plan(spec(250f, 397f)).heroSp <= 56f)
    }

    @Test
    fun `every form fits its height at every text size`() {
        val scales = listOf(1f, 1.15f, 1.3f, 1.5f, 2f)
        val grants = listOf(85f, 159f, 188f, 250f, 340f).flatMap { w -> listOf(85f, 160f, 189f, 293f).map { w to it } }
        scales.forEach { scale -> grants.forEach { (width, height) -> assertFits(width, height, scale) } }
    }

    private fun assertFits(width: Float, height: Float, scale: Float) {
        val plan = WordsFit.plan(spec(width, height, scale))
        val beside = plan.form == WordsForm.TABLE && plan.farWidth > 0f
        val under = height >= RingFit.TallMinHeight && !beside
        val lines = if (under) plan.sentenceLines + plan.factLines else 0
        val eyebrow = if (plan.eyebrow >= 0) lineHeight(plan.eyebrowSp, scale) else 0f
        val used = eyebrow + lineHeight(plan.heroSp, scale) + lineHeight(WidgetType.BODY, scale) * (lines + plan.rows)
        val inset = if (height < RingFit.TallMinHeight) RingFit.PaddingSnug else RingFit.Padding
        assertTrue(used <= height - inset * 2 + 0.01f, "$width by $height at $scale uses $used, ${plan.form}")
    }
}
