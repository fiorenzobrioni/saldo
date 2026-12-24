package com.callbackdev.saldo.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.component.SaldoCardDefaults
import com.callbackdev.saldo.core.designsystem.component.SaldoDropdownMenu
import com.callbackdev.saldo.core.designsystem.theme.AvatarShape
import com.callbackdev.saldo.core.designsystem.theme.SaldoDimens
import com.callbackdev.saldo.core.designsystem.theme.moneyColors
import com.callbackdev.saldo.core.designsystem.theme.tabularNumbers
import com.callbackdev.saldo.core.designsystem.visuals.CategoryVisuals
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.model.isRecurring

/**
 * One day's movements stacked inside their card, a hairline inset divider
 * between consecutive ones: the Transactions list and an account's own. Each row
 * is keyed by its movement, so when one leaves the day the rows after it keep
 * their own swipe state instead of taking the one of the row that was there.
 */
@Composable
internal fun SwipeableTransactionRows(
    items: List<TransactionListItem>,
    onClick: (TransactionListItem) -> Unit,
    onDelete: (TransactionListItem) -> Unit,
    onDuplicate: (TransactionListItem) -> Unit,
) {
    items.forEachIndexed { index, item ->
        key(item.id) {
            if (index > 0) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            SwipeableTransactionRow(
                item = item,
                onClick = { onClick(item) },
                onDelete = { onDelete(item) },
                // A balance adjustment is not something to repeat.
                onDuplicate = if (item.transaction.type == TransactionType.ADJUSTMENT) {
                    null
                } else {
                    { onDuplicate(item) }
                },
            )
        }
    }
}

/**
 * A movement row that can be swiped away (end to start) to delete it. Flat, so
 * it sits inside a day's grouped card: the opaque foreground hides the delete
 * background until swiped, and the parent card clips the rounded corners.
 *
 * A long press opens the row's context menu, which today holds one action:
 * [onDuplicate], the shortcut that opens a new movement prefilled from this one
 * (Fase 39, F2). Null hides the menu, for the rows that cannot be duplicated
 * (balance adjustments) or the lists that do not offer it.
 */
@Composable
private fun SwipeableTransactionRow(
    item: TransactionListItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onDuplicate: (() -> Unit)? = null,
) {
    val currentOnDelete by rememberUpdatedState(onDelete)
    val haptics = LocalHapticFeedback.current
    // Remembered for this movement and never saved: a saved "dismissed" would be
    // read back by whichever row stands in the same place when the list returns,
    // and the effect below would delete that movement without a gesture.
    val positionalThreshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismissState = remember(item.id) {
        SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold)
    }
    var menuOpen by remember { mutableStateOf(false) }
    // Trigger the delete when the row settles in the dismissed state, observing
    // the state instead of vetoing it from a callback (confirmValueChange is
    // deprecated). Only the end-to-start direction is enabled below, and the box
    // reaches EndToStart only past the swipe threshold, so a short drag that
    // snaps back never deletes.
    LaunchedEffect(dismissState) {
        snapshotFlow { dismissState.currentValue }
            .collect { value ->
                if (value == SwipeToDismissBoxValue.EndToStart) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnDelete()
                }
            }
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.transaction_editor_delete),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(end = 24.dp),
                )
            }
        },
        modifier = modifier,
    ) {
        Box {
            Surface(
                color = SaldoCardDefaults.containerColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = onDuplicate?.let {
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuOpen = true
                            }
                        },
                        onLongClickLabel = onDuplicate?.let {
                            stringResource(R.string.transaction_action_duplicate)
                        },
                    ),
            ) {
                TransactionRowContent(
                    item = item,
                    modifier = Modifier.padding(
                        horizontal = SaldoDimens.rowPaddingHorizontal,
                        vertical = SaldoDimens.rowPaddingVertical,
                    ),
                )
            }
            if (onDuplicate != null) {
                SaldoDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.transaction_action_duplicate)) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onDuplicate()
                        },
                    )
                }
            }
        }
    }
}

/**
 * The inner layout of a movement row (avatar, title/subtitle, signed amount)
 * without any surface of its own, so it can sit inside a filled row card or a
 * flat grouped list (e.g. the dashboard's recent movements).
 */
