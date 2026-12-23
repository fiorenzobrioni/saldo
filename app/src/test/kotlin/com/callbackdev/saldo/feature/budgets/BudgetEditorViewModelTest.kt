package com.callbackdev.saldo.feature.budgets

import app.cash.turbine.test
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetCarryOver
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.undo.UndoDeleteCoordinator
import com.callbackdev.saldo.core.domain.undo.UndoableDelete
import com.callbackdev.saldo.core.domain.usecase.SaveBudgetUseCase
import com.callbackdev.saldo.navigation.BudgetEditorRoute
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.math.BigDecimal
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Currency

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class BudgetEditorViewModelTest {

    private val eur = Currency.getInstance("EUR")

    private val budgetRepository = mockk<BudgetRepository>(relaxUnitFun = true)
    private val categoryRepository = mockk<CategoryRepository>()
    private val accountRepository = mockk<AccountRepository>()
    private val userPreferences = mockk<UserPreferencesRepository>(relaxUnitFun = true)
    private val undoCoordinator = UndoDeleteCoordinator()
    private val saveBudget = mockk<SaveBudgetUseCase>(relaxUnitFun = true)

    /** Sunday July 12th 2026. */
    private val clock = Clock.fixed(Instant.parse("2026-07-12T09:00:00Z"), ZoneId.of("Europe/Rome"))

    private val groceries = Category(
        id = 10L,
        name = "Groceries",
        type = CategoryType.EXPENSE,
        color = 0x66BB6A,
        icon = "shopping_cart",
    )
    private val salary = Category(
        id = 20L,
        name = "Salary",
        type = CategoryType.INCOME,
        color = 0x43A047,
        icon = "payments",
    )

    private fun viewModel(
        route: BudgetEditorRoute = BudgetEditorRoute(),
        budgets: List<Budget> = emptyList(),
        categories: List<Category> = listOf(groceries, salary),
    ): BudgetEditorViewModel {
        every { accountRepository.observeAccountsWithBalance() } returns flowOf(emptyList())
        every { userPreferences.primaryCurrencyOverride } returns flowOf(eur)
        every { userPreferences.firstDayOfWeek } returns flowOf(DayOfWeek.SUNDAY)
        coEvery { budgetRepository.getBudgets() } returns budgets
        every { categoryRepository.observeCategories() } returns flowOf(categories)
        return BudgetEditorViewModel(
            route = route,
            budgetRepository = budgetRepository,
            categoryRepository = categoryRepository,
            accountRepository = accountRepository,
            userPreferences = userPreferences,
            undoCoordinator = undoCoordinator,
            saveBudget = saveBudget,
            clock = clock,
        )
    }

    /** Keeps [BudgetEditorViewModel.uiState] hot for the whole test. */
    private fun TestScope.collectState(viewModel: BudgetEditorViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
    }

    @Test
    fun `create mode offers the overall scope plus every uncapped expense category`() = runTest {
        val viewModel = viewModel()
        collectState(viewModel)

        val state = viewModel.uiState.value
        assertTrue(state.isNew)
        assertEquals(
            listOf<BudgetScope>(BudgetScope.Overall, BudgetScope.ForCategory(groceries)),
            state.scopeOptions,
        )
        assertEquals(BudgetScope.Overall, state.scope)
    }

    @Test
    fun `a new editor takes up the draft of the one that died`() = runTest {
        val died = viewModel()
        died.onScopeSelected(BudgetScope.ForCategory(groceries))
        died.onAmountChanged("150")
        died.onPeriodAnchorSelected(27)
        died.onCarryOverChanged(true)
        val written = died.uiState.value

        val editor = viewModel()
        editor.draft.restore(checkNotNull(died.draft.save()))
        assertEquals(written, editor.uiState.value)
    }

    @Test
    fun `saving a category budget names its category`() = runTest {
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.onScopeSelected(BudgetScope.ForCategory(groceries))
        viewModel.onAmountChanged("150")
        viewModel.save()
        // A second tap while the editor is closing.
        viewModel.save()
        coVerify(exactly = 1) { saveBudget(any(), any(), any(), any(), any()) }

        coVerify { saveBudget(groceries.id, BigDecimal("150"), eur, BudgetPeriodRule(), carryOver = false) }
        viewModel.events.test {
            assertEquals(BudgetEditorEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saving without a valid amount surfaces validation and persists nothing`() = runTest {
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.save()

        assertTrue(viewModel.uiState.value.showValidation)
        assertFalse(viewModel.uiState.value.isAmountValid)
        coVerify(exactly = 0) { saveBudget(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `edit mode loads the budget and keeps its own currency`() = runTest {
        val usd = Currency.getInstance("USD")
        val budget = Budget(id = 3L, categoryId = groceries.id, amount = BigDecimal("99.00"), currency = usd)
        coEvery { categoryRepository.getCategory(groceries.id) } returns groceries
        val viewModel = viewModel(route = BudgetEditorRoute(3L), budgets = listOf(budget))
        collectState(viewModel)

        val state = viewModel.uiState.value
        assertFalse(state.isNew)
        assertEquals(usd, state.currency)
        assertEquals(BudgetScope.ForCategory(groceries), state.scope)
        assertEquals("99", state.amountInput)
    }

    @Test
    fun `deleting hands the budget to the undo coordinator and emits the event`() = runTest {
        val budget = Budget(id = 3L, categoryId = null, amount = BigDecimal("800.00"), currency = eur)
        val viewModel = viewModel(route = BudgetEditorRoute(3L), budgets = listOf(budget))
        collectState(viewModel)

        viewModel.delete()

        coVerify { budgetRepository.deleteBudget(3L) }
        undoCoordinator.events.test {
            assertEquals(UndoableDelete.Budget(budget), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.events.test {
            assertEquals(BudgetEditorEvent.Deleted, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the period chosen is previewed, counts as an edit and is saved`() = runTest {
        val viewModel = viewModel()
        collectState(viewModel)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.hasUnsavedChanges.collect {} }
        assertFalse(viewModel.hasUnsavedChanges.value)

        viewModel.onAmountChanged("500")
        viewModel.onPeriodAnchorSelected(27)
        viewModel.onCarryOverChanged(true)

        assertEquals(LocalDate.of(2026, 6, 27), viewModel.uiState.value.currentPeriod.start)
        assertTrue(viewModel.hasUnsavedChanges.value)
        assertFalse(viewModel.uiState.value.restartsCarryOver)
        viewModel.save()
        coVerify {
            saveBudget(null, BigDecimal("500"), eur, BudgetPeriodRule(BudgetPeriodType.MONTH, 27), carryOver = true)
        }
    }

    @Test
    fun `a week starts on the day the app's weeks start`() = runTest {
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.onPeriodTypeSelected(BudgetPeriodType.WEEK)

        assertEquals(BudgetPeriodRule(BudgetPeriodType.WEEK, 7), viewModel.uiState.value.periodRule)
    }

    @Test
    fun `changing the period of a budget that carries over warns, and going back does not`() = runTest {
        val rule = BudgetPeriodRule(BudgetPeriodType.MONTH, 27)
        val budget = Budget(
            id = 3L,
            categoryId = null,
            amount = BigDecimal("800.00"),
            currency = eur,
            periodRule = rule,
            carryOver = BudgetCarryOver(since = LocalDate.of(2026, 5, 27)),
        )
        val viewModel = viewModel(route = BudgetEditorRoute(3L), budgets = listOf(budget))
        collectState(viewModel)
        assertTrue(viewModel.uiState.value.carryOver)

        viewModel.onPeriodTypeSelected(BudgetPeriodType.YEAR)
        assertTrue(viewModel.uiState.value.restartsCarryOver)

        viewModel.onPeriodTypeSelected(BudgetPeriodType.MONTH)
        assertEquals(rule, viewModel.uiState.value.periodRule)
        assertFalse(viewModel.uiState.value.restartsCarryOver)
    }
}
