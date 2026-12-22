package com.callbackdev.saldo.feature.widget

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** The settings of every placed widget, in one file keyed by app widget id. */
@Singleton
class WidgetConfigStore @Inject constructor(
    @WidgetPreferences private val dataStore: DataStore<Preferences>,
) {

    /** One read for the whole render, however many instances it covers. */
    suspend fun readAll(appWidgetIds: IntArray, kind: SaldoWidgetKind): Map<Int, WidgetConfig> {
        val preferences = dataStore.data.first()
        return appWidgetIds.associateWith { WidgetPrefs.read(preferences, it, kind) }
    }

    suspend fun read(appWidgetId: Int, kind: SaldoWidgetKind): WidgetConfig =
        WidgetPrefs.read(dataStore.data.first(), appWidgetId, kind)

    suspend fun write(appWidgetId: Int, config: WidgetConfig) {
        dataStore.edit { WidgetPrefs.write(it, appWidgetId, config) }
    }

    /** Removed instances must not leave their settings behind for the next widget given their id. */
    suspend fun forget(appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        dataStore.edit { preferences -> appWidgetIds.forEach { WidgetPrefs.clear(preferences, it) } }
    }

    /**
     * A restore gives the same widget a new id while the records are kept under the old one, so
     * they move, or a widget would inherit whichever record happened to reuse its number.
     */
    suspend fun remap(oldIds: IntArray, newIds: IntArray) {
        if (oldIds.isEmpty() || oldIds.size != newIds.size) return
        dataStore.edit { WidgetPrefs.move(it, oldIds, newIds) }
    }
}
