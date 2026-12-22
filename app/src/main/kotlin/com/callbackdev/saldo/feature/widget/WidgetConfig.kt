package com.callbackdev.saldo.feature.widget

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish

/**
 * The settings of one placed widget (ADR 61). One record for the three kinds: a card's look is the
 * same question on each, and a switch that means nothing on a kind is neither shown nor read there.
 *
 * Every field has a working default: the card is right the moment it is placed, and its settings
 * screen is an option rather than a toll gate.
 */
data class WidgetConfig(
    /** The default: a solid card in the app's own colour (ADR 52, ADR 60). */
    val background: WidgetBackground = WidgetBackground.COLOR,
    /** Kept while another background is picked, so coming back finds it. */
    val cardColor: WidgetCardColor = WidgetCardColor.TEAL,
    /** How solid the card is, 0 to 100 in steps of 5; the ink never thins. */
    val opacityPct: Int = FullOpacity,
    /** The light over the card's ground (ADR 58): flat by default. */
    val finish: WidgetFinish = WidgetFinish.FLAT,
    /** The sentence under the figure. */
    val showSentence: Boolean = true,
    /** «At a glance»: the total balance as the last fact. */
    val showBalance: Boolean = true,
    /** «At a glance»: the month day by day, on a card with the room. */
    val showDays: Boolean = true,
    /** «Budget»: which one the card is about. */
    val budget: BudgetChoice = BudgetChoice.Overall,
    /** «Budget»: the others in a row at the foot, on a card with the room. */
    val showOthers: Boolean = true,
    /** «In words»: the recurring charges ahead. */
    val showCharges: Boolean = true,
    /**
     * The reader's own switch. The app lock hides the amounts whatever it says (ADR 54): it can
     * only ever hide more, never show what the PIN guards.
     */
    val hideAmounts: Boolean = false,
    val tap: WidgetTap = WidgetTap.OPEN_APP,
) {
    companion object {
        /** A widget nobody configured: a budget is the one place where a touch is most often a spend. */
        fun defaultFor(kind: SaldoWidgetKind): WidgetConfig = WidgetConfig(
            tap = if (kind == SaldoWidgetKind.BUDGET) WidgetTap.ADD_EXPENSE else WidgetTap.OPEN_APP,
        )
    }
}

/** What touching the card does. */
enum class WidgetTap { OPEN_APP, ADD_EXPENSE }

/** Which budget a «Budget» card shows. */
sealed interface BudgetChoice {
    /** The overall one; where there is none, the category budget closest to its limit. */
    data object Overall : BudgetChoice

    /** Whichever category budget is closest to its limit, or the first one over it. */
    data object Closest : BudgetChoice

    /** One category's, by its budget's id. */
    data class Of(val budgetId: Long) : BudgetChoice
}

/** A solid card: below [InkTrustFloorPct] the ink has to ask the wallpaper. */
const val FullOpacity: Int = 100

/** The opacity slider's step (ADR 52). */
const val OpacityStep: Int = 5

/** How a widget's settings are spelled in the shared store, every key carrying the widget's id. */
internal object WidgetPrefs {

    private fun background(id: Int) = stringPreferencesKey("card_background_$id")
    private fun cardColor(id: Int) = stringPreferencesKey("card_color_$id")
    private fun opacity(id: Int) = intPreferencesKey("card_opacity_$id")
    private fun finish(id: Int) = stringPreferencesKey("card_finish_$id")
    private fun showSentence(id: Int) = booleanPreferencesKey("card_sentence_$id")
    private fun showBalance(id: Int) = booleanPreferencesKey("card_balance_$id")
    private fun showDays(id: Int) = booleanPreferencesKey("card_days_$id")
    private fun budget(id: Int) = stringPreferencesKey("card_budget_$id")
    private fun showOthers(id: Int) = booleanPreferencesKey("card_others_$id")
    private fun showCharges(id: Int) = booleanPreferencesKey("card_charges_$id")
    private fun hideAmounts(id: Int) = booleanPreferencesKey("card_hide_amounts_$id")
    private fun tap(id: Int) = stringPreferencesKey("card_tap_$id")

