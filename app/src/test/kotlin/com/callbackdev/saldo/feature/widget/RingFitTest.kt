package com.callbackdev.saldo.feature.widget

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The ring cards' arithmetic at the reference grants (ADR 61). */
class RingFitTest {

    private fun circle(width: Float, height: Float, scale: Float = 1f): Float = RingFit.plan(spec(width, height, scale)).circle

    private fun spec(width: Float, height: Float, scale: Float = 1f) = RingSpec(
        width = width,
        height = height,
        fontScale = scale,
        heroEm = 3.6f,
        rowFigureEm = 3.9f,
        cellFigureEm = 3.8f,
        rowLineEms = listOf(8.2f, 5.7f),
        nameEms = listOf(8.5f, 5f),
        farEms = listOf(10.5f),
        farTwoLineEms = listOf(6.4f),
        noteLines = listOf(if (width < RingFit.WideMin) 2 else 1),
        detailLines = listOf(1),
    )

    /**
     * The family's circle, the same numbers the developer's other apps pin in their own tests: two
     * cards of one size side by side on a home screen show one circle.
     */
    @Test
    fun `the circle at every reference grant is the family's`() {
        val expected = mapOf(
            (85f to 85f) to 69f, (85f to 189f) to 69f, (85f to 293f) to 69f,
            (159f to 85f) to 44f, (250f to 85f) to 56f, (340f to 85f) to 56f,
            (159f to 189f) to 52.75f, (250f to 189f) to 73.75f, (340f to 189f) to 73.75f,
            (159f to 293f) to 104f, (250f to 293f) to 104f, (340f to 293f) to 119.25f,
            (188f to 218f) to 81.75f,
        )
        expected.forEach { (size, side) -> assertEquals(side, circle(size.first, size.second), "$size") }
    }

    @Test
    fun `with the days or the other budgets the circle stays the family's`() {
        listOf(340f to 189f, 340f to 293f).forEach { (width, height) ->
            val alone = circle(width, height)
            assertEquals(alone, RingFit.plan(spec(width, height).copy(days = true)).circle)
            val others = spec(width, height).copy(others = 3, besideDetailLines = listOf(1), besideNoteLines = listOf(1))
            assertEquals(alone, RingFit.plan(others).circle)
        }
    }

    /** A dense grid or a large display size grants less than the 72 dp a tall card's circle needs. */
    @Test
    fun `a cell narrower than the smallest circle's card still has its plan`() {
        for (width in 40..119) {
            for (height in 40..400 step 10) {
                RingFit.nameBeside(width.toFloat(), height.toFloat(), 1.3f)
                assertEquals(RingForm.CELL, RingFit.plan(spec(width.toFloat(), height.toFloat(), 1.3f)).form)
            }
        }
    }

    @Test
    fun `each grant has its form`() {
        fun form(width: Float, height: Float) =
            RingFit.plan(spec(width, height).copy(days = true)).form
        assertEquals(RingForm.CELL, form(85f, 85f))
        assertEquals(RingForm.CELL, form(85f, 293f))
        assertEquals(RingForm.ROW, form(159f, 85f))
        assertEquals(RingForm.ROW, form(340f, 85f))
        assertEquals(RingForm.TALL, form(159f, 189f))
        assertEquals(RingForm.TALL, form(250f, 189f))
        assertEquals(RingForm.DAYS, form(340f, 189f))
    }

    @Test
    fun `a two-by-two holds the figure, two lines of sentence and the last words, exactly`() {
        val plan = RingFit.plan(spec(159f, 189f))
        assertEquals(WidgetType.HERO, plan.heroSp)
        assertEquals(2, plan.noteLines)
        assertEquals(1, plan.detailLines)
        val words = bandLine(plan.heroSp, 1f) + bandLine(WidgetType.BODY, 1f) * 3
        assertTrue(plan.circle + words <= 189f - 28f, "${plan.circle} + $words")
    }

