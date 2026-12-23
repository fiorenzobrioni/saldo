package com.callbackdev.saldo.feature.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Redraws placed widgets from persisted state: each one's settings, what it draws, the resolved
 * palette, the sizes the launcher shows it at.
 *
 * Called from the provider (placement, a resize, a restore, a new day), from
 * [WidgetRefreshWatcher] when something a card draws changes, and after the daily worker. No-op
 * with nothing placed, which is the whole of ADR 37's "costs nothing to whoever does not use it".
 */
@Singleton
class WidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configStore: WidgetConfigStore,
    private val loader: WidgetDataLoader,
    private val userPreferences: UserPreferencesRepository,
) {

    /**
     * Every placed card of [kinds], from one data pass. Arms the midnight redraw while any card is
     * placed, and only then.
     */
    suspend fun updateAll(kinds: Set<SaldoWidgetKind> = SaldoWidgetKind.entries.toSet()) {
        val placed = kinds.associateWith { SaldoWidgetProvider.placed(context, it) }.filterValues { it.isNotEmpty() }
        if (placed.isEmpty()) {
            if (!SaldoWidgetProvider.hasWidgets(context)) WidgetDayAlarm.cancel(context)
            return
        }
        val data = loader.load()
        placed.forEach { (kind, ids) -> draw(ids, kind, data) }
        WidgetDayAlarm.schedule(context, data.today)
    }

    /** The given instances, all of [kind]. */
    internal suspend fun update(appWidgetIds: IntArray, kind: SaldoWidgetKind) {
        if (appWidgetIds.isEmpty()) return
        val data = loader.load()
        draw(appWidgetIds, kind, data)
        WidgetDayAlarm.schedule(context, data.today)
    }

    private suspend fun draw(appWidgetIds: IntArray, kind: SaldoWidgetKind, data: WidgetData) {
        val manager = AppWidgetManager.getInstance(context)
        val preferences = userPreferences.themePreferences.first()
        configStore.readAll(appWidgetIds, kind).forEach { (id, config) ->
            // Each card on its own: one that cannot be drawn keeps what it had, and neither the
            // other cards nor the midnight alarm armed after them pay for it.
            runCatching {
                val palette = resolveWidgetTheme(context, preferences, config).palette
                manager.updateAppWidget(
                    id,
                    CardRenderer.sizeMap(context, kind, data, config, palette, cardSizes(context, id, kind), id),
                )
            }
        }
    }
}
