package com.callbackdev.saldo.feature.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.callbackdev.saldo.core.common.coroutines.suspendRunCatching
import com.callbackdev.saldo.core.common.money.MoneyInput
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.designsystem.component.FormDraft
import com.callbackdev.saldo.core.domain.budget.BudgetPeriodCalculator
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.fallbackCurrency
import com.callbackdev.saldo.core.domain.model.primaryCurrency
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.undo.UndoDeleteCoordinator
import com.callbackdev.saldo.core.domain.undo.UndoableDelete
import com.callbackdev.saldo.core.domain.usecase.SaveBudgetUseCase
import com.callbackdev.saldo.navigation.BudgetEditorRoute
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.Clock
import java.time.LocalDate
import java.util.Currency

/** What a budget caps: all the spending or a single expense category. */
sealed interface BudgetScope {
    data object Overall : BudgetScope
    data class ForCategory(val category: Category) : BudgetScope
}

/** Immutable UI state of the budget editor form. */
data class BudgetEditorUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    /** Budgets are always in the primary currency (ADR 18). */
    val currency: Currency = fallbackCurrency,
    val scope: BudgetScope? = null,
    /** Scopes still available in create mode (existing budgets are excluded). */
    val scopeOptions: List<BudgetScope> = emptyList(),
    val amountInput: String = "",
    val periodRule: BudgetPeriodRule = BudgetPeriodRule(),
    val carryOver: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    /** The rule a running carry-over was measured with; null when there is none to lose. */
    val carriedPeriodRule: BudgetPeriodRule? = null,
    /** Set on a failed save attempt to surface field errors. */
    val showValidation: Boolean = false,
) {
    val isScopeValid: Boolean get() = scope != null

    /** The period in progress under [periodRule]: the preview of the choice. */
    val currentPeriod: BudgetPeriod get() = BudgetPeriodCalculator.periodContaining(today, periodRule)

    /** True when saving throws away what had been carried so far (ADR 59). */
    val restartsCarryOver: Boolean
        get() = carryOver && carriedPeriodRule != null && carriedPeriodRule != periodRule
    val isAmountValid: Boolean get() = (MoneyInput.parse(amountInput)?.signum() ?: 0) > 0
}

/** One-shot events consumed by the editor screen. */
sealed interface BudgetEditorEvent {
    data object Saved : BudgetEditorEvent
    data object Deleted : BudgetEditorEvent

    /** The budget to edit no longer exists: leave the screen. */
    data object BudgetMissing : BudgetEditorEvent

    /** A write failed: stay on the screen and let the user retry. */
    data object WriteFailed : BudgetEditorEvent
}

/**
 * Reads straight from [BudgetRepository]; the write goes through
 * [SaveBudgetUseCase], which decides where a carry-over starts from (ADR 59). In
 * create mode the scope picker offers the overall budget (when not set yet)
 * and every expense-capable category without a budget; in edit mode the scope
 * is fixed, which preserves the row id; the period, the amount and the
 * carry-over can change.
 */
