package com.callbackdev.saldo.feature.widget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WidgetConfigUiState(
    val isLoading: Boolean = true,
    val config: WidgetConfig = WidgetConfig(),
    /** What the card will draw, for the preview; null until read. */
    val data: WidgetData? = null,
)

/**
 * Backs a widget's settings (ADR 61). Every choice is kept as it is made: [savedConfig] is what the
 * activity writes and repaints, and "Done" only closes the screen.
 */
@HiltViewModel
class WidgetConfigViewModel @Inject constructor(
    private val loader: WidgetDataLoader,
) : ViewModel() {

    private val config = MutableStateFlow<WidgetConfig?>(null)
    private val opacityDrag = MutableStateFlow<Int?>(null)
    private val data = MutableStateFlow<WidgetData?>(null)

    init {
        // The preview's figures, read once: the screen is open for a few seconds and draws them as
        // they stand when it opened.
        viewModelScope.launch { data.value = runCatching { loader.load() }.getOrNull() }
    }

    val uiState: StateFlow<WidgetConfigUiState> = combine(config, opacityDrag, data) { stored, drag, read ->
        WidgetConfigUiState(
            isLoading = stored == null,
            config = (stored ?: WidgetConfig()).let { if (drag != null) it.copy(opacityPct = drag) else it },
            data = read,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = WidgetConfigUiState(),
    )

    /** What the store should hold: every choice once made, never a slider mid-drag. */
    val savedConfig: Flow<WidgetConfig> = config.filterNotNull().distinctUntilChanged()

    /** Seeds the screen with what the store holds; a screen built again by a rotation keeps its own. */
    fun initialize(stored: WidgetConfig) {
        config.update { it ?: stored }
    }

    fun onChanged(change: WidgetConfig.() -> WidgetConfig) {
        config.update { it?.change() }
    }

    fun onOpacityDragged(pct: Int) {
        opacityDrag.value = pct.coerceIn(0, FullOpacity)
    }

    fun onOpacityDone() {
        val pct = opacityDrag.value ?: return
        config.update { it?.copy(opacityPct = pct) }
        opacityDrag.value = null
    }

    /** Back to a widget nobody configured, but for the budget it is about: that is what it shows, not how. */
    fun onReset(kind: SaldoWidgetKind) {
        opacityDrag.value = null
        config.update { WidgetConfig.defaultFor(kind).copy(budget = it?.budget ?: BudgetChoice.Overall) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
