package com.callbackdev.saldo.feature.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The three cards the app places (ADR 61). */
enum class SaldoWidgetKind { GLANCE, BUDGET, WORDS }

/**
 * The manifest side of the widgets: a plain [AppWidgetProvider] driving `RemoteViews` directly.
 *
 * Deliberately passive on battery. There is no `updatePeriodMillis`, no polling and no work of its
 * own: the cards follow the ledger, the budgets, the recurring rules and the day, and
 * [WidgetRefreshWatcher] pushes a redraw when one of those moves, only while a card is placed.
 *
 * The lifecycle hooks only record what the broadcast needs; the suspend work runs once, in
 * [onReceive]. `goAsync()` is consume-once and a single broadcast can reach two hooks -
 * `ACTION_APPWIDGET_ENABLE_AND_UPDATE` fires `onEnabled` and `onUpdate` together - where a second
 * `goAsync()` would return null.
 */
abstract class SaldoWidgetProvider : AppWidgetProvider() {

    internal abstract val kind: SaldoWidgetKind

    private var render: IntArray? = null
    private var placementChanged = false
    private var deleted: IntArray? = null
    private var restored: Pair<IntArray, IntArray>? = null

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        render = appWidgetIds
        // Covers the restore path too: widgets come back after a reinstall
        // without ever going through onEnabled.
        placementChanged = true
    }

    /**
     * A card is drawn for the very sizes it is granted ([cardSizes]), so a resize draws it again.
     * Until that lands the launcher stretches the card it has, whose ground and words follow their
     * room; it used to pick among sixteen sizes drawn in advance, none of them quite its own, and
     * the circle could never be the one the card beside it had (ADR 61).
     */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        render = intArrayOf(appWidgetId)
    }

    /** First instance placed: the database observers may now be wanted. */
    override fun onEnabled(context: Context) {
        placementChanged = true
    }

    /** Last instance removed: nothing left to keep fresh, so the observers stop. */
    override fun onDisabled(context: Context) {
        placementChanged = true
    }

    /** Removed instances must not leave their settings behind in the store. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        deleted = appWidgetIds
    }

    /** A restore hands the same widget a new id, while its settings are kept under the old one. */
    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        restored = oldWidgetIds to newWidgetIds
    }

    override fun onReceive(context: Context, intent: Intent) {
        render = null
        placementChanged = false
        deleted = null
        restored = null
        super.onReceive(context, intent)
        // A card is about a day: a new one (the watcher's alarm), a clock or zone moved by hand, or
        // a new language redraw every card. Each provider gets the three broadcasts, so each speaks
        // for its own; the alarm is aimed at one, and speaks for all.
        val newDay = intent.action == ACTION_NEW_DAY
        val ownDay = intent.action in DayBroadcasts

        val ids = render
        val placement = placementChanged
        val forget = deleted
        val remap = restored
        val asked = placement || newDay || ownDay
        if (!asked && listOfNotNull(ids, forget, remap).isEmpty()) return

        // Nullable despite the platform signature: goAsync() only returns a
        // result while a real broadcast is being dispatched. The work still runs.
        val pendingResult: BroadcastReceiver.PendingResult? = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            // Wrapped whole: a throw on this path would crash the app out of a
            // broadcast, where the worst acceptable outcome is a widget that
            // keeps showing whatever it already had.
            runCatching {
                val entryPoint = context.widgetEntryPoint()
                val store = entryPoint.widgetConfigStore()
                val updater = entryPoint.widgetUpdater()
                // Before any render: RESTORED is followed by onUpdate in the
                // same broadcast, so the ids have to be re-keyed first.
                remap?.let { (old, new) -> store.remap(old, new) }
                forget?.let { store.forget(it) }
                if (placement) entryPoint.widgetRefreshWatcher().onWidgetsChanged()
                ids?.let { updater.update(it, kind) }
                if (newDay) updater.updateAll()
                if (ownDay) updater.updateAll(setOf(kind))
            }
            pendingResult?.finish()
        }
    }

    companion object {
        /** The cards' midnight alarm, see [WidgetDayAlarm]. */
        const val ACTION_NEW_DAY = "com.callbackdev.saldo.widget.NEW_DAY"

        /** What a manifest receiver still gets that changes a card's day or its words. */
        private val DayBroadcasts = setOf(
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
        )

        internal fun providerOf(kind: SaldoWidgetKind): Class<out SaldoWidgetProvider> = when (kind) {
            SaldoWidgetKind.GLANCE -> GlanceWidgetProvider::class.java
            SaldoWidgetKind.BUDGET -> BudgetWidgetProvider::class.java
            SaldoWidgetKind.WORDS -> MonthWordsWidgetProvider::class.java
        }

        internal fun placed(context: Context, kind: SaldoWidgetKind): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, providerOf(kind)))

        /** True while at least one card is placed. */
        fun hasWidgets(context: Context): Boolean = runCatching {
            SaldoWidgetKind.entries.any { placed(context, it).isNotEmpty() }
        }.getOrDefault(false)

        /** Which kind a placed widget is, from its provider; null for an id that is not ours. */
        fun kindOf(context: Context, appWidgetId: Int): SaldoWidgetKind? = runCatching {
            val provider = AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider?.className
            SaldoWidgetKind.entries.firstOrNull { providerOf(it).name == provider }
        }.getOrNull()
    }
}

/** «At a glance»: the month against the reader's usual one. */
class GlanceWidgetProvider : SaldoWidgetProvider() {
    override val kind = SaldoWidgetKind.GLANCE
}

/** «Budget»: one budget, what is left of it and until when. */
class BudgetWidgetProvider : SaldoWidgetProvider() {
    override val kind = SaldoWidgetKind.BUDGET
}

/**
 * «In words»: what can still be spent, and the charges ahead. Its class name is older than the card
 * it draws now: it is how the launcher knows the ones already placed, which keep their place.
 */
class MonthWordsWidgetProvider : SaldoWidgetProvider() {
    override val kind = SaldoWidgetKind.WORDS
}
