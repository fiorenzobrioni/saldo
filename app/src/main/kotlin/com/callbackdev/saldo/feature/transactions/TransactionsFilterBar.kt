package com.callbackdev.saldo.feature.transactions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.component.SaldoCard
import com.callbackdev.saldo.core.designsystem.theme.SaldoDimens
import com.callbackdev.saldo.core.designsystem.theme.moneyColors
import com.callbackdev.saldo.core.designsystem.theme.tabularNumbers
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.feature.transactions.filter.DatePreset
import com.callbackdev.saldo.feature.transactions.filter.TransactionFilters
import com.callbackdev.saldo.feature.transactions.filter.TransactionOrigin
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * The always-visible date preset chips plus, when other filters are active, a
 * second row of dismissible chips (one per selected type/category/account/tag
 * and one for the amount range).
 */
@Composable
internal fun TransactionsFilterBar(
    filters: TransactionFilters,
    today: LocalDate,
    categories: List<Category>,
    accounts: List<Account>,
    tags: List<Tag>,
    onSetPreset: (DatePreset) -> Unit,
    onRequestCustomRange: () -> Unit,
    onFiltersChange: (TransactionFilters) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        DatePresetRow(
            filters = filters,
            today = today,
            onSetPreset = onSetPreset,
            onRequestCustomRange = onRequestCustomRange,
        )
        if (filters.hasNonDateFilters) {
            ActiveFilterRow(
                filters = filters,
                categories = categories,
                accounts = accounts,
                tags = tags,
                onFiltersChange = onFiltersChange,
            )
        }
    }
}

private val TransactionFilters.hasNonDateFilters: Boolean
    get() = types.isNotEmpty() || hasCategoryFilter || accountIds.isNotEmpty() ||
        tagIds.isNotEmpty() || amountMin != null || amountMax != null || origin != null

@Composable
private fun DatePresetRow(
    filters: TransactionFilters,
    today: LocalDate,
    onSetPreset: (DatePreset) -> Unit,
    onRequestCustomRange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    // Where the selected chip lies in the row, so the row can bring it into view: the
    // period in force must be readable without scrolling for it.
    var selectedSpan by remember { mutableStateOf<IntRange?>(null) }
    val peek = with(LocalDensity.current) { CHIP_PEEK.roundToPx() }
    LaunchedEffect(selectedSpan, scrollState.viewportSize) {
        val span = selectedSpan ?: return@LaunchedEffect
        val target = chipScrollTarget(span, scrollState.value, scrollState.viewportSize, peek)
        if (target != scrollState.value) scrollState.animateScrollTo(target)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
    ) {
        Spacer(Modifier.width(CHIP_ROW_EDGE))
        DatePreset.entries.forEach { preset ->
            val selected = filters.datePreset == preset
            FilterChip(
                modifier = if (selected) {
                    Modifier.onPlaced { coordinates ->
                        val start = coordinates.positionInParent().x.roundToInt()
                        selectedSpan = start..start + coordinates.size.width
                    }
                } else {
                    Modifier
                },
                selected = selected,
                onClick = {
                    if (preset == DatePreset.CUSTOM) {
                        onRequestCustomRange()
                    } else {
                        // Reselecting the active preset goes back to "all".
                        onSetPreset(if (selected) DatePreset.ALL else preset)
                    }
                },
                label = {
                    Text(
                        if (preset == DatePreset.CUSTOM && selected) {
                            customRangeLabel(filters, today)
                        } else {
                            stringResource(preset.labelRes)
                        },
                    )
                },
            )
        }
        Spacer(Modifier.width(CHIP_ROW_EDGE))
    }
}

/**
 * How far to scroll a row of chips so the one at [span] shows whole, with [peek] pixels of its
 * neighbours to say the row goes on. Stays at [current] when it already does.
 */
internal fun chipScrollTarget(span: IntRange, current: Int, viewport: Int, peek: Int): Int = when {
    viewport <= 0 -> current
    span.first - peek < current -> (span.first - peek).coerceAtLeast(0)
    span.last + peek > current + viewport -> span.last + peek - viewport
    else -> current
}

/** The row's side margin, less the gap the spacer adds before the first chip. */
private val CHIP_ROW_EDGE = 8.dp
private val CHIP_PEEK = 40.dp

/** Chip label of the applied custom period, open bounds included. */
@Composable
private fun customRangeLabel(filters: TransactionFilters, today: LocalDate): String =
    periodLabel(filters.customStart, filters.customEnd, today)
        ?: stringResource(DatePreset.CUSTOM.labelRes)

private val DatePreset.labelRes: Int
    get() = when (this) {
        DatePreset.ALL -> R.string.filter_date_all
        DatePreset.THIS_WEEK -> R.string.filter_date_this_week
        DatePreset.THIS_MONTH -> R.string.filter_date_this_month
        DatePreset.LAST_MONTH -> R.string.filter_date_last_month
        DatePreset.LAST_90_DAYS -> R.string.filter_date_last_90_days
        DatePreset.THIS_YEAR -> R.string.filter_date_this_year
        DatePreset.CUSTOM -> R.string.filter_date_custom
    }

