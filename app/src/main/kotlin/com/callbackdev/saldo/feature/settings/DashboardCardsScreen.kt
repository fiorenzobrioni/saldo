package com.callbackdev.saldo.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.component.SaldoTopAppBar
import com.callbackdev.saldo.core.designsystem.component.SettingsGroup
import com.callbackdev.saldo.core.designsystem.component.SettingsSwitchRow
import com.callbackdev.saldo.core.designsystem.theme.saldoSurfaces

/**
 * Which cards the Dashboard shows, in the order they have there, and whether its accounts open
 * expanded (from Settings, "Appearance"). A page of its own: ten switches chosen once stood between
 * the user and the accounts, the budgets and the categories.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardCardsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val dashboardCards by viewModel.dashboardCardPreferences.collectAsStateWithLifecycle()
    val balanceAccountsExpandedDefault by viewModel.balanceAccountsExpandedByDefault.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.saldoSurfaces.canvas,
        topBar = {
            SaldoTopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.settings_dashboard_cards)) },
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            SettingsGroup {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_accounts_expanded),
                    hint = stringResource(R.string.settings_dashboard_accounts_expanded_hint),
                    checked = balanceAccountsExpandedDefault,
                    onCheckedChange = viewModel::onBalanceAccountsExpandedDefaultChanged,
                )
                // In the order the cards have on the page.
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_sts),
                    hint = stringResource(R.string.settings_dashboard_show_sts_hint),
                    checked = dashboardCards.showSafeToSpend,
                    onCheckedChange = viewModel::onShowSafeToSpendChanged,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_recent),
                    hint = stringResource(R.string.settings_dashboard_show_recent_hint),
                    checked = dashboardCards.showRecentTransactions,
                    onCheckedChange = viewModel::onShowRecentTransactionsChanged,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_comparison),
                    hint = stringResource(R.string.settings_dashboard_show_comparison_hint),
                    checked = dashboardCards.showMonthComparison,
                    onCheckedChange = viewModel::onShowMonthComparisonChanged,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_recap_teaser),
                    hint = stringResource(R.string.settings_dashboard_show_recap_teaser_hint),
                    checked = dashboardCards.showRecapTeaser,
                    onCheckedChange = viewModel::onShowRecapTeaserChanged,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_budget),
                    hint = stringResource(R.string.settings_dashboard_show_budget_hint),
                    checked = dashboardCards.showBudget,
                    onCheckedChange = viewModel::onShowBudgetCardChanged,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_upcoming),
                    hint = stringResource(R.string.settings_dashboard_show_upcoming_hint),
                    checked = dashboardCards.showUpcoming,
                    onCheckedChange = viewModel::onShowUpcomingChanged,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_recurring),
                    hint = stringResource(R.string.settings_dashboard_show_recurring_hint),
                    checked = dashboardCards.showRecurring,
                    onCheckedChange = viewModel::onShowRecurringChanged,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_savings),
                    hint = stringResource(R.string.settings_dashboard_show_savings_hint),
                    checked = dashboardCards.showSavingsGoals,
                    onCheckedChange = viewModel::onShowSavingsGoalsChanged,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dashboard_show_counterparties),
                    hint = stringResource(R.string.settings_dashboard_show_counterparties_hint),
                    checked = dashboardCards.showCounterparties,
                    onCheckedChange = viewModel::onShowCounterpartiesChanged,
                )
            }
        }
    }
}