@Composable
internal fun TransactionRowContent(
    item: TransactionListItem,
    modifier: Modifier = Modifier,
    dateLabel: String? = null,
) {
    val transaction = item.transaction
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransactionAvatar(item = item)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = itemTitle(item),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = itemSubtitle(item),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (transaction.isRecurring) {
            Icon(
                imageVector = Icons.Outlined.Repeat,
                contentDescription = stringResource(R.string.transaction_recurring_badge),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(16.dp),
            )
        }
        if (transaction.isExcludedFromStats) {
            Icon(
                imageVector = Icons.Outlined.VisibilityOff,
                contentDescription =
                stringResource(R.string.transaction_editor_exclude_stats),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(16.dp),
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = itemAmountText(item),
                style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                color = itemAmountColor(item),
            )
            // Countervalue of a foreign amount at its own day's rate (ADR 40),
            // only on the rows that need declaring.
            if (item.countervalue != null && item.countervalueCurrency != null) {
                Text(
                    text = "≈ " + MoneyFormatter.format(item.countervalue, item.countervalueCurrency),
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (dateLabel != null) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TransactionAvatar(
    item: TransactionListItem,
    modifier: Modifier = Modifier,
) {
    val type = item.transaction.type
    val isCategorized = type == TransactionType.EXPENSE || type == TransactionType.INCOME
    val background: Color
    val tint: Color
    val icon: ImageVector
    if (isCategorized && item.category != null) {
        background = CategoryVisuals.color(item.category.color).copy(alpha = 0.16f)
        tint = CategoryVisuals.color(item.category.color)
        icon = CategoryVisuals.icon(item.category.icon)
    } else {
        background = MaterialTheme.colorScheme.surfaceContainerHighest
        tint = MaterialTheme.colorScheme.onSurfaceVariant
        icon = when (type) {
            TransactionType.TRANSFER -> Icons.Outlined.SwapHoriz
            TransactionType.ADJUSTMENT -> Icons.Outlined.Tune
            else -> Icons.Outlined.Category
        }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .clip(AvatarShape)
            .background(background),
    ) {
        Icon(
            imageVector = icon,
            // With a description the row never writes its category: the icon says
            // it to who sees it, this to who listens.
            contentDescription = item.category?.name?.takeIf {
                isCategorized && item.transaction.description != null
            },
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun itemTitle(item: TransactionListItem): String {
    val transaction = item.transaction
    return transaction.description
        ?: item.category?.name
        ?: when (transaction.type) {
            TransactionType.TRANSFER,
            TransactionType.ADJUSTMENT,
            -> stringResource(transaction.type.labelRes())

            else -> stringResource(R.string.transaction_uncategorized)
        }
}

@Composable
private fun itemSubtitle(item: TransactionListItem): String {
    val transaction = item.transaction
    if (transaction.type == TransactionType.TRANSFER) {
        return stringResource(
            R.string.transaction_transfer_route,
            item.account?.name.orEmpty(),
            item.toAccount?.name.orEmpty(),
        )
    }
    return buildList {
        item.account?.let { add(it.name) }
        if (transaction.isRefund) add(stringResource(R.string.transaction_refund_label))
    }.joinToString(separator = " · ")
}

@Composable
private fun itemAmountText(item: TransactionListItem): String {
    val transaction = item.transaction
    return when (transaction.type) {
        TransactionType.TRANSFER ->
            MoneyFormatter.format(transaction.amount.abs(), transaction.currency)

        TransactionType.INCOME, TransactionType.ADJUSTMENT ->
            MoneyFormatter.formatSigned(transaction.amount, transaction.currency)

        TransactionType.EXPENSE ->
            MoneyFormatter.format(transaction.amount, transaction.currency)
    }
}

@Composable
private fun itemAmountColor(item: TransactionListItem): Color = when (item.transaction.type) {
    TransactionType.INCOME -> MaterialTheme.moneyColors.income
    TransactionType.TRANSFER, TransactionType.ADJUSTMENT -> MaterialTheme.moneyColors.neutral
    TransactionType.EXPENSE -> MaterialTheme.moneyColors.expense
}
