package com.callbackdev.saldo.feature.widget

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.hypot

/** How the cards write what they say: a capital where a line begins, and a date that reads as one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "it-rIT-w411dp-h891dp-xhdpi")
class WidgetLinesTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Every line of every situation at every reference grant: a sentence begins with a capital, a figure with itself. */
    private fun lowercase(): List<String> = SaldoWidgetKind.entries.flatMap { kind ->
        WidgetRendering.cases(kind).flatMap { case ->
            WidgetRendering.Grants.flatMap { (width, height) ->
                val lines = WidgetRendering.texts(
                    WidgetRendering.inflate(context, kind, width, height, case.data, case.config),
                ).filter { it.isDrawn() }.flatMap { it.text.split("\n") }
                val name = "$kind ${case.name} ${width.toInt()}x${height.toInt()}"
                // A one-cell ring may have no line under it; any other card has some to look at.
                assertTrue("$name says nothing", lines.isNotEmpty() || width < RingFit.CellMaxWidth)
                lines.filter { it.firstOrNull()?.isLowerCase() == true }.map { "$name: «$it»" }
            }
        }
    }

    private fun TextView.isDrawn(): Boolean =
        generateSequence<View>(this) { it.parent as? View }.all { it.visibility == View.VISIBLE }

    @Test
    fun `every line begins with a capital in Italian`() {
        assertEquals("", lowercase().joinToString("\n"))
    }

    @Test
    @Config(qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
    fun `every line begins with a capital in English`() {
        assertEquals("", lowercase().joinToString("\n"))
    }

    @Test
    fun `a name the reader typed keeps its own letters`() {
        val data = WidgetRendering.data(
            budgets = listOf(WidgetRendering.budget(2, "iCloud", null, "20.00", "5.00")),
            charges = WidgetRendering.charge("eBay"),
        )
        val config = WidgetConfig.defaultFor(SaldoWidgetKind.BUDGET)
        val words = CardWords(context, data, config)
        val card = words.budget(data.budgets.single(), emptyList())
        assertEquals("iCloud", card.name)
        assertTrue(card.rowLines.first().startsWith("iCloud · fino a "))
        assertEquals("eBay", words.words().charges.single().name)
    }

    private fun firstMonthCentre(): RingArt.Centre {
        val data = WidgetRendering.data(usual = null)
        return CardWords(context, data, WidgetConfig.defaultFor(SaldoWidgetKind.GLANCE)).glance().art.centre
    }

    @Test
    fun `before a month to compare with the ring holds the date and not a bare number`() {
        assertEquals(RingArt.Centre.Date("24", "set"), firstMonthCentre())
        RuntimeEnvironment.setQualifiers("en-rGB")
        assertEquals("24", (firstMonthCentre() as RingArt.Centre.Date).day)
    }

    @Test
    fun `the date stays clear of the ring at every size`() {
        val inks = ArtInks(fill = Color.TRANSPARENT, track = Color.TRANSPARENT, ink = Color.WHITE, over = Color.RED)
        val painter = RingPainter(CardMeasure(context))
        // «Sept» is the widest month in the two languages, 28 the widest day.
        val art = RingArt(0.5f, null, FillInk.ACCENT, RingArt.Centre.Date("28", "Sept"))
        for (side in listOf(RingFit.CellCircleMin, RingFit.RowCircleMin, RingFit.RowCircleMax, 72f, RingFit.CircleCeiling)) {
            val reach = reach(painter.ring(side, art, inks)) / side
            assertTrue("at $side the date reaches $reach", reach in 0.1f..0.36f)
        }
    }

    /** How far from the centre anything is painted, in dp. */
    private fun reach(bitmap: Bitmap): Float {
        val middle = bitmap.width / 2f
        var most = 0f
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            if (Color.alpha(bitmap.getPixel(x, y)) > 64) most = maxOf(most, hypot(x + 0.5f - middle, y + 0.5f - middle))
        }
        return most / context.resources.displayMetrics.density
    }
}
