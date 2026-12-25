package com.callbackdev.saldo.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.callbackdev.saldo.R
import com.callbackdev.saldo.feature.guide.GuideScreen
import com.callbackdev.saldo.feature.accounts.AccountDetailScreen
import com.callbackdev.saldo.feature.accounts.AccountEditorScreen
import com.callbackdev.saldo.feature.applock.SecurityScreen
import com.callbackdev.saldo.feature.backup.BackupScreen
import com.callbackdev.saldo.feature.accounts.AccountsScreen
import com.callbackdev.saldo.feature.budgets.BudgetEditorScreen
import com.callbackdev.saldo.feature.budgets.BudgetsScreen
import com.callbackdev.saldo.feature.categories.CategoriesScreen
import com.callbackdev.saldo.feature.counterparties.CounterpartiesScreen
import com.callbackdev.saldo.feature.categories.CategoryEditorScreen
import com.callbackdev.saldo.feature.dashboard.DashboardScreen
import com.callbackdev.saldo.feature.rates.ExchangeRatesScreen
import com.callbackdev.saldo.feature.recap.MonthlyRecapScreen
import com.callbackdev.saldo.feature.recurring.RecurringRuleEditorScreen
import com.callbackdev.saldo.feature.recurring.RecurrencesScreen
import com.callbackdev.saldo.feature.recurring.toEditorRoute
import com.callbackdev.saldo.feature.savings.SavingsGoalEditorScreen
import com.callbackdev.saldo.feature.savings.SavingsGoalsScreen
import com.callbackdev.saldo.feature.settings.CreditsScreen
import com.callbackdev.saldo.feature.settings.DashboardCardsScreen
import com.callbackdev.saldo.feature.settings.SettingsScreen
import com.callbackdev.saldo.feature.stats.FilteredTransactionsScreen
import com.callbackdev.saldo.feature.stats.StatsScreen
import com.callbackdev.saldo.feature.tags.TagsScreen
import com.callbackdev.saldo.core.domain.undo.UndoableDelete
import com.callbackdev.saldo.feature.transactions.TransactionEditorScreen
import com.callbackdev.saldo.feature.transactions.TransactionsScreen
import com.callbackdev.saldo.feature.upcoming.UpcomingScreen
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.TransactionType

/** Height of the Material 3 navigation bar content (excluding the system inset). */
private val BottomBarHeight = 80.dp

/** The largest a bottom bar label gets: "Impostazioni" in a quarter of a 360 dp screen. */
private val BottomBarLabelMax = 13.dp

/** Duration of the screen and bottom-bar transitions (the 700ms default feels slow). */
private const val NAV_TRANSITION_MS = 300

/** How far the incoming/outgoing screens slide, as a fraction (1/N) of their width. */
private const val SLIDE_DIVISOR = 6

/**
 * Root composable: the Navigation 3 display with a bottom navigation bar shown
 * only on the top-level destinations.
 *
 * The bottom bar is drawn as an overlay on top of the display rather than in a
 * Scaffold slot on purpose: a Scaffold's bottom bar reshapes the shared content
 * area, and animating its visibility makes that area's height jump when the
 * enter/exit animation ends, so a destination that anchors content to the
 * bottom (e.g. the amount keypad) visibly snaps down after opening. With the
 * overlay, every destination is laid out at its final size from the first
 * frame - top-level screens simply reserve [BottomBarHeight] at the bottom -
 * and only the bar itself slides in and out.
 */
