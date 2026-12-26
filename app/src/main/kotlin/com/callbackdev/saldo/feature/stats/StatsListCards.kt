package com.callbackdev.saldo.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.component.EntityAvatar
import com.callbackdev.saldo.core.designsystem.component.SaldoCard
import com.callbackdev.saldo.core.designsystem.theme.SaldoDimens
import com.callbackdev.saldo.core.designsystem.theme.tabularNumbers
import com.callbackdev.saldo.core.designsystem.visuals.AccountVisuals
import com.callbackdev.saldo.core.designsystem.visuals.CategoryVisuals
import com.callbackdev.saldo.feature.tags.TagAvatar
import com.callbackdev.saldo.feature.tags.tagColor
import java.math.BigDecimal
import java.util.Currency

/** Card shell shared by the statistics sections. */
@Composable
internal fun StatsCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SaldoCard(
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(SaldoDimens.cardPadding)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** Inline note for a card whose period holds no data. */
@Composable
internal fun NoPeriodData(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.stats_no_data_period),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * Category shares of the period's spend: the donut (when provided) or an
 * inline total, then one row per category with avatar, amount, percent, bar.
 */
@Composable
internal fun CategorySharesCard(
    slices: List<CategorySlice>,
    total: BigDecimal,
    currency: Currency,
    modifier: Modifier = Modifier,
    chart: (@Composable () -> Unit)? = null,
    onSliceClick: ((CategorySlice) -> Unit)? = null,
) {
    StatsCard(
        title = stringResource(R.string.stats_categories_title),
        modifier = modifier,
    ) {
        if (slices.isEmpty()) {
            NoPeriodData()
            return@StatsCard
        }
        if (chart != null) {
            chart()
        } else {
            Text(
                text = MoneyFormatter.format(total, currency),
                style = MaterialTheme.typography.headlineSmall.tabularNumbers(),
            )
            Text(
                text = stringResource(R.string.stats_total_spent_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        slices.forEach { slice ->
            // A null category is the uncategorized bucket: generic glyph,
            // neutral grey, localized label.
            val avatarColor = CategoryVisuals.color(slice.category?.color)
            ShareRow(
                avatar = {
                    EntityAvatar(
                        icon = CategoryVisuals.icon(slice.category?.icon),
                        color = avatarColor,
                        size = AVATAR_SIZE,
                    )
                },
                name = slice.category?.name
                    ?: stringResource(R.string.transaction_uncategorized),
                amount = MoneyFormatter.format(slice.amount, currency),
                percentLabel = stringResource(R.string.stats_percent, slice.percent),
                fraction = slice.fraction,
                barColor = avatarColor,
                onClick = onSliceClick?.let { { it(slice) } },
            )
        }
    }
}

/** Per-account spend of the period, each a share of it like the categories above. */
@Composable
internal fun AccountSpendsCard(
    spends: List<AccountSpend>,
    currency: Currency,
    modifier: Modifier = Modifier,
    onAccountClick: ((AccountSpend) -> Unit)? = null,
) {
    StatsCard(
        title = stringResource(R.string.stats_accounts_title),
        modifier = modifier,
    ) {
        if (spends.isEmpty()) {
            NoPeriodData()
            return@StatsCard
        }
        spends.forEach { spend ->
            val avatarColor = AccountVisuals.color(spend.account.color)
            ShareRow(
                avatar = {
                    EntityAvatar(
                        icon = AccountVisuals.icon(spend.account.icon),
                        color = avatarColor,
                        size = AVATAR_SIZE,
                    )
                },
                name = spend.account.name,
                amount = MoneyFormatter.format(spend.amount, currency),
                percentLabel = stringResource(R.string.stats_percent, spend.percent),
                fraction = spend.fraction,
                barColor = avatarColor,
                onClick = onAccountClick?.let { { it(spend) } },
            )
        }
    }
}

/**
 * Per-tag spend of the period, each a share of the whole. Shown only with a tag in the period:
 * who does not use tags has nothing to read here. The biggest few at once, the others on request.
 */
@Composable
internal fun TagSpendsCard(
    spends: List<TagSpend>,
    currency: Currency,
    onTagClick: (TagSpend) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val shown = if (expanded) spends else spends.take(COLLAPSED_TAGS)
    StatsCard(title = stringResource(R.string.stats_tags_title), modifier = modifier) {
        Text(
            text = stringResource(R.string.stats_tags_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        shown.forEach { spend ->
            ShareRow(
                avatar = { TagAvatar(name = spend.tag.name, size = AVATAR_SIZE) },
                name = spend.tag.name,
                amount = MoneyFormatter.format(spend.amount, currency),
                percentLabel = stringResource(R.string.stats_percent, spend.percent),
                fraction = spend.fraction,
                barColor = tagColor(spend.tag.name),
                onClick = { onTagClick(spend) },
            )
        }
        val hidden = spends.size - shown.size
        if (hidden > 0) {
            TextButton(onClick = { expanded = true }) {
                Text(pluralStringResource(R.plurals.stats_tags_more, hidden, hidden))
            }
        }
    }
}

/** One row of a share list: avatar, name, amount/percent, proportional bar. */
@Composable
private fun ShareRow(
    avatar: @Composable () -> Unit,
    name: String,
    amount: String,
    percentLabel: String,
    fraction: Float,
    barColor: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val rowModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = rowModifier.padding(vertical = 8.dp),
    ) {
        avatar()
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text(
                    text = amount,
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShareBar(
                    fraction = fraction,
                    color = barColor,
                    modifier = Modifier.weight(1f),
                )
                // As wide as "100%" whatever it says, so every bar has the same track and
                // their lengths compare down the list.
                Text(
                    text = percentLabel,
                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.width(with(LocalDensity.current) { PERCENT_WIDTH.toDp() }),
                )
            }
        }
    }
}

/** Thin proportional bar; [fraction] in 0..1. */
@Composable
private fun ShareBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(BAR_HEIGHT)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(CircleShape)
                .background(color),
        )
    }
}

private const val COLLAPSED_TAGS = 5
private val AVATAR_SIZE = 40.dp
private val BAR_HEIGHT = 6.dp
private val PERCENT_WIDTH = 38.sp

/** Accessible mini-legend: colored dot plus label per series (never color-only). */
@Composable
internal fun ChartLegend(
    entries: List<Pair<Color, String>>,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier,
    ) {
        entries.forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(LEGEND_DOT)
                        .clip(CircleShape)
                        .background(color),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

private val LEGEND_DOT = 10.dp
