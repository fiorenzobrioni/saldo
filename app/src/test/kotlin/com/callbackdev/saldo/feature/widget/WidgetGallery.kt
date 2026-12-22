package com.callbackdev.saldo.feature.widget

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import com.callbackdev.saldo.feature.widget.WidgetRendering.saveTo
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every form of every card at the reference grants, drawn to `app/build/screenshots` to be looked
 * at after a change to a card. Not an assertion ([WidgetFitTest] is), and only on request:
 * `./gradlew testDebugUnitTest -PwidgetGallery --tests "*.WidgetGallery"`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "it-rIT-w411dp-h891dp-xhdpi")
class WidgetGallery {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val out = File("build/screenshots")

    @Before
    fun requested() {
        assumeTrue("Run with -PwidgetGallery", System.getProperty("saldo.widgetGallery") != null)
    }

    /** One situation at every size, on a board of its own. */
    private fun sizes(name: String, kind: SaldoWidgetKind, case: WidgetRendering.Case) {
        val board = WidgetRendering.Board(context, widthDp = 920)
        WidgetRendering.Heights.take(3).forEach { height ->
            val cards = WidgetRendering.Widths.map { width ->
                "${width.toInt()}x${height.toInt()}" to WidgetRendering.draw(
                    WidgetRendering.inflate(context, kind, width, height, case.data, case.config, glass),
                )
            }
            board.row(*cards.toTypedArray())
        }
        board.draw().saveTo(out, name)
    }

    /** Every situation at the two-by-two, the four-by-one and the four-by-two. */
    private fun cases(kind: SaldoWidgetKind) {
        val board = WidgetRendering.Board(context, widthDp = 920)
        WidgetRendering.cases(kind).forEach { case ->
            val cards = listOf(159f to 189f, 340f to 85f, 340f to 189f).map { (width, height) ->
                case.name to WidgetRendering.draw(
                    WidgetRendering.inflate(context, kind, width, height, case.data, case.config, glass),
                )
            }
            board.row(*cards.toTypedArray())
        }
        board.draw().saveTo(out, "widget-${kind.name.lowercase()}-cases")
    }

    private val glass get() = WidgetRendering.palette(finish = WidgetFinish.GLASS)

    @Test
    fun glance() {
        sizes("widget-glance", SaldoWidgetKind.GLANCE, WidgetRendering.cases(SaldoWidgetKind.GLANCE).first())
        val firstMonth = WidgetRendering.cases(SaldoWidgetKind.GLANCE).first { it.name == "first month" }
        sizes("widget-glance-first-month", SaldoWidgetKind.GLANCE, firstMonth)
        cases(SaldoWidgetKind.GLANCE)
    }

    @Test
    fun budget() {
        sizes("widget-budget", SaldoWidgetKind.BUDGET, WidgetRendering.cases(SaldoWidgetKind.BUDGET).first())
        cases(SaldoWidgetKind.BUDGET)
    }

    @Test
    fun words() {
        sizes("widget-words", SaldoWidgetKind.WORDS, WidgetRendering.cases(SaldoWidgetKind.WORDS).first())
        cases(SaldoWidgetKind.WORDS)
    }

    @Test
    @Config(qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
    fun english() {
        SaldoWidgetKind.entries.forEach { kind ->
            sizes("widget-${kind.name.lowercase()}-en", kind, WidgetRendering.cases(kind).first())
        }
    }

    /** Every finish (ADR 58), on a colour, on the light card and on the dark one. */
    @Test
    fun finishes() {
        val board = WidgetRendering.Board(context, widthDp = 920)
        WidgetFinish.entries.forEach { finish ->
            val cards = listOf(
                "$finish, turquoise" to WidgetRendering.palette(WidgetCardColor.TEAL, finish),
                "$finish, clay" to WidgetRendering.palette(WidgetCardColor.CLAY, finish),
                "$finish, light" to WidgetRendering.palette(finish = finish, background = WidgetBackground.LIGHT),
                "$finish, dark" to WidgetRendering.palette(finish = finish, background = WidgetBackground.DARK),
            )
            val kinds = listOf(SaldoWidgetKind.WORDS, SaldoWidgetKind.GLANCE, SaldoWidgetKind.BUDGET, SaldoWidgetKind.BUDGET)
            board.row(
                *cards.zip(kinds) { (name, palette), kind ->
                    name to WidgetRendering.draw(WidgetRendering.inflate(context, kind, 188f, 218f, palette = palette))
                }.toTypedArray(),
            )
        }
        board.draw().saveTo(out, "widget-finishes")
    }
}
