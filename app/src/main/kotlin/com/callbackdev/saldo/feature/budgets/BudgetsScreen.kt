package com.callbackdev.saldo.feature.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.component.EmptyState
import com.callbackdev.saldo.core.designsystem.component.ListSkeleton
import com.callbackdev.saldo.core.designsystem.component.SaldoCard
import com.callbackdev.saldo.core.designsystem.component.ThresholdProgressBar
import com.callbackdev.saldo.core.designsystem.theme.AvatarShape
import com.callbackdev.saldo.core.designsystem.theme.SaldoDimens
import com.callbackdev.saldo.core.designsystem.theme.saldoSurfaces
import com.callbackdev.saldo.core.designsystem.theme.tabularNumbers
import com.callbackdev.saldo.core.designsystem.visuals.CategoryVisuals
import com.callbackdev.saldo.core.designsystem.visuals.contentColorOn
import com.callbackdev.saldo.core.designsystem.visuals.indicatorColor
import com.callbackdev.saldo.core.designsystem.visuals.overallTitleRes
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetLevel
import com.callbackdev.saldo.core.domain.model.BudgetProgress
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Budget management: the overall budget as a hero card (or a call to
 * action to set one), then the category budgets sorted by how close each is
 * to its cap. Rows navigate to the editor; creation goes through the FAB.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEditor: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BudgetsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.saldoSurfaces.canvas,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.budgets_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (!uiState.isLoading && !uiState.isEmpty) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(R.string.budgets_add)) },
                    icon = {
                        Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                    },
                    onClick = { onNavigateToEditor(null) },
                )
            }
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> ListSkeleton(modifier = Modifier.padding(innerPadding))
            uiState.isEmpty -> BudgetsEmptyState(
                onCreate = { onNavigateToEditor(null) },
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            )

            else -> BudgetsContent(
                uiState = uiState,
                onEdit = { onNavigateToEditor(it.budget.id) },
                onCreate = { onNavigateToEditor(null) },
                onOpenForeignOverall = { onNavigateToEditor(it.id) },
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            )
        }
    }
}

