package com.callbackdev.saldo.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LabelOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.money.MoneyInput
import com.callbackdev.saldo.core.designsystem.component.AmountKeypadHost
import com.callbackdev.saldo.core.designsystem.component.AmountTarget
import com.callbackdev.saldo.core.designsystem.component.AmountTextField
import com.callbackdev.saldo.core.designsystem.component.SaldoBottomSheet
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.feature.transactions.filter.TransactionFilters
import com.callbackdev.saldo.feature.transactions.filter.TransactionOrigin

/**
 * Full filter editor. Edits a local copy of [filters] and commits it on
 * "Apply", so dismissing the sheet never half-applies a selection. The search
 * query and the date preset are managed outside (app bar and chip row) and
 * pass through untouched.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionFilterSheet(
    filters: TransactionFilters,
    categories: List<Category>,
    accounts: List<Account>,
    tags: List<Tag>,
    onApply: (TransactionFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(filters) }
    var minText by remember { mutableStateOf(filters.amountMin?.toPlainString().orEmpty()) }
    var maxText by remember { mutableStateOf(filters.amountMax?.toPlainString().orEmpty()) }
    var activeBound by remember { mutableStateOf<AmountBound?>(null) }
    val minTarget = AmountTarget(
        value = minText,
        fractionDigits = AMOUNT_FRACTION_DIGITS,
        allowNegative = false,
        onValueChange = { minText = it },
    )
    val maxTarget = AmountTarget(
        value = maxText,
        fractionDigits = AMOUNT_FRACTION_DIGITS,
        allowNegative = false,
        onValueChange = { maxText = it },
    )

    SaldoBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.transactions_filters),
                style = MaterialTheme.typography.titleLarge,
            )

            FilterSection(title = stringResource(R.string.filter_section_type)) {
                TransactionType.entries.forEach { type ->
                    FilterChip(
                        selected = type in draft.types,
                        onClick = { draft = draft.copy(types = draft.types.toggled(type)) },
                        label = { Text(stringResource(type.labelRes)) },
                    )
                }
            }

            FilterSection(title = stringResource(R.string.filter_section_origin)) {
                FilterChip(
                    selected = draft.origin == TransactionOrigin.RECURRING,
                    onClick = { draft = draft.copy(origin = draft.origin.toggled(TransactionOrigin.RECURRING)) },
                    label = { Text(stringResource(R.string.filter_origin_recurring)) },
                )
                FilterChip(
                    selected = draft.origin == TransactionOrigin.MANUAL,
                    onClick = { draft = draft.copy(origin = draft.origin.toggled(TransactionOrigin.MANUAL)) },
                    label = { Text(stringResource(R.string.filter_origin_manual)) },
                )
            }

            FilterSection(title = stringResource(R.string.categories_title)) {
                // First, and set apart by its icon: "no category" is a peer of
                // the categories, not one of them, and it is the only way to
                // find the movements that slipped through uncategorized.
                FilterChip(
                    selected = draft.includeUncategorized,
                    onClick = {
                        draft = draft.copy(includeUncategorized = !draft.includeUncategorized)
                    },
                    label = { Text(stringResource(R.string.filter_category_none)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.LabelOff,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                )
                categories.forEach { category ->
                    FilterChip(
                        selected = category.id in draft.categoryIds,
                        onClick = {
                            draft = draft.copy(categoryIds = draft.categoryIds.toggled(category.id))
                        },
                        label = { Text(category.name) },
                    )
                }
            }

            if (accounts.isNotEmpty()) {
                FilterSection(title = stringResource(R.string.accounts_title)) {
                    accounts.forEach { account ->
                        FilterChip(
                            selected = account.id in draft.accountIds,
                            onClick = {
                                draft = draft.copy(accountIds = draft.accountIds.toggled(account.id))
                            },
                            label = { Text(account.name) },
                        )
                    }
                }
            }

            if (tags.isNotEmpty()) {
                FilterSection(title = stringResource(R.string.transaction_editor_tags)) {
                    tags.forEach { tag ->
                        FilterChip(
                            selected = tag.id in draft.tagIds,
                            onClick = { draft = draft.copy(tagIds = draft.tagIds.toggled(tag.id)) },
                            label = { Text(tag.name) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.filter_section_amount),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmountTextField(
                    target = minTarget,
                    label = stringResource(R.string.filter_amount_min),
                    onActivate = { activeBound = AmountBound.MIN },
                    modifier = Modifier.weight(1f),
                )
                AmountTextField(
                    target = maxTarget,
                    label = stringResource(R.string.filter_amount_max),
                    onActivate = { activeBound = AmountBound.MAX },
                    modifier = Modifier.weight(1f),
                )
            }
            // One keypad for both bounds: it follows whichever field was tapped.
            AmountKeypadHost(
                target = when (activeBound) {
                    AmountBound.MIN -> minTarget
                    AmountBound.MAX -> maxTarget
                    null -> null
                },
                onHide = { activeBound = null },
                compact = true,
            )

            Spacer(Modifier.height(24.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = {
                        draft = TransactionFilters(
                            query = draft.query,
                            datePreset = draft.datePreset,
                            customStart = draft.customStart,
                            customEnd = draft.customEnd,
                        )
                        minText = ""
                        maxText = ""
                    },
                ) {
                    Text(stringResource(R.string.filter_reset))
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        val min = MoneyInput.parse(minText)
                        val max = MoneyInput.parse(maxText)
                        // A reversed range would silently match nothing: normalize it.
                        val reversed = min != null && max != null && min > max
                        onApply(
                            draft.copy(
                                amountMin = if (reversed) max else min,
                                amountMax = if (reversed) min else max,
                            ),
                        )
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.filter_apply))
                }
            }
        }
    }
}

/** Which amount bound the in-app keypad is typing into, if any. */
private enum class AmountBound { MIN, MAX }

/** Digits accepted by the amount bounds; magnitudes span currencies, 2 is plenty. */
private const val AMOUNT_FRACTION_DIGITS = 2

private fun <T> Set<T>.toggled(value: T): Set<T> =
    if (value in this) this - value else this + value

/** Single-select tri-state: picking the current value clears it, another replaces it. */
private fun <T> T?.toggled(value: T): T? = if (this == value) null else value

@Composable
private fun FilterSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}
