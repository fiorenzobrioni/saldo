package com.callbackdev.saldo.feature.widget

import android.app.Application
import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Nothing a widget prints is cut, at any reference grant, in English and
 * Italian, at three text sizes, with every line drawn 5% wider than measured
 * ([STRETCH]): what a launcher on another face may do. `WidgetLayoutTest` pins
 * the arithmetic; this draws the real `RemoteViews` in the system face and looks.
 *
 * The breakpoints are the ones a provider hands the launcher at that text
 * size. A name the user typed (a category, the pinned account) may end in an
 * ellipsis by design; any other text must be whole.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class)
class WidgetFitTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun cuts(locale: String): List<String> = listOf(1f, 1.15f, 1.3f).flatMap { scale ->
        RuntimeEnvironment.setQualifiers("$locale-w411dp-h891dp-xhdpi")
        RuntimeEnvironment.setFontScale(scale)
        cases().flatMap { case ->
            case.grants().flatMap { (width, height) ->
                val view = WidgetRendering.inflate(context, case.data, case.sizes, width, height, STRETCH)
                WidgetRendering.cuts(view, allowEllipsis = ::isUserName)
                    .map { "${case.name} ${width.toInt()}x${height.toInt()} @$scale: $it" }
            }
        } + monthCases().flatMap { (name, kind, data) ->
            MonthHeights.flatMap { height ->
                WidgetRendering.Widths.flatMap { width ->
                    val view = WidgetRendering.inflateMonth(context, kind, data, width, height, STRETCH)
                    WidgetRendering.cuts(view, allowEllipsis = ::isUserName)
                        .map { "$name ${width.toInt()}x${height.toInt()} @$scale: $it" }
                }
            }
        }
    }

    /** The month widgets (ADR 54): figures shown, hidden by the app lock, over budget, no budget, not set up. */
    private fun monthCases(): List<Triple<String, MonthWidgetKind, MonthWidgetData>> = MonthWidgetKind.entries.flatMap { kind ->
        listOf(
            Triple("$kind", kind, WidgetRendering.monthData()),
            Triple("$kind locked", kind, WidgetRendering.monthData(amounts = false)),
            Triple("$kind over", kind, WidgetRendering.monthData(over = true)),
            Triple("$kind used up", kind, WidgetRendering.monthData(usedUp = true)),
            Triple("$kind own period", kind, WidgetRendering.monthData(period = OwnPeriod)),
            Triple("$kind own period locked", kind, WidgetRendering.monthData(amounts = false, period = OwnPeriod)),
            Triple("$kind no budget", kind, WidgetRendering.monthData(budget = false)),
            Triple("$kind no budget locked", kind, WidgetRendering.monthData(budget = false, amounts = false)),
            Triple("$kind setup", kind, WidgetRendering.monthData(ready = false)),
        )
    }

    private fun cases() = listOf(
        Case("grid", gridWidgetSizes(context.resources.configuration.fontScale), WidgetRendering.Heights, WidgetRendering.data(context)),
        Case(
            "grid pinned to an account",
            gridWidgetSizes(context.resources.configuration.fontScale),
            WidgetRendering.Heights,
            WidgetRendering.data(context, accountName = "Joint current account"),
        ),
        // Squashed to one launcher row: the two buttons, the shape that was its own widget until Fase 45.
        Case("one row", gridWidgetSizes(context.resources.configuration.fontScale), OneRow, WidgetRendering.data(context)),
        Case("setup", gridWidgetSizes(context.resources.configuration.fontScale), WidgetRendering.Heights, WidgetRendering.data(context, ready = false)),
    )

    @Test
    @Config(qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
    fun `nothing is cut in English`() {
        val found = cuts("en-rGB")
        assertTrue(found.joinToString("\n"), found.isEmpty())
    }

    @Test
    @Config(qualifiers = "it-rIT-w411dp-h891dp-xhdpi")
    fun `nothing is cut in Italian`() {
        val found = cuts("it-rIT")
        assertTrue(found.joinToString("\n"), found.isEmpty())
    }

    private class Case(
        val name: String,
        val sizes: List<WidgetSize>,
        val heights: List<Float>,
        val data: QuickAddWidgetData,
    ) {
        fun grants(): List<Pair<Float, Float>> = heights.flatMap { h -> WidgetRendering.Widths.map { w -> w to h } }
    }

    /** The category names under the tiles and the pinned account's badge: the user's words. */
    private fun isUserName(text: TextView): Boolean {
        if (text.id == View.NO_ID) return false
        val name = context.resources.getResourceEntryName(text.id)
        // The month card's next charge carries the name of the reader's rule (ADR 54).
        return name == "widget_badge" || name.startsWith("widget_tile_label_") || name == "widget_words_next"
    }

    private companion object {
        const val STRETCH = 1.05f
        val OneRow = listOf(85f)

        /** One row and the two reference heights the month cards are placed at most. */
        val MonthHeights = listOf(85f, 189f, 293f)

        /** A month from the 27th: its days are longer to say than a month's name. */
        val OwnPeriod = BudgetPeriod(LocalDate.of(2026, 9, 27), LocalDate.of(2026, 10, 27))
    }
}