@Composable
private fun ActiveFilterRow(
    filters: TransactionFilters,
    categories: List<Category>,
    accounts: List<Account>,
    tags: List<Tag>,
    onFiltersChange: (TransactionFilters) -> Unit,
    modifier: Modifier = Modifier,
) {
    val categoryById = categories.associateBy { it.id }
    val accountById = accounts.associateBy { it.id }
    val tagById = tags.associateBy { it.id }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        filters.types.forEach { type ->
            RemovableChip(
                label = stringResource(type.labelRes),
                onRemove = { onFiltersChange(filters.copy(types = filters.types - type)) },
            )
        }
        if (filters.includeUncategorized) {
            RemovableChip(
                label = stringResource(R.string.filter_category_none),
                onRemove = { onFiltersChange(filters.copy(includeUncategorized = false)) },
            )
        }
        filters.categoryIds.forEach { id ->
            RemovableChip(
                label = categoryById[id]?.name ?: return@forEach,
                onRemove = { onFiltersChange(filters.copy(categoryIds = filters.categoryIds - id)) },
            )
        }
        filters.accountIds.forEach { id ->
            RemovableChip(
                label = accountById[id]?.name ?: return@forEach,
                onRemove = { onFiltersChange(filters.copy(accountIds = filters.accountIds - id)) },
            )
        }
        filters.tagIds.forEach { id ->
            RemovableChip(
                label = tagById[id]?.name ?: return@forEach,
                onRemove = { onFiltersChange(filters.copy(tagIds = filters.tagIds - id)) },
            )
        }
        if (filters.amountMin != null || filters.amountMax != null) {
            RemovableChip(
                label = amountChipLabel(filters),
                onRemove = { onFiltersChange(filters.copy(amountMin = null, amountMax = null)) },
            )
        }
        filters.origin?.let { origin ->
            RemovableChip(
                label = stringResource(origin.labelRes),
                onRemove = { onFiltersChange(filters.copy(origin = null)) },
            )
        }
    }
}

private val TransactionOrigin.labelRes: Int
    get() = when (this) {
        TransactionOrigin.RECURRING -> R.string.filter_origin_recurring
        TransactionOrigin.MANUAL -> R.string.filter_origin_manual
    }

@Composable
private fun amountChipLabel(filters: TransactionFilters): String {
    val min = filters.amountMin
    val max = filters.amountMax
    return when {
        min != null && max != null ->
            stringResource(R.string.filter_amount_between, min.toPlainString(), max.toPlainString())
        min != null -> stringResource(R.string.filter_amount_at_least, min.toPlainString())
        else -> stringResource(R.string.filter_amount_at_most, max!!.toPlainString())
    }
}

internal val TransactionType.labelRes: Int
    get() = when (this) {
        TransactionType.EXPENSE -> R.string.transaction_type_expense
        TransactionType.INCOME -> R.string.transaction_type_income
        TransactionType.TRANSFER -> R.string.transaction_type_transfer
        TransactionType.ADJUSTMENT -> R.string.transaction_type_adjustment
    }

@Composable
private fun RemovableChip(
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.filter_remove, label),
                modifier = Modifier.size(InputChipDefaults.IconSize),
            )
        },
        modifier = modifier,
    )
}

/**
 * The always-visible summary of the filtered view: movement count, net, and
 * the expense/income split, one block per currency. The same card as the ones
 * it sits above; with a large text each figure drops under its label instead
 * of breaking inside it.
 */
@Composable
internal fun FilteredTotalsBar(
    totals: List<FilteredTotal>,
    count: Int,
    modifier: Modifier = Modifier,
) {
    SaldoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(
                horizontal = SaldoDimens.cardPadding,
                vertical = SaldoDimens.cardPaddingVertical,
            ),
        ) {
            val countLabel = pluralStringResource(R.plurals.filter_result_count, count, count)
            if (totals.isEmpty()) TotalsLabel(countLabel)
            totals.forEachIndexed { index, total ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TotalsLine {
                        TotalsLabel(if (index == 0) countLabel else total.currency.currencyCode)
                        NetText(total = total)
                    }
                    if (total.isSplit) {
                        TotalsLine {
                            SplitText(
                                label = stringResource(R.string.dashboard_stat_expenses),
                                amount = total.estimateMark + MoneyFormatter.format(total.expenses, total.currency),
                                color = MaterialTheme.moneyColors.expense,
                            )
                            SplitText(
                                label = stringResource(R.string.dashboard_stat_incomes),
                                amount = total.estimateMark +
                                    MoneyFormatter.formatSigned(total.incomes, total.currency),
                                color = if (total.incomes.signum() > 0) {
                                    MaterialTheme.moneyColors.income
                                } else {
                                    MaterialTheme.moneyColors.neutral
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Two texts at the ends of a line, or on two lines when one does not hold them. */
@Composable
private fun TotalsLine(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) { content() }
}

@Composable
private fun TotalsLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(end = 12.dp),
    )
}

/** A muted label and its amount in the ink of its kind. */
@Composable
private fun SplitText(label: String, amount: String, color: Color) {
    Text(
        text = buildAnnotatedString {
            append(label)
            append(" ")
            withStyle(SpanStyle(color = color)) { append(amount) }
        },
        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "≈" when converted foreign movements are in the figures (ADR 40). */
private val FilteredTotal.estimateMark: String get() = if (isEstimated) "≈ " else ""

@Composable
private fun NetText(total: FilteredTotal, modifier: Modifier = Modifier) {
    val net = total.net
    Text(
        text = (total.estimateMark + MoneyFormatter.formatSigned(net, total.currency)).let { amount ->
            if (total.isSplit) stringResource(R.string.filter_total_net, amount) else amount
        },
        style = MaterialTheme.typography.titleMedium.tabularNumbers(),
        color = when {
            net.signum() > 0 -> MaterialTheme.moneyColors.income
            net.signum() < 0 -> MaterialTheme.moneyColors.expense
            else -> MaterialTheme.moneyColors.neutral
        },
        maxLines = 1,
        modifier = modifier,
    )
}
