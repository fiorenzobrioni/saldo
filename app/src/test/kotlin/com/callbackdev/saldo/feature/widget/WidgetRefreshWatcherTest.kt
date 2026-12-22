package com.callbackdev.saldo.feature.widget

import android.content.Context
import app.cash.turbine.test
import com.callbackdev.saldo.core.common.applock.AppLockRepository
import com.callbackdev.saldo.core.common.prefs.ThemeMode
import com.callbackdev.saldo.core.common.prefs.ThemePreferences
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.util.Currency

/**
 * A card is redrawn on a signal, so anything missing from that signal is a widget that silently
 * stops keeping up.
 */
class WidgetRefreshWatcherTest {

    private val theme = MutableStateFlow(ThemePreferences())
    private val currencyOverride = MutableStateFlow<Currency?>(null)
    private val conversion = MutableStateFlow(true)
    private val lock = MutableStateFlow(false)
    private val ledger = MutableSharedFlow<Unit>(replay = 1).apply { tryEmit(Unit) }

    private val watcher = WidgetRefreshWatcher(
        context = mockk<Context>(relaxed = true),
        userPreferences = mockk<UserPreferencesRepository> {
            every { themePreferences } returns theme
            every { primaryCurrencyOverride } returns currencyOverride
            every { currencyConversionEnabled } returns conversion
        },
        updater = mockk<WidgetUpdater>(relaxed = true),
        ledgerChanges = mockk<LedgerChanges> { every { observe() } returns ledger },
        appLockRepository = mockk<AppLockRepository> { every { lockEnabled } returns lock },
    )

    /** One signal when the watch starts, then one for [change]. */
    private fun signals(change: suspend () -> Unit) = runTest {
        watcher.refreshSignals().test {
            // The cards are drawn afresh when the watch starts: the day may have turned.
            awaitItem()
            expectNoEvents()
            change()
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a ledger write signals a redraw`() = signals { ledger.emit(Unit) }

    @Test
    fun `a new theme signals a redraw`() = signals { theme.value = ThemePreferences(mode = ThemeMode.DARK) }

    @Test
    fun `another primary currency signals a redraw`() = signals { currencyOverride.value = Currency.getInstance("USD") }

    @Test
    fun `the conversion switch signals a redraw`() = signals { conversion.value = false }

    /** The PIN hides the amounts on the home screen: turning it on must take them off at once. */
    @Test
    fun `turning the app lock on signals a redraw`() = signals { lock.value = true }
}