@Composable
fun SaldoApp(
    quickAction: TransactionType? = null,
    onQuickActionHandled: () -> Unit = {},
    openBackup: Boolean = false,
    onOpenBackupHandled: () -> Unit = {},
    openBudgets: Boolean = false,
    onOpenBudgetsHandled: () -> Unit = {},
) {
    // One back stack per tab (Nav3 multiple-back-stacks recipe): switching
    // tabs keeps every tab's ViewModels, scroll and filters alive.
    val nav = rememberSaldoNavigationState()
    val currentRoute = nav.currentRoute
    val isTopLevel = TopLevelDestination.entries.any { it.route == currentRoute }

    // A launcher shortcut asked for a specific movement: open its editor once,
    // on top of whatever is showing, then hand the request back as consumed so a
    // recomposition or rotation cannot re-open it.
    LaunchedEffect(quickAction) {
        if (quickAction != null) {
            nav.navigate(TransactionEditorRoute(initialTypeName = quickAction.name))
            onQuickActionHandled()
        }
    }

    // The backup reminder notification was tapped: land on the Backup screen,
    // on top of whatever is showing, unless it is already there.
    LaunchedEffect(openBackup) {
        if (openBackup) {
            if (nav.currentRoute != BackupRoute) nav.navigate(BackupRoute)
            onOpenBackupHandled()
        }
    }

    // The month ring's "set a monthly budget" card was tapped: land on the
    // budgets, where the monthly one is set, unless they are already showing.
    LaunchedEffect(openBudgets) {
        if (openBudgets) {
            if (nav.currentRoute != BudgetsRoute) nav.navigate(BudgetsRoute)
            onOpenBudgetsHandled()
        }
    }

    // An entity deleted from its editor (movement, budget, savings goal) is
    // announced here, after the editor has closed: the undo snackbar shows on
    // whatever screen it returned to.
    val undoViewModel: UndoDeleteViewModel = hiltViewModel()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(undoViewModel) {
        undoViewModel.events.collect { event ->
            val messageRes = when (event) {
                is UndoableDelete.Movement -> R.string.transactions_snackbar_deleted
                is UndoableDelete.Budget -> R.string.budgets_snackbar_deleted
                is UndoableDelete.Goal -> R.string.savings_snackbar_deleted
            }
            val result = snackbarHostState.showSnackbar(
                message = resources.getString(messageRes),
                actionLabel = resources.getString(R.string.action_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                undoViewModel.undo(event)
            }
        }
    }
    LaunchedEffect(undoViewModel) {
        undoViewModel.undoFailed.collect {
            snackbarHostState.showSnackbar(resources.getString(R.string.editor_write_failed))
        }
    }

    // Reserve space for the bar only where it is shown; detail screens fill the
    // whole height so their bottom-anchored content lands in its final place.
    val topLevelModifier = Modifier.padding(bottom = BottomBarHeight)

    val provider = entryProvider {
        entry<DashboardRoute> {
            DashboardScreen(
                modifier = topLevelModifier,
                onNavigateToAccounts = { nav.navigate(AccountsRoute) },
                onNavigateToAccount = { id -> nav.navigate(AccountDetailRoute(id)) },
                onCreateFirstAccount = { nav.navigate(AccountEditorRoute()) },
                onNavigateToNewTransaction = { type ->
                    nav.navigate(TransactionEditorRoute(initialTypeName = type.name))
                },
                onNavigateToEditTransaction = { id ->
                    nav.navigate(TransactionEditorRoute(id))
                },
                onSeeAllTransactions = { nav.switchTab(TopLevelDestination.TRANSACTIONS) },
                onNavigateToStats = { nav.switchTab(TopLevelDestination.STATS) },
                onNavigateToRecurrences = { nav.navigate(RecurrencesRoute) },
                onNavigateToPending = { nav.navigate(UpcomingRoute(pendingOnly = true)) },
                onNavigateToUpcoming = { nav.navigate(UpcomingRoute()) },
                onNavigateToBudgets = { nav.navigate(BudgetsRoute) },
                onNavigateToSavingsGoals = { nav.navigate(SavingsGoalsRoute) },
                onNavigateToCounterparties = { nav.navigate(CounterpartiesRoute) },
                onNavigateToFiltered = { route -> nav.navigate(route) },
                onNavigateToRecap = { month ->
                    nav.navigate(MonthlyRecapRoute(month.year, month.monthValue))
                },
                onNavigateToRates = { nav.navigate(ExchangeRatesRoute) },
                onNavigateToBackup = { nav.navigate(BackupRoute) },
            )
        }
        entry<TransactionsRoute> {
            TransactionsScreen(
                modifier = topLevelModifier,
                onNavigateToNewTransaction = { type ->
                    nav.navigate(TransactionEditorRoute(initialTypeName = type.name))
                },
                onNavigateToEditTransaction = { id ->
                    nav.navigate(TransactionEditorRoute(id))
                },
                onNavigateToDuplicateTransaction = { id ->
                    nav.navigate(TransactionEditorRoute(duplicateOfId = id))
                },
                onNavigateToAccounts = { nav.navigate(AccountsRoute) },
            )
        }
        entry<StatsRoute> {
            StatsScreen(
                modifier = topLevelModifier,
                onNavigateToFiltered = { route -> nav.navigate(route) },
                onNavigateToRecap = { month ->
                    nav.navigate(MonthlyRecapRoute(month.year, month.monthValue))
                },
            )
        }
        entry<SettingsRoute> {
            SettingsScreen(
                modifier = topLevelModifier,
                onNavigateToAccounts = { nav.navigate(AccountsRoute) },
                onNavigateToCategories = { nav.navigate(CategoriesRoute) },
                onNavigateToTags = { nav.navigate(TagsRoute) },
                onNavigateToRecurrences = { nav.navigate(RecurrencesRoute) },
                onNavigateToBudgets = { nav.navigate(BudgetsRoute) },
                onNavigateToSavingsGoals = { nav.navigate(SavingsGoalsRoute) },
                onNavigateToCounterparties = { nav.navigate(CounterpartiesRoute) },
                onNavigateToSecurity = { nav.navigate(SecurityRoute) },
                onNavigateToBackup = { nav.navigate(BackupRoute) },
                onNavigateToGuide = { nav.navigate(GuideRoute) },
                onNavigateToCredits = { nav.navigate(CreditsRoute) },
                onNavigateToDashboardCards = { nav.navigate(DashboardCardsRoute) },
                onNavigateToRates = { nav.navigate(ExchangeRatesRoute) },
            )
        }
        entry<AccountsRoute> {
            AccountsScreen(
                onNavigateBack = { nav.goBackFrom(it) },
                onNavigateToNewAccount = { nav.navigate(AccountEditorRoute()) },
                onNavigateToAccount = { id -> nav.navigate(AccountDetailRoute(id)) },
                onNavigateToRates = { nav.navigate(ExchangeRatesRoute) },
            )
        }
        entry<AccountDetailRoute> { route ->
            AccountDetailScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
                onNavigateToEdit = { id -> nav.navigate(AccountEditorRoute(id)) },
                onNavigateToNewTransaction = { accountId ->
                    nav.navigate(TransactionEditorRoute(initialAccountId = accountId))
                },
                onNavigateToTransaction = { id -> nav.navigate(TransactionEditorRoute(id)) },
                onNavigateToDuplicate = { id -> nav.navigate(TransactionEditorRoute(duplicateOfId = id)) },
            )
        }
        entry<AccountEditorRoute> { route ->
            AccountEditorScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
            )
        }
        entry<CategoriesRoute> {
            CategoriesScreen(
                onNavigateBack = { nav.goBackFrom(it) },
                onNavigateToNewCategory = { type ->
                    nav.navigate(CategoryEditorRoute(initialTypeName = type.name))
                },
                onNavigateToEditCategory = { id ->
                    nav.navigate(CategoryEditorRoute(categoryId = id))
                },
            )
        }
        entry<CategoryEditorRoute> { route ->
            CategoryEditorScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
            )
        }
        entry<TagsRoute> {
            TagsScreen(onNavigateBack = { nav.goBackFrom(it) })
        }
        entry<ExchangeRatesRoute> {
            ExchangeRatesScreen(onNavigateBack = { nav.goBackFrom(it) })
        }
        entry<TransactionEditorRoute> { route ->
            TransactionEditorScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
                // The copy opens on top of the original's editor: back returns there.
                onNavigateToDuplicate = { id -> nav.navigate(TransactionEditorRoute(duplicateOfId = id)) },
            )
        }
        entry<RecurrencesRoute> {
            RecurrencesScreen(
                onNavigateBack = { nav.goBackFrom(it) },
                onNavigateToUpcoming = { nav.navigate(UpcomingRoute()) },
                onNavigateToNewRule = { type ->
                    nav.navigate(RecurringRuleEditorRoute(initialTypeName = type.name))
                },
                onNavigateToEditRule = { id ->
                    nav.navigate(RecurringRuleEditorRoute(id))
                },
                onNavigateToSuggestedRule = { item ->
                    nav.navigate(item.toEditorRoute())
                },
            )
        }
        entry<RecurringRuleEditorRoute> { route ->
            RecurringRuleEditorScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
            )
        }
        entry<UpcomingRoute> { route ->
            UpcomingScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
                onNavigateToTransaction = { id -> nav.navigate(TransactionEditorRoute(id)) },
            )
        }
        entry<BudgetsRoute> {
            BudgetsScreen(
                onNavigateBack = { nav.goBackFrom(it) },
                onNavigateToEditor = { id -> nav.navigate(BudgetEditorRoute(id)) },
            )
        }
        entry<BudgetEditorRoute> { route ->
            BudgetEditorScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
            )
        }
        entry<SavingsGoalsRoute> {
            SavingsGoalsScreen(
                onNavigateBack = { nav.goBackFrom(it) },
                onNavigateToEditor = { id -> nav.navigate(SavingsGoalEditorRoute(id)) },
            )
        }
        entry<SavingsGoalEditorRoute> { route ->
            SavingsGoalEditorScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
                onNavigateToNewAccount = {
                    nav.navigate(AccountEditorRoute(initialTypeName = AccountType.SAVINGS.name))
                },
            )
        }
        entry<CounterpartiesRoute> {
            CounterpartiesScreen(
                onNavigateBack = { nav.goBackFrom(it) },
                onNavigateToDrillDown = { route -> nav.navigate(route) },
                onNavigateToEditor = { route -> nav.navigate(route) },
            )
        }
        entry<FilteredTransactionsRoute> { route ->
            FilteredTransactionsScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
                onNavigateToTransaction = { id ->
                    nav.navigate(TransactionEditorRoute(id))
                },
            )
        }
        entry<MonthlyRecapRoute> { route ->
            MonthlyRecapScreen(
                route = route,
                onNavigateBack = { nav.goBackFrom(route) },
            )
        }
        entry<SecurityRoute> {
            SecurityScreen(onNavigateBack = { nav.goBackFrom(it) })
        }
        entry<BackupRoute> {
            BackupScreen(onNavigateBack = { nav.goBackFrom(it) })
        }
        entry<GuideRoute> {
            GuideScreen(onNavigateBack = { nav.goBackFrom(it) })
        }
        entry<CreditsRoute> {
            CreditsScreen(onNavigateBack = { nav.goBackFrom(it) })
        }
        entry<DashboardCardsRoute> {
            DashboardCardsScreen(onNavigateBack = { nav.goBackFrom(it) })
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavDisplay(
            // Entries are decorated per tab stack, so hidden tabs keep their
            // ViewModels and saved state alive across switches.
            entries = nav.rememberDecoratedEntries(provider),
            modifier = Modifier.fillMaxSize(),
            onBack = { nav.goBack() },
            // The library default is a 700ms fade, which feels sluggish; a short
            // slide + fade (~300ms) reads as snappy and premium instead.
            transitionSpec = { forwardTransition() },
            popTransitionSpec = { backwardTransition() },
            predictivePopTransitionSpec = { backwardTransition() },
        )

        AnimatedVisibility(
            visible = isTopLevel,
            enter = slideInVertically(tween(NAV_TRANSITION_MS)) { it },
            exit = slideOutVertically(tween(NAV_TRANSITION_MS)) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            SaldoBottomBar(
                selected = nav.selected,
                onSelect = { nav.switchTab(it) },
            )
        }

        // Above the bottom bar on the top-level screens, above the system bar
        // elsewhere (the editors are closed by the time the snackbar shows).
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isTopLevel) BottomBarHeight else 0.dp),
        )
    }
}