@HiltViewModel(assistedFactory = BudgetEditorViewModel.Factory::class)
@Suppress("TooManyFunctions") // An editor naturally has one handler per field plus the delete flow.
class BudgetEditorViewModel @AssistedInject constructor(
    @Assisted private val route: BudgetEditorRoute,
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    private val accountRepository: AccountRepository,
    private val userPreferences: UserPreferencesRepository,
    private val undoCoordinator: UndoDeleteCoordinator,
    private val saveBudget: SaveBudgetUseCase,
    private val clock: Clock,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(route: BudgetEditorRoute): BudgetEditorViewModel
    }

    private val _uiState = MutableStateFlow(BudgetEditorUiState(today = LocalDate.now(clock)))
    val uiState: StateFlow<BudgetEditorUiState> = _uiState.asStateFlow()

    private val _events = Channel<BudgetEditorEvent>(Channel.BUFFERED)
    val events: Flow<BudgetEditorEvent> = _events.receiveAsFlow()

    /** Snapshot of the editable fields captured when the form became ready. */
    private val baseline = MutableStateFlow<FormSnapshot?>(null)

    /** True once the user changed a field away from its initial value. */
    val hasUnsavedChanges: StateFlow<Boolean> = combine(_uiState, baseline) { state, base ->
        base != null && base != state.snapshot()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    /** The unsaved edits, kept across the death of the process. */
    val draft = FormDraft.of(
        serializer = BudgetDraft.serializer(),
        current = { _uiState.value.toDraft() },
        isEdited = { _uiState.value.snapshot() != baseline.value },
        read = ::applyDraft,
    )

    /** The persisted budget being edited; null in create mode. */
    private var existing: Budget? = null

    /** Guards against a double-tap on save creating two budgets; reset on failure. */
    private var isSaving = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val accounts = accountRepository.observeAccountsWithBalance().first()
        val override = userPreferences.primaryCurrencyOverride.first()
        val currency = primaryCurrency(accounts, override)
        val budgets = budgetRepository.getBudgets()
        val budgetId = route.budgetId
        if (budgetId == null) {
            loadCreateMode(currency, budgets)
        } else {
            loadEditMode(currency, budgets, budgetId)
        }
    }

    private suspend fun loadCreateMode(currency: Currency, budgets: List<Budget>) {
        val cappedCategoryIds = budgets.mapNotNull { it.categoryId }.toSet()
        val options = buildList {
            if (budgets.none { it.isOverall }) add(BudgetScope.Overall)
            categoryRepository.observeCategories().first()
                .filter { it.type != CategoryType.INCOME && it.id !in cappedCategoryIds }
                .forEach { add(BudgetScope.ForCategory(it)) }
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                isNew = true,
                currency = currency,
                scope = options.firstOrNull(),
                scopeOptions = options,
            )
        }
        captureBaseline()
    }

    private suspend fun loadEditMode(currency: Currency, budgets: List<Budget>, budgetId: Long) {
        val budget = budgets.firstOrNull { it.id == budgetId }
        val scope = budget?.let { scopeOf(it) }
        if (budget == null || scope == null) {
            _events.send(BudgetEditorEvent.BudgetMissing)
            return
        }
        existing = budget
        _uiState.update {
            it.copy(
                isLoading = false,
                isNew = false,
                // Editing keeps the budget's own currency, even when it is no
                // longer the primary one: amounts must not silently change unit.
                currency = budget.currency,
                scope = scope,
                amountInput = budget.amount.stripTrailingZeros().toPlainString(),
                periodRule = budget.periodRule,
                carryOver = budget.carryOver != null,
                carriedPeriodRule = budget.periodRule.takeIf { budget.carryOver != null },
            )
        }
        captureBaseline()
    }

    /** Resolves the edited budget's scope; null when its category vanished. */
    private suspend fun scopeOf(budget: Budget): BudgetScope? = when (val categoryId = budget.categoryId) {
        null -> BudgetScope.Overall
        else -> categoryRepository.getCategory(categoryId)?.let { BudgetScope.ForCategory(it) }
    }

    fun onScopeSelected(scope: BudgetScope) {
        if (!_uiState.value.isNew) return
        _uiState.update { it.copy(scope = scope) }
    }

    fun onAmountChanged(raw: String) {
        _uiState.update {
            it.copy(
                amountInput = MoneyInput.sanitize(
                    raw,
                    MoneyMapper.fractionDigits(it.currency),
                    allowNegative = false,
                ),
            )
        }
    }

    /**
     * A new type starts where it usually does: a week on the day the app's weeks
     * start, a month on the 1st, a year in January. Going back to the type the
     * budget has gives back its own start.
     */
    fun onPeriodTypeSelected(type: BudgetPeriodType) {
        if (_uiState.value.periodRule.type == type) return
        viewModelScope.launch {
            val rule = existing?.periodRule?.takeIf { it.type == type }
                ?: when (type) {
                    BudgetPeriodType.WEEK -> BudgetPeriodRule(type, userPreferences.firstDayOfWeek.first().value)
                    BudgetPeriodType.MONTH, BudgetPeriodType.YEAR -> BudgetPeriodRule(type)
                }
            _uiState.update { it.copy(periodRule = rule) }
        }
    }

    fun onPeriodAnchorSelected(anchor: Int) {
        _uiState.update { it.copy(periodRule = it.periodRule.copy(anchor = anchor)) }
    }

    fun onCarryOverChanged(enabled: Boolean) {
        _uiState.update { it.copy(carryOver = enabled) }
    }

    fun save() {
        val state = _uiState.value
        if (state.isLoading || isSaving) return
        val amount = MoneyInput.parse(state.amountInput)
        val scope = state.scope
        if (scope == null || amount == null || amount.signum() <= 0) {
            _uiState.update { it.copy(showValidation = true) }
            return
        }
        isSaving = true
        viewModelScope.launch {
            val result = suspendRunCatching {
                saveBudget(
                    categoryId = (scope as? BudgetScope.ForCategory)?.category?.id,
                    amount = amount,
                    currency = state.currency,
                    periodRule = state.periodRule,
                    carryOver = state.carryOver,
                )
            }
            // After a success it stays: the editor is closing, and a second tap
            // on its way out must not write again.
            if (result.isFailure) isSaving = false
            _events.send(
                if (result.isSuccess) BudgetEditorEvent.Saved else BudgetEditorEvent.WriteFailed,
            )
        }
    }

    /**
     * Deletes immediately (no confirmation dialog: undo is offered instead by
     * the app-level snackbar; restoring a budget rebuilds it entirely, only
     * the notification watermarks restart).
     */
    fun delete() {
        val budget = existing ?: return
        if (isSaving) return
        isSaving = true
        viewModelScope.launch {
            suspendRunCatching { budgetRepository.deleteBudget(budget.id) }
                .onSuccess {
                    undoCoordinator.publish(UndoableDelete.Budget(budget))
                    _events.send(BudgetEditorEvent.Deleted)
                }
                .onFailure {
                    isSaving = false
                    _events.send(BudgetEditorEvent.WriteFailed)
                }
        }
    }

    /** Records the current form as the baseline to detect later edits against. */
    private fun captureBaseline() {
        baseline.value = _uiState.value.snapshot()
        draft.onFormReady()
    }

    /** The editable fields as a draft holds them: the scope by its category, null for the overall budget. */
    @Serializable
    private data class BudgetDraft(
        val categoryId: Long?,
        val amountInput: String,
        val periodType: BudgetPeriodType,
        val periodAnchor: Int,
        val carryOver: Boolean,
    )

    private fun BudgetEditorUiState.toDraft() = BudgetDraft(
        categoryId = (scope as? BudgetScope.ForCategory)?.category?.id,
        amountInput = amountInput,
        periodType = periodRule.type,
        periodAnchor = periodRule.anchor,
        carryOver = carryOver,
    )

    private fun applyDraft(edits: BudgetDraft) = _uiState.update { state ->
        state.copy(
            // A scope that got its budget meanwhile is not offered anymore.
            scope = state.scopeOptions.firstOrNull { option ->
                (option as? BudgetScope.ForCategory)?.category?.id == edits.categoryId
            } ?: state.scope,
            amountInput = edits.amountInput,
            periodRule = BudgetPeriodRule(edits.periodType, edits.periodAnchor),
            carryOver = edits.carryOver,
        )
    }

    /** The user-editable fields whose change counts as an unsaved edit. */
    private data class FormSnapshot(
        val scope: BudgetScope?,
        val amountInput: String,
        val periodRule: BudgetPeriodRule,
        val carryOver: Boolean,
    )

    private fun BudgetEditorUiState.snapshot() = FormSnapshot(
        scope = scope,
        amountInput = amountInput,
        periodRule = periodRule,
        carryOver = carryOver,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