    private fun keys(id: Int): List<Preferences.Key<*>> = listOf(
        background(id), cardColor(id), opacity(id), finish(id), showSentence(id), showBalance(id), showDays(id),
        budget(id), showOthers(id), showCharges(id), hideAmounts(id), tap(id),
    )

    fun read(preferences: Preferences, id: Int, kind: SaldoWidgetKind): WidgetConfig {
        val default = WidgetConfig.defaultFor(kind)
        return WidgetConfig(
            background = preferences.enum(background(id), default.background),
            cardColor = preferences.enum(cardColor(id), default.cardColor),
            opacityPct = (preferences[opacity(id)] ?: default.opacityPct).coerceIn(0, FullOpacity),
            finish = preferences.enum(finish(id), default.finish),
            showSentence = preferences[showSentence(id)] ?: default.showSentence,
            showBalance = preferences[showBalance(id)] ?: default.showBalance,
            showDays = preferences[showDays(id)] ?: default.showDays,
            budget = decodeBudget(preferences[budget(id)]),
            showOthers = preferences[showOthers(id)] ?: default.showOthers,
            showCharges = preferences[showCharges(id)] ?: default.showCharges,
            hideAmounts = preferences[hideAmounts(id)] ?: default.hideAmounts,
            tap = preferences.enum(tap(id), default.tap),
        )
    }

    fun write(preferences: MutablePreferences, id: Int, config: WidgetConfig) {
        preferences[background(id)] = config.background.name
        preferences[cardColor(id)] = config.cardColor.name
        preferences[opacity(id)] = config.opacityPct.coerceIn(0, FullOpacity)
        preferences[finish(id)] = config.finish.name
        preferences[showSentence(id)] = config.showSentence
        preferences[showBalance(id)] = config.showBalance
        preferences[showDays(id)] = config.showDays
        preferences[budget(id)] = encodeBudget(config.budget)
        preferences[showOthers(id)] = config.showOthers
        preferences[showCharges(id)] = config.showCharges
        preferences[hideAmounts(id)] = config.hideAmounts
        preferences[tap(id)] = config.tap.name
    }

    fun clear(preferences: MutablePreferences, id: Int) = keys(id).forEach { preferences.remove(it) }

    /**
     * Every record of [oldIds] under the ids a restore gave the same widgets. All are lifted out
     * before any is set down: an old id may be another widget's new one.
     */
    fun move(preferences: MutablePreferences, oldIds: IntArray, newIds: IntArray) {
        val lifted = oldIds.map { id -> keys(id).map { preferences[it] } }
        oldIds.forEach { clear(preferences, it) }
        newIds.forEachIndexed { index, id ->
            clear(preferences, id)
            keys(id).zip(lifted[index]).forEach { (key, value) ->
                @Suppress("UNCHECKED_CAST") // The value was read under the same key's own type.
                if (value != null) preferences[key as Preferences.Key<Any>] = value
            }
        }
    }

    private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>, default: T): T =
        this[key]?.let { stored -> enumValues<T>().firstOrNull { it.name == stored } } ?: default

    private fun encodeBudget(choice: BudgetChoice): String = when (choice) {
        BudgetChoice.Overall -> OVERALL
        BudgetChoice.Closest -> CLOSEST
        is BudgetChoice.Of -> choice.budgetId.toString()
    }

    private fun decodeBudget(stored: String?): BudgetChoice = when (stored) {
        null, OVERALL -> BudgetChoice.Overall
        CLOSEST -> BudgetChoice.Closest
        else -> stored.toLongOrNull()?.let(BudgetChoice::Of) ?: BudgetChoice.Overall
    }

    private const val OVERALL = "OVERALL"
    private const val CLOSEST = "CLOSEST"
}
