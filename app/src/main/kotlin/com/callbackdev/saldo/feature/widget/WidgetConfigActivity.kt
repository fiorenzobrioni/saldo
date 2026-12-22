package com.callbackdev.saldo.feature.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.callbackdev.saldo.core.common.applock.AppLockRepository
import com.callbackdev.saldo.core.common.applock.bindSecureScreen
import com.callbackdev.saldo.core.common.prefs.ThemeMode
import com.callbackdev.saldo.core.common.prefs.ThemePreferences
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.designsystem.theme.SaldoTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The settings screen of every placed widget, reached from the launcher's reconfigure flow (the
 * providers are declared `reconfigurable|configuration_optional`, so placement never opens it).
 *
 * Every choice is saved as it is made and repaints this one widget; "Done" and the back gesture
 * only close the door.
 */
@AndroidEntryPoint
class WidgetConfigActivity : ComponentActivity() {

    @Inject
    lateinit var userPreferences: UserPreferencesRepository

    @Inject
    lateinit var appLockRepository: AppLockRepository

    @Inject
    lateinit var configStore: WidgetConfigStore

    @Inject
    lateinit var widgetSettings: WidgetSettingsWork

    /** Whether this visit changed the widget: one that changed nothing has nothing to settle. */
    private var changed = false

    private val viewModel: WidgetConfigViewModel by viewModels()

    private val appWidgetId: Int
        get() = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

    /**
     * Which card this is, from its provider. Lazy because it is a binder call: resolved once per
     * activity, never per frame.
     */
    private val kind: SaldoWidgetKind by lazy {
        SaldoWidgetProvider.kindOf(this, appWidgetId) ?: SaldoWidgetKind.GLANCE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        changed = savedInstanceState?.getBoolean(STATE_CHANGED) ?: false
        // Screen privacy applies here too (a month's figures); the lock gate deliberately does not:
        // this is a system flow, and with the lock on the preview shows no amount (ADR 54).
        bindSecureScreen(appLockRepository)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // The host expects this result whether or not anything changes, and
        // there is nothing to cancel: what was chosen is already saved.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        loadStoredConfig()
        saveAsChosen()
        setContent {
            val themePreferences by userPreferences.themePreferences
                .collectAsStateWithLifecycle(initialValue = ThemePreferences())
            val darkTheme = when (themePreferences.mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SaldoTheme(
                darkTheme = darkTheme,
                dynamicColor = themePreferences.useDynamicColor,
                font = themePreferences.font,
            ) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val config = state.config
                // Resolved by the same function the widget uses, so the preview cannot drift from
                // what gets drawn, and remembered on its real inputs: a switch does not repaint it.
                val theme = remember(
                    themePreferences,
                    config.background,
                    config.cardColor,
                    config.opacityPct,
                    config.finish,
                ) {
                    resolveWidgetTheme(this@WidgetConfigActivity, themePreferences, config)
                }
                WidgetConfigScreen(
                    state = state,
                    kind = kind,
                    theme = theme,
                    placed = remember { placedWidgetSize(this@WidgetConfigActivity, appWidgetId) },
                    onChange = viewModel::onChanged,
                    onOpacityDrag = viewModel::onOpacityDragged,
                    onOpacityDone = viewModel::onOpacityDone,
                    onReset = { viewModel.onReset(kind) },
                    onDone = ::finish,
                )
            }
        }
    }

    private fun loadStoredConfig() {
        lifecycleScope.launch {
            // Always seeds, defaults included: the screen gates its content on this, and a read
            // that failed must degrade to an editable form rather than to a blank page.
            viewModel.initialize(
                runCatching { configStore.read(appWidgetId, kind) }.getOrDefault(WidgetConfig.defaultFor(kind)),
            )
        }
    }

    /**
     * Hands every choice after the stored seed to the process, which writes it and repaints the
     * widget ([WidgetSettingsWork]). The reader saw the choice land on the preview, and the widget
     * must not quietly keep the old one: nothing waits in this screen's scope, which ends with it.
     */
    private fun saveAsChosen() {
        val id = appWidgetId
        val store = configStore
        lifecycleScope.launch {
            viewModel.savedConfig.drop(1).collect { config ->
                changed = true
                widgetSettings.apply(id, kind) { store.write(id, config) }
            }
        }
    }

    /**
     * The reader is leaving, by "Done", back or the home gesture: the widget is repainted once
     * more, after every choice still on its way, so the home screen shows what this screen showed
     * last. Here and not at `onStop`, which comes after the home screen is already drawn. Not for a
     * rotation, which leaves nothing.
     */
    override fun onPause() {
        super.onPause()
        if (changed && !isChangingConfigurations) {
            changed = false
            widgetSettings.settle(appWidgetId, kind)
        }
    }

    /** A rotation builds the screen again: what it changed before is still to settle. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_CHANGED, changed)
    }

    private companion object {
        const val STATE_CHANGED = "changed"
    }
}
