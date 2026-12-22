package com.callbackdev.saldo.feature.widget

import android.content.Context
import com.callbackdev.saldo.core.common.applock.AppLockRepository
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.database.SaldoDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The tables the cards read, as one signal: a write to any of them is a change a card may have to
 * show. Room's own invalidation tracker, so the signal costs no query at all: the data pass runs
 * only once the debounce has let a burst of writes settle.
 *
 * Open, and apart from the watcher, so a test can hand the watcher a signal of its own instead of
 * a database.
 */
@Singleton
open class LedgerChanges @Inject constructor(private val database: SaldoDatabase) {
    open fun observe(): Flow<Unit> = database.invalidationTracker
        .createFlow("transactions", "budgets", "categories", "recurring_rules", "accounts", "exchange_rates")
        .map { }
}

/**
 * Keeps placed widgets in step with the data. A widget draws a snapshot (see
 * [SaldoWidgetProvider]), so something has to ask for the redraw: this watches what the cards show
 * and redraws them on change, debounced so a restore or a bulk edit costs one redraw instead of
 * hundreds.
 *
 * Only while a card is placed (ADR 37, ADR 54). A user who never adds a widget pays nothing for the
 * feature: the receiver reports placement changes through [onWidgetsChanged], and with nothing
 * placed the watch is an empty flow and the midnight alarm is cancelled.
 */
@Singleton
class WidgetRefreshWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferences: UserPreferencesRepository,
    private val updater: WidgetUpdater,
    private val ledgerChanges: LedgerChanges,
    private val appLockRepository: AppLockRepository,
) {

    private val placed = MutableStateFlow(false)
    private var scope: CoroutineScope? = null

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    fun start(scope: CoroutineScope) {
        if (this.scope != null) return
        this.scope = scope
        scope.launch {
            placed
                .flatMapLatest { any ->
                    if (!any) WidgetDayAlarm.cancel(context)
                    if (any) refreshSignals() else emptyFlow()
                }
                .debounce(DEBOUNCE_MILLIS)
                // A failed redraw must not kill the watch: the next change picks it up.
                .collect { runCatching { updater.updateAll() } }
        }
        // Off the main thread: this is a binder call, and it runs during
        // Application.onCreate on every cold start.
        scope.launch { readPlacement() }
    }

    /**
     * Everything whose change makes a placed card wrong. Named and internal so the set can be
     * asserted: an omission here is invisible in a build and shows up only as a widget that quietly
     * stops keeping up. The ledger signal emits once on subscription, on purpose: the cards are
     * drawn afresh whenever the watch starts with one placed, because the day may have turned or a
     * figure moved while the process was gone.
     */
    internal fun refreshSignals(): Flow<Unit> = merge(
        ledgerChanges.observe(),
        // Distinct because the DataStore emits on every write of any preference, not just these.
        userPreferences.themePreferences.distinctUntilChanged().drop(1).map { },
        userPreferences.primaryCurrencyOverride.distinctUntilChanged().drop(1).map { },
        userPreferences.currencyConversionEnabled.distinctUntilChanged().drop(1).map { },
        // The PIN hides the amounts on the home screen: turning it on must take them off the cards
        // at once, not at the next movement.
        appLockRepository.lockEnabled.distinctUntilChanged().drop(1).map { },
    )

    /** Called when a widget is added or removed, and on every framework update broadcast. */
    fun onWidgetsChanged() {
        scope?.launch { readPlacement() } ?: readPlacement()
    }

    private fun readPlacement() {
        placed.value = SaldoWidgetProvider.hasWidgets(context)
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 500L
    }
}
