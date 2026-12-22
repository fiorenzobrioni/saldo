package com.callbackdev.saldo.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.component.SaldoCard
import com.callbackdev.saldo.core.designsystem.component.ThresholdProgressBar
import com.callbackdev.saldo.core.designsystem.theme.SaldoDimens
import com.callbackdev.saldo.core.designsystem.theme.moneyColors
import com.callbackdev.saldo.core.designsystem.theme.tabularNumbers
import com.callbackdev.saldo.core.domain.model.SavingsGoalProgress
import com.callbackdev.saldo.core.domain.usecase.SavingsGoalsTotals
import java.util.Currency
import kotlin.math.roundToInt

/** Number of goals previewed on the dashboard card before the "+N more" line. */
private const val PREVIEW_GOALS = 3

/**
 * Dashboard card for savings goals: the total saved in the primary currency
 * (foreign goals converted, marked "≈"; ADR 40) with an overall bar, then the
 * goals closest to completion. With no goals it shows an invitation to create
 * one (like the budget card), so it doubles as an entry point. Tap opens the
 * savings goals screen. Shown whenever the card is enabled in Settings (caller
 * guards on the preference only).
 */
@Composable
internal fun SavingsGoalsCard(
    goals: List<SavingsGoalProgress>,
    totals: SavingsGoalsTotals,
    currency: Currency,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SaldoCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(
                horizontal = SaldoDimens.cardPadding,
                vertical = SaldoDimens.cardPaddingVertical,
            ),
        ) {
            DashboardCardHeader(
                icon = Icons.Outlined.Flag,
                title = stringResource(R.string.dashboard_savings_title),
            )
            if (goals.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.dashboard_savings_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            // Zero only when every goal is foreign and none has a rate: no sum to show.
            if (totals.target.signum() > 0) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = (if (totals.isEstimated) "≈ " else "") + stringResource(
                        R.string.dashboard_savings_saved_of,
                        MoneyFormatter.format(totals.saved, currency),
                        MoneyFormatter.format(totals.target, currency),
                    ),
                    style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                ThresholdProgressBar(
                    fraction = totals.saved.toFloat() / totals.target.toFloat(),
                    color = MaterialTheme.moneyColors.income,
                    height = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val preview = goals.sortedByDescending { it.fraction }.take(PREVIEW_GOALS)
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                preview.forEach { GoalPreviewRow(progress = it) }
            }
            val remaining = goals.size - preview.size
            if (remaining > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.dashboard_savings_more, remaining),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GoalPreviewRow(progress: SavingsGoalProgress, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = progress.goal.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.stats_percent, (progress.fraction * 100).roundToInt()),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.moneyColors.income,
        )
    }
}