    @Test
    fun `a tall card's circle and words fit its height at every grant and text size`() {
        for (scale in listOf(1f, 1.15f, 1.3f, 1.5f, 2f)) {
            for (width in listOf(159f, 188f, 250f)) {
                for (height in listOf(160f, 189f, 218f, 293f, 397f)) {
                    val plan = RingFit.plan(spec(width, height, scale))
                    val words = bandLine(plan.heroSp, scale) +
                        bandLine(WidgetType.BODY, scale) * (plan.noteLines + plan.detailLines)
                    assertTrue(plan.circle + words <= height - 28f + 0.01f, "$width by $height at $scale")
                }
            }
        }
    }

    @Test
    fun `a row's line gives a size before the far edge goes without its sentence`() {
        val plan = RingFit.plan(spec(340f, 85f))
        assertEquals(0, plan.line)
        assertEquals(14f, plan.lineSp)
        assertEquals(0, plan.far)
        assertEquals(2, plan.farLines)
        // With nothing for the far edge it has no reason to.
        assertEquals(16f, RingFit.plan(spec(340f, 85f).copy(farEms = emptyList(), farTwoLineEms = emptyList())).lineSp)
    }

    @Test
    fun `a row's shortest line is never taken to make room at the far edge`() {
        val wide = spec(340f, 85f).copy(rowLineEms = listOf(20f, 13f, 4f), farEms = listOf(9f), farTwoLineEms = listOf(6f))
        val plan = RingFit.plan(wide)
        assertEquals(1, plan.line)
        assertEquals(-1, plan.far)
    }

    @Test
    fun `the other budgets that do not fit are counted in the last slot`() {
        val base = spec(340f, 189f).copy(besideDetailLines = listOf(1), besideNoteLines = listOf(1))
        val four = checkNotNull(RingFit.plan(base.copy(others = 4)).slots)
        assertEquals(4 to 0, four.shown to four.more)
        val six = checkNotNull(RingFit.plan(base.copy(others = 6)).slots)
        assertEquals(3 to 3, six.shown to six.more)
    }

    @Test
    fun `under a row of others too tall for them the words stand beside the circle`() {
        val plan = RingFit.plan(spec(340f, 189f).copy(others = 3, besideDetailLines = listOf(1), besideNoteLines = listOf(1)))
        assertEquals(OthersWords.BESIDE, plan.words)
        assertEquals(1, plan.noteLines)
        assertEquals(1, plan.detailLines)
        assertTrue(plan.besideHeight <= plan.zone)
    }

    @Test
    fun `the days need bars tall enough to read, or the card goes without them`() {
        val plan = RingFit.plan(spec(340f, 189f).copy(days = true))
        assertTrue(plan.barsHeight > 40f, "${plan.barsHeight}")
        assertEquals(RingForm.TALL, RingFit.plan(spec(340f, 160f, 1.5f).copy(days = true)).form)
    }

    @Test
    fun `only a wide card or one three rows tall keeps the other budgets`() {
        assertTrue(RingFit.holdsOthers(340f, 189f))
        assertTrue(RingFit.holdsOthers(159f, 293f))
        listOf(159f to 189f, 250f to 189f, 340f to 85f, 85f to 293f).forEach { (width, height) ->
            assertTrue(!RingFit.holdsOthers(width, height), "$width by $height")
        }
    }

    @Test
    fun `a rent does not flatten the other days of the month`() {
        assertEquals(80f, RingFit.daysScale(listOf(720f, 0f, 80f, 45f, 12f)))
        // Two such days, a rent and an insurance.
        assertEquals(80f, RingFit.daysScale(listOf(720f, 300f, 80f, 45f)))
        // A dear day among dear days is the scale itself.
        assertEquals(150f, RingFit.daysScale(listOf(142f, 150f, 96f, 9f)))
        // One day alone has nothing to dwarf, and a month with no spend still has a scale.
        assertEquals(50f, RingFit.daysScale(listOf(50f)))
        assertEquals(1f, RingFit.daysScale(listOf(0f, 0f)))
    }
}
