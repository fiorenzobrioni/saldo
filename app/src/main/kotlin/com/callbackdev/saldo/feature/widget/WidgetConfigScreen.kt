package com.callbackdev.saldo.feature.widget

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.component.SaldoTopAppBar
import com.callbackdev.saldo.core.designsystem.theme.saldoSurfaces

/**
 * A widget's settings (ADR 61), one screen for the three cards in the family's order: the card at
 * the sizes it can be given, what it is about, what it is painted on, what it carries, what
 * touching it does, what it keeps to itself. Every choice is saved as it is made; "Done" only
 * closes the door.
 *
 * The preview is the real card over the real figures, so with the app lock on it shows no amount
 * either: this screen is reached from the home screen, outside the lock, and must not print what
 * the card itself would not.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetConfigScreen(
    state: WidgetConfigUiState,
    kind: SaldoWidgetKind,
    theme: WidgetTheme,
    placed: DpSize?,
    onChange: (WidgetConfig.() -> WidgetConfig) -> Unit,
    onOpacityDrag: (Int) -> Unit,
    onOpacityDone: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.saldoSurfaces.canvas,
        topBar = { SaldoTopAppBar(title = { Text(stringResource(R.string.widget_config_title)) }) },
    ) { padding ->
        // Until the stored configuration is read, nothing: a screen of defaults
        // about to change would show the reader choices in the wrong place.
        if (state.isLoading) return@Scaffold
        val config = state.config
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = PageMaxWidth)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
            ) {
                state.data?.let { data ->
                    WidgetPreviewSection(
                        kind = kind,
                        placed = placed,
                        note = { size -> formNote(kind, size, config, data) },
                        render = { context, size ->
                            // Coarser than on the home screen: it is painted again at every step of a slider.
                            CardRenderer.render(
                                context, kind, data, config, theme.palette, size, GroundBudget(PreviewGroundBytes),
                            )
                        },
                    )
                }

                if (kind == SaldoWidgetKind.BUDGET) {
                    ConfigHeader(stringResource(R.string.widget_config_which_budget))
                    BudgetChoices(state.data?.budgets.orEmpty(), config.budget) { choice ->
                        onChange { copy(budget = choice) }
                    }
                }

                ConfigHeader(stringResource(R.string.widget_config_background))
                ConfigGroup {
                    BackgroundChoices(config.background, config.cardColor, theme.dress) { background, color ->
                        onChange { copy(background = background, cardColor = color) }
                    }
                    ConfigDivider()
                    OpacityRow(config.opacityPct, onOpacityDrag, onOpacityDone)
                }

                ConfigHeader(stringResource(R.string.widget_config_finish))
                ConfigGroup {
                    FinishChoices(config.finish, config.background, config.cardColor, theme.dress) { finish ->
                        onChange { copy(finish = finish) }
                    }
                }

                ConfigHeader(stringResource(R.string.widget_config_content))
                ConfigGroup { ContentSwitches(kind, config, onChange) }

                ConfigHeader(stringResource(R.string.widget_config_tap))
                TapChoices(kind, config.tap) { tap -> onChange { copy(tap = tap) } }

                ConfigHeader(stringResource(R.string.widget_config_privacy))
                ConfigGroup {
                    ConfigSwitchRow(
                        label = stringResource(R.string.widget_config_hide_amounts),
                        note = stringResource(R.string.widget_config_hide_amounts_note),
                        checked = config.hideAmounts,
                        onToggle = { hide -> onChange { copy(hideAmounts = hide) } },
                    )
                }

                ConfigResetButton(onReset)
                ConfigDoneButton(onDone)
            }
        }
    }
}

/** Which budget the card is about: the overall one, the closest to its limit, or one category's. */
@Composable
private fun BudgetChoices(budgets: List<CardBudget>, selected: BudgetChoice, onPick: (BudgetChoice) -> Unit) {
    if (budgets.isEmpty()) {
        ConfigNote(stringResource(R.string.widget_config_no_budgets))
        return
    }
    ConfigGroup {
        Column(Modifier.selectableGroup()) {
            @Composable
            fun choice(label: String, choice: BudgetChoice, note: String? = null) =
                ConfigChoiceRow(label = label, note = note, selected = selected == choice, onPick = { onPick(choice) })
            choice(
                stringResource(R.string.widget_budget_overall),
                BudgetChoice.Overall,
                stringResource(R.string.widget_config_budget_overall_note).takeIf { budgets.none { it.isOverall } },
            )
            val categories = budgets.filterNot { it.isOverall }
            if (categories.isNotEmpty()) {
                choice(stringResource(R.string.widget_config_budget_closest), BudgetChoice.Closest)
            }
            categories.forEach { choice(it.name.orEmpty(), BudgetChoice.Of(it.id)) }
        }
    }
}

/** What the card carries: only the switches that mean something on this kind. */
@Composable
private fun ContentSwitches(
    kind: SaldoWidgetKind,
    config: WidgetConfig,
    onChange: (WidgetConfig.() -> WidgetConfig) -> Unit,
) {
    @Composable
    fun switch(@StringRes label: Int, @StringRes note: Int, on: Boolean, set: WidgetConfig.(Boolean) -> WidgetConfig) =
        ConfigSwitchRow(stringResource(label), stringResource(note), on) { value -> onChange { set(value) } }

    val sentence = when (kind) {
        SaldoWidgetKind.GLANCE -> R.string.widget_config_sentence_glance
        SaldoWidgetKind.BUDGET -> R.string.widget_config_sentence_budget
        SaldoWidgetKind.WORDS -> R.string.widget_config_sentence_words
    }
    switch(R.string.widget_config_sentence, sentence, config.showSentence) { copy(showSentence = it) }
    ConfigDivider()
    when (kind) {
        SaldoWidgetKind.GLANCE -> {
            switch(R.string.widget_config_balance, R.string.widget_config_balance_note, config.showBalance) {
                copy(showBalance = it)
            }
            ConfigDivider()
            switch(R.string.widget_config_days, R.string.widget_config_days_note, config.showDays) {
                copy(showDays = it)
            }
        }

        SaldoWidgetKind.BUDGET ->
            switch(R.string.widget_config_others, R.string.widget_config_others_note, config.showOthers) {
                copy(showOthers = it)
            }

        SaldoWidgetKind.WORDS ->
            switch(R.string.widget_config_charges, R.string.widget_config_charges_note, config.showCharges) {
                copy(showCharges = it)
            }
    }
}

@Composable
private fun TapChoices(kind: SaldoWidgetKind, selected: WidgetTap, onPick: (WidgetTap) -> Unit) {
    val budget = kind == SaldoWidgetKind.BUDGET
    val open = if (budget) R.string.widget_config_tap_budget_open else R.string.widget_config_tap_open
    ConfigGroup {
        Column(Modifier.selectableGroup()) {
            ConfigChoiceRow(
                label = stringResource(open),
                selected = selected == WidgetTap.OPEN_APP,
                onPick = { onPick(WidgetTap.OPEN_APP) },
            )
            ConfigChoiceRow(
                label = stringResource(R.string.widget_config_tap_expense),
                note = stringResource(R.string.widget_config_tap_budget_note).takeIf { budget },
                selected = selected == WidgetTap.ADD_EXPENSE,
                onPick = { onPick(WidgetTap.ADD_EXPENSE) },
            )
        }
    }
}

/** The widest the page's column grows on an open foldable or a phone on its side. */
private val PageMaxWidth = 640.dp

/** What the preview's ground may weigh: about a third of the card's pixels on each side. */
private const val PreviewGroundBytes = 384 * 1024