/** Push transition: the incoming screen slides in from the right and fades in. */
private fun forwardTransition(): ContentTransform {
    val enter = fadeIn(tween(NAV_TRANSITION_MS, easing = FastOutSlowInEasing)) +
        slideInHorizontally(tween(NAV_TRANSITION_MS, easing = FastOutSlowInEasing)) { it / SLIDE_DIVISOR }
    val exit = fadeOut(tween(NAV_TRANSITION_MS, easing = FastOutSlowInEasing)) +
        slideOutHorizontally(tween(NAV_TRANSITION_MS, easing = FastOutSlowInEasing)) { -it / SLIDE_DIVISOR }
    return enter togetherWith exit
}

/** Pop transition: the reverse of [forwardTransition], sliding back to the right. */
private fun backwardTransition(): ContentTransform {
    val enter = fadeIn(tween(NAV_TRANSITION_MS, easing = FastOutSlowInEasing)) +
        slideInHorizontally(tween(NAV_TRANSITION_MS, easing = FastOutSlowInEasing)) { -it / SLIDE_DIVISOR }
    val exit = fadeOut(tween(NAV_TRANSITION_MS, easing = FastOutSlowInEasing)) +
        slideOutHorizontally(tween(NAV_TRANSITION_MS, easing = FastOutSlowInEasing)) { it / SLIDE_DIVISOR }
    return enter togetherWith exit
}

@Composable
private fun SaldoBottomBar(
    selected: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The labels grow with the phone's text size up to what a quarter of a narrow
    // screen holds, all four alike: past it the longest broke in two under its icon.
    val labelSize = with(LocalDensity.current) {
        MaterialTheme.typography.labelMedium.fontSize.toDp().coerceAtMost(BottomBarLabelMax).toSp()
    }
    NavigationBar(modifier = modifier) {
        TopLevelDestination.entries.forEach { destination ->
            val label = stringResource(destination.labelRes)
            NavigationBarItem(
                selected = selected == destination,
                onClick = { onSelect(destination) },
                icon = {
                    Icon(imageVector = destination.icon, contentDescription = label)
                },
                label = { Text(text = label, fontSize = labelSize, maxLines = 1, softWrap = false) },
            )
        }
    }
}
