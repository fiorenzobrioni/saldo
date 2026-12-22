package com.callbackdev.saldo.feature.widget

import android.app.Application
import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Nothing a card prints is cut, in any situation it can be in, at any reference grant, in English
 * and Italian, at three text sizes, with every line drawn 5% wider than measured ([STRETCH]): what a
 * launcher on another face may do. `RingFitTest` and `WordsFitTest` pin the arithmetic; this draws
 * the real `RemoteViews` in the system face and looks.
 *
 * A name the reader typed (a category, a recurring rule) may end in an ellipsis; any other text
 * must be whole.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class)
class WidgetFitTest(private val kind: SaldoWidgetKind, private val locale: String, private val scale: Float) {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `nothing is cut`() {
        RuntimeEnvironment.setQualifiers("$locale-w411dp-h891dp-xhdpi")
        RuntimeEnvironment.setFontScale(scale)
        val found = WidgetRendering.cases(kind).flatMap { case ->
            WidgetRendering.Grants.flatMap { (width, height) ->
                val view = WidgetRendering.inflate(context, kind, width, height, case.data, case.config, stretch = STRETCH)
                WidgetRendering.cuts(view) { text -> isUserName(text, case.data) }
                    .map { "${case.name} ${width.toInt()}x${height.toInt()}: $it" }
            }
        }
        assertTrue(found.joinToString("\n"), found.isEmpty())
    }

    /** The words the reader typed: a category's name, a recurring rule's, or a line that carries one. */
    private fun isUserName(text: TextView, data: WidgetData): Boolean {
        if (text.id != View.NO_ID && context.resources.getResourceEntryName(text.id) in UserNames) return true
        return data.budgets.mapNotNull { it.name }.any { it in text.text }
    }

    companion object {
        private const val STRETCH = 1.05f
        private val UserNames = setOf("widget_slot_label", "widget_charge_name", "widget_words_fact")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1} at {2}")
        fun parameters(): List<Array<Any>> = SaldoWidgetKind.entries.flatMap { kind ->
            listOf("en-rGB", "it-rIT").flatMap { locale ->
                listOf(1f, 1.15f, 1.3f).map { scale -> arrayOf(kind, locale, scale) }
            }
        }
    }
}
