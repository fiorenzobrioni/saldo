package com.callbackdev.saldo.feature.widget

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A placed widget's settings as they are kept (ADR 61). */
class WidgetConfigTest {

    private val changed = WidgetConfig(
        background = WidgetBackground.DARK,
        cardColor = WidgetCardColor.PLUM,
        opacityPct = 35,
        finish = WidgetFinish.AURORA,
        showSentence = false,
        showBalance = false,
        showDays = false,
        budget = BudgetChoice.Of(12),
        showOthers = false,
        showCharges = false,
        hideAmounts = true,
        tap = WidgetTap.ADD_EXPENSE,
    )

    @Test
    fun `every setting comes back as it was written`() {
        val store = mutablePreferencesOf()
        WidgetPrefs.write(store, 7, changed)
        SaldoWidgetKind.entries.forEach { assertEquals(changed, WidgetPrefs.read(store, 7, it)) }
        listOf(BudgetChoice.Overall, BudgetChoice.Closest).forEach { choice ->
            WidgetPrefs.write(store, 7, changed.copy(budget = choice))
            assertEquals(choice, WidgetPrefs.read(store, 7, SaldoWidgetKind.BUDGET).budget)
        }
    }

    @Test
    fun `a widget nobody configured is its kind's default, a turquoise card`() {
        val store = mutablePreferencesOf()
        SaldoWidgetKind.entries.forEach { kind ->
            val config = WidgetPrefs.read(store, 1, kind)
            assertEquals(WidgetConfig.defaultFor(kind), config)
            assertEquals(WidgetBackground.COLOR to WidgetCardColor.TEAL, config.background to config.cardColor)
        }
        assertEquals(WidgetTap.ADD_EXPENSE, WidgetPrefs.read(store, 1, SaldoWidgetKind.BUDGET).tap)
        assertEquals(WidgetTap.OPEN_APP, WidgetPrefs.read(store, 1, SaldoWidgetKind.GLANCE).tap)
    }

    @Test
    fun `two widgets keep their own, and a removed one leaves nothing`() {
        val store = mutablePreferencesOf()
        WidgetPrefs.write(store, 1, changed)
        WidgetPrefs.write(store, 2, WidgetConfig(opacityPct = 80))
        assertEquals(80, WidgetPrefs.read(store, 2, SaldoWidgetKind.WORDS).opacityPct)
        WidgetPrefs.clear(store, 1)
        WidgetPrefs.clear(store, 2)
        assertTrue(store.asMap().isEmpty())
    }

    @Test
    fun `a restore moves every record, even onto an id another one had`() {
        val store = mutablePreferencesOf()
        WidgetPrefs.write(store, 1, changed)
        WidgetPrefs.write(store, 2, WidgetConfig(opacityPct = 80))
        WidgetPrefs.move(store, intArrayOf(1, 2, 3), intArrayOf(2, 5, 1))
        assertEquals(changed, WidgetPrefs.read(store, 2, SaldoWidgetKind.WORDS))
        assertEquals(80, WidgetPrefs.read(store, 5, SaldoWidgetKind.WORDS).opacityPct)
        // The third never had one, and must not inherit the first's.
        assertEquals(WidgetConfig.defaultFor(SaldoWidgetKind.WORDS), WidgetPrefs.read(store, 1, SaldoWidgetKind.WORDS))
    }

    @Test
    fun `a value no build knows any more reads as the default`() {
        val store = mutablePreferencesOf(
            stringPreferencesKey("card_color_1") to "NEON",
            stringPreferencesKey("card_budget_1") to "whatever",
        )
        val config = WidgetPrefs.read(store, 1, SaldoWidgetKind.BUDGET)
        assertEquals(WidgetCardColor.TEAL, config.cardColor)
        assertEquals(BudgetChoice.Overall, config.budget)
    }
}
