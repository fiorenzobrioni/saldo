package com.callbackdev.saldo.feature.budgets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.component.SaldoExposedDropdownMenu
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle

/**
 * When a budget starts again: week, month or year, then the point it starts
 * from. The days of the period in progress are spelled out under the choice,
 * because "the 31st" says little about February.
 */
@Composable
internal fun BudgetPeriodFields(
    rule: BudgetPeriodRule,
    period: BudgetPeriod,
    today: LocalDate,
    onTypeSelected: (BudgetPeriodType) -> Unit,
    onAnchorSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        PeriodTypeSelector(selected = rule.type, onSelected = onTypeSelected)
        Spacer(Modifier.height(16.dp))
        PeriodStartField(rule = rule, period = period, today = today, onSelected = onAnchorSelected)
    }
}

@Composable
private fun PeriodTypeSelector(
    selected: BudgetPeriodType,
    onSelected: (BudgetPeriodType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        BudgetPeriodType.WEEK to R.string.budgets_editor_period_week,
        BudgetPeriodType.MONTH to R.string.budgets_editor_period_month,
        BudgetPeriodType.YEAR to R.string.budgets_editor_period_year,
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (type, labelRes) ->
            SegmentedButton(
                selected = selected == type,
                onClick = { onSelected(type) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) {
                Text(stringResource(labelRes))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodStartField(
    rule: BudgetPeriodRule,
    period: BudgetPeriod,
    today: LocalDate,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = startLabel(rule),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.budgets_editor_period_start)) },
            supportingText = {
                val current = stringResource(
                    R.string.budgets_editor_period_current,
                    budgetPeriodLabel(period, today),
                )
                // Only the days some months do not have need the note.
                val clamps = rule.type == BudgetPeriodType.MONTH && rule.anchor > SHORTEST_MONTH
                Text(
                    if (clamps) {
                        "$current ${stringResource(R.string.budgets_editor_period_short_months)}"
                    } else {
                        current
                    },
                )
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        SaldoExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            rule.type.anchors.forEach { anchor ->
                DropdownMenuItem(
                    text = { Text(startLabel(rule.copy(anchor = anchor))) },
                    onClick = {
                        onSelected(anchor)
                        expanded = false
                    },
                )
            }
        }
    }
}

/** "Monday", "The 27th of the month", "January": the start of a period, as a choice. */
@Composable
private fun startLabel(rule: BudgetPeriodRule): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (rule.type) {
        BudgetPeriodType.WEEK ->
            DayOfWeek.of(rule.anchor).getDisplayName(TextStyle.FULL_STANDALONE, locale)
                .replaceFirstChar { it.titlecase(locale) }

        BudgetPeriodType.MONTH -> stringResource(R.string.budgets_editor_period_day, rule.anchor)

        BudgetPeriodType.YEAR ->
            Month.of(rule.anchor).getDisplayName(TextStyle.FULL_STANDALONE, locale)
                .replaceFirstChar { it.titlecase(locale) }
    }
}

/** Every month has a 28th: past it, the start falls back to the last day of the shorter ones. */
private const val SHORTEST_MONTH = 28
