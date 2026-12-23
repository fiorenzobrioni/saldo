package com.callbackdev.saldo.feature.widget

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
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
