package com.callbackdev.saldo.feature.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.SizeF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sizes a card is drawn at (ADR 61), and what its grounds may weigh. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class CardSizesTest {

    private fun options(vararg sizes: SizeF) = Bundle().apply {
        putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(*sizes))
    }

    @Test
    fun `the sizes a launcher lists, the upright one first`() {
        val sizes = grantedSizes(options(SizeF(620f, 120f), SizeF(340f, 189f), SizeF(340f, 189f)))
        assertEquals(listOf(WidgetSize(340f, 189f), WidgetSize(620f, 120f)), sizes)
    }

    @Test
    fun `a launcher that lists none still gives the pair in its extremes`() {
        val extremes = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 340)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 620)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 189)
        }
        assertEquals(listOf(WidgetSize(340f, 189f), WidgetSize(620f, 120f)), grantedSizes(extremes))
    }

    @Test
    fun `a launcher that has said nothing gives no size`() {
        assertTrue(grantedSizes(Bundle()).isEmpty())
    }

    /** Past the weight Android allows, an update crashes the app that sent it. */
    @Test
    fun `one update's grounds stay within their budget whatever the card`() {
        // A card as large as the whole screen of a dense phone, both ways, by day and by night.
        val budget = GroundBudget()
        val weights = listOf(1440 to 2800, 2800 to 1300).map { (width, height) ->
            val scale = budget.scaleFor(width, height, images = 2)
            2L * 4 * (width / scale) * (height / scale)
        }
        assertTrue("$weights", weights.sum() <= 1.5 * 4 * 1440 * 3120 / 4)
        assertEquals(GroundBudget.COARSEST, GroundBudget(left = 0).scaleFor(1000, 500, 1))
    }

    @Test
    fun `a four-by-two card upright is painted at its own pixels`() {
        assertEquals(1, GroundBudget().scaleFor(1020, 567, images = 1))
    }
}