@Composable
private fun BudgetsContent(
    uiState: BudgetsUiState,
    onEdit: (BudgetProgress) -> Unit,
    onCreate: () -> Unit,
    onOpenForeignOverall: (Budget) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(SaldoDimens.cardSpacing),
    ) {
        val overall = uiState.overall
        val foreignOverall = uiState.foreignOverall
        when {
            overall != null -> item(key = "overall") {
                OverallBudgetCard(
                    progress = overall,
                    today = uiState.today,
                    onClick = { onEdit(overall) },
                )
            }

            foreignOverall == null -> item(key = "overall") {
                OverallCallToAction(
                    title = stringResource(R.string.budgets_overall_cta_title),
                    body = stringResource(R.string.budgets_overall_cta_body),
                    onClick = onCreate,
                )
            }

            // Not listed below, so this is the only way to it.
            uiState.otherOverall.isEmpty() -> item(key = "overall") {
                val code = foreignOverall.currency.currencyCode
                OverallCallToAction(
                    title = stringResource(R.string.budgets_overall_foreign_title, code),
                    body = stringResource(R.string.budgets_overall_foreign_body, code),
                    onClick = { onOpenForeignOverall(foreignOverall) },
                )
            }
        }
        // Overall budgets in other currencies (ADR 40): visible with
        // conversion on instead of vanishing when the primary changes.
        items(uiState.otherOverall, key = { "overall-${it.budget.id}" }) { progress ->
            OverallBudgetCard(
                progress = progress,
                today = uiState.today,
                onClick = { onEdit(progress) },
            )
        }
        if (uiState.categoryBudgets.isNotEmpty()) {
            item(key = "categories-header") {
                Text(
                    text = stringResource(R.string.budgets_section_categories),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            items(uiState.categoryBudgets, key = { it.budget.id }) { progress ->
                CategoryBudgetCard(
                    progress = progress,
                    today = uiState.today,
                    onClick = { onEdit(progress) },
                )
            }
        }
    }
}

/** The hero: how much of the overall budget is left in its period. */
@Composable
private fun OverallBudgetCard(
    progress: BudgetProgress,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currency = progress.budget.currency
    val remaining = progress.remaining
    SaldoCard(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = SaldoDimens.cardPaddingLarge,
                vertical = SaldoDimens.cardPaddingLarge,
            ),
        ) {
            // No chevron: cards are tappable as a whole, like everywhere else
            // in the app (decision of 2026-07-13).
            Column {
                Text(
                    text = stringResource(progress.budget.periodRule.overallTitleRes()),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = budgetPeriodLabel(progress.period, today),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            if (progress.level == BudgetLevel.OVER) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            R.string.budgets_overspent_by,
                            MoneyFormatter.format(remaining.abs(), currency),
                        ),
                        style = MaterialTheme.typography.headlineSmall.tabularNumbers(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                Text(
                    text = stringResource(
                        R.string.budgets_remaining,
                        MoneyFormatter.format(remaining, currency),
                    ),
                    style = MaterialTheme.typography.headlineSmall.tabularNumbers(),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(12.dp))
            ThresholdProgressBar(
                fraction = progress.fraction,
                color = progress.level.indicatorColor(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(
                        R.string.budgets_spent_of,
                        // "≈" when the spend carries converted foreign movements (ADR 40).
                        (if (progress.includesConvertedSpend) "≈ " else "") +
                            MoneyFormatter.format(progress.spent, currency),
                        MoneyFormatter.format(progress.limit, currency),
                    ),
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatPercent(progress.fraction),
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    fontWeight = FontWeight.Medium,
                    color = progress.level.indicatorColor(),
                )
            }
            carriedOverLabel(progress)?.let { SecondaryLine(it) }
        }
    }
}

/** Hero-slot call to action shown while no overall budget exists. */
@Composable
private fun OverallCallToAction(
    title: String,
    body: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SaldoCard(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = SaldoDimens.cardPaddingLarge,
                vertical = SaldoDimens.cardPaddingLarge,
            ),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One category budget: avatar, name, progress bar and percentage. */
@Composable
private fun CategoryBudgetCard(
    progress: BudgetProgress,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val category = progress.category ?: return
    // The budget's own currency: with conversion on the list can hold
    // budgets in currencies other than the primary one (ADR 40).
    val currency = progress.budget.currency
    SaldoCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                horizontal = SaldoDimens.cardPadding,
                vertical = SaldoDimens.cardPaddingVertical,
            ),
        ) {
            val avatarColor = CategoryVisuals.color(category.color)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(AvatarShape)
                    .background(avatarColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = CategoryVisuals.icon(category.icon),
                    contentDescription = null,
                    tint = contentColorOn(avatarColor),
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(6.dp))
                ThresholdProgressBar(
                    fraction = progress.fraction,
                    color = progress.level.indicatorColor(),
                    height = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.budgets_spent_of,
                        // "≈" when the spend carries converted foreign movements (ADR 40).
                        (if (progress.includesConvertedSpend) "≈ " else "") +
                            MoneyFormatter.format(progress.spent, currency),
                        MoneyFormatter.format(progress.limit, currency),
                    ),
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                carriedOverLabel(progress)?.let { SecondaryLine(it) }
                // The calendar month is the ordinary case and goes without saying.
                if (!progress.period.isCalendarMonth) {
                    SecondaryLine(budgetPeriodLabel(progress.period, today))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (progress.level == BudgetLevel.OVER) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = stringResource(R.string.budgets_over_a11y),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    text = formatPercent(progress.fraction),
                    style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                    color = progress.level.indicatorColor(),
                )
            }
        }
    }
}

@Composable
private fun SecondaryLine(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun BudgetsEmptyState(onCreate: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        icon = Icons.Outlined.Savings,
        title = stringResource(R.string.budgets_empty_title),
        body = stringResource(R.string.budgets_empty_body),
        modifier = modifier,
        actionLabel = stringResource(R.string.budgets_empty_cta),
        onAction = onCreate,
    )
}

@Composable
internal fun formatPercent(fraction: Float): String =
    stringResource(R.string.stats_percent, (fraction * 100).roundToInt())
