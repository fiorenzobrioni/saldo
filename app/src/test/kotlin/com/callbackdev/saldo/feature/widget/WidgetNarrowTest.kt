package com.callbackdev.saldo.feature.widget

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.prefs.ThemePreferences
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The one-cell cards of a dense grid or a large display size, down to the 40 dp the providers allow:
 * they are drawn, and a card that cannot be does not stop the others.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class WidgetNarrowTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `every card is drawn at every width a launcher may grant`() {
        val sizes = listOf(40f, 57f, 65f, 71f).flatMap { width -> listOf(40f, 85f, 189f, 293f).map { width to it } }
        val cards = SaldoWidgetKind.entries.flatMap { kind -> WidgetRendering.cases(kind).map { kind to it } }
        for ((kind, case) in cards) {
            for ((width, height) in sizes) {
                WidgetRendering.inflate(context, kind, width, height, case.data, case.config)
            }
        }
    }

    /** Charges switched off are not charges that do not exist. */
    @Test
    fun `with the amounts hidden and the charges off the words do not deny them`() {
        val case = WidgetRendering.cases(SaldoWidgetKind.WORDS).first { it.name == "charges off locked" }
        val view = WidgetRendering.inflate(context, SaldoWidgetKind.WORDS, 340f, 189f, case.data, case.config)
        val words = WidgetRendering.texts(view).map { it.text.toString() }
        val none = context.getString(R.string.widget_words_none)
        assertTrue(words.toString(), words.none { it.equals(none, ignoreCase = true) } && words.isNotEmpty())
    }

    /** The ring is at the end of the line: on the left, in Arabic. */
    @Test
    @Config(qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xhdpi")
    fun `beside the ring the words keep clear of its side`() {
        val beside = WidgetRendering.Grants.mapNotNull { (width, height) ->
            val view = WidgetRendering.inflate(context, SaldoWidgetKind.BUDGET, width, height)
            // A launcher's views take the phone's direction from their window; these have none.
            view.layoutDirection = View.LAYOUT_DIRECTION_RTL
            layAgain(view)
            WidgetRendering.layout(view, width, height)
            val words = view.findViewById<View>(R.id.widget_ring_words)
            words?.takeIf { it.paddingLeft + it.paddingRight > 0 }?.let { it to view.findViewById<View>(R.id.widget_ring) }
        }
        assertTrue("No size puts the words beside the ring", beside.isNotEmpty())
        beside.forEach { (words, ring) ->
            assertEquals("The ring is on the left", 0, ring.left)
            assertTrue("Padding ${words.paddingLeft} for a ring of ${ring.width}", words.paddingLeft >= ring.width)
            assertEquals(0, words.paddingRight)
        }
    }

    /** Already laid out left to right, no view under [view] would move by itself. */
    private fun layAgain(view: View) {
        view.forceLayout()
        if (view is ViewGroup) (0 until view.childCount).forEach { layAgain(view.getChildAt(it)) }
    }

    @Test
    fun `a card that cannot be drawn does not stop the others or the midnight alarm`() = runTest {
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        fun place(provider: Class<out SaldoWidgetProvider>): Int =
            manager.createWidgets(provider, R.layout.widget_message, 1).single()
        val broken = place(GlanceWidgetProvider::class.java)
        val healthy = place(BudgetWidgetProvider::class.java)
        assertEquals(1, AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, GlanceWidgetProvider::class.java)).size)
        val drawn = mutableListOf<Int>()
        mockkObject(CardRenderer)
        try {
            every { CardRenderer.sizeMap(any(), any(), any(), any(), any(), any(), any()) } answers {
                val id = lastArg<Int>()
                require(id != broken) { "cannot be drawn" }
                drawn += id
                callOriginal()
            }
            WidgetUpdater(
                context = context,
                configStore = mockk {
                    coEvery { readAll(any(), any()) } answers {
                        firstArg<IntArray>().associateWith { WidgetConfig.defaultFor(secondArg()) }
                    }
                },
                loader = mockk { coEvery { load() } returns WidgetRendering.data() },
                userPreferences = mockk<UserPreferencesRepository> {
                    every { themePreferences } returns flowOf(ThemePreferences())
                },
            ).updateAll()
        } finally {
            unmockkObject(CardRenderer)
        }
        assertEquals(listOf(healthy), drawn)
        assertEquals(1, shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }
}
