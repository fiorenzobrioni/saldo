package com.callbackdev.saldo.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.callbackdev.saldo.core.common.coroutines.suspendRunCatching
import com.callbackdev.saldo.core.designsystem.component.FormDraft
import com.callbackdev.saldo.core.designsystem.visuals.CategoryVisuals
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.navigation.CategoryEditorRoute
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

/** Immutable UI state of the category editor form. */
data class CategoryEditorUiState(
    val isLoading: Boolean,
    val isNew: Boolean = true,
    val name: String = "",
    val type: CategoryType = CategoryType.EXPENSE,
    val color: Int = CategoryVisuals.defaultColor,
    val icon: String = CategoryVisuals.defaultIconKey,
    /** Set on a failed save attempt to surface the name error. */
    val showValidation: Boolean = false,
    val deleteDialog: CategoryDeleteDialog? = null,
    /** True when deleting also removes the category's monthly budget (CASCADE). */
    val deleteAlsoRemovesBudget: Boolean = false,
) {
    val isNameValid: Boolean get() = name.isNotBlank()
}

/** Confirmation flows for deleting the category being edited. */
sealed interface CategoryDeleteDialog {

    /** The category labels no movement and no recurring rule: a plain confirmation is enough. */
    data object Confirm : CategoryDeleteDialog

    /**
     * The category labels [movementCount] movements and [ruleCount] recurring
     * rules but no other compatible category exists: they will be left
     * uncategorized.
     */
    data class ConfirmUncategorize(val movementCount: Int, val ruleCount: Int = 0) : CategoryDeleteDialog

    /**
     * The category labels [movementCount] movements and [ruleCount] recurring
     * rules: they must be reassigned to one of [candidates] (defaulting to
     * [selectedTargetId]) before deletion.
     */
    data class Reassign(
        val movementCount: Int,
        val candidates: List<Category>,
        val selectedTargetId: Long,
        val ruleCount: Int = 0,
    ) : CategoryDeleteDialog
}

/** One-shot events consumed by the editor screen. */
sealed interface CategoryEditorEvent {
    data object Saved : CategoryEditorEvent

    data object Deleted : CategoryEditorEvent

    /** The category to edit no longer exists: leave the screen. */
    data object CategoryMissing : CategoryEditorEvent

    /** A write failed: stay on the screen and let the user retry. */
    data object WriteFailed : CategoryEditorEvent
}

@HiltViewModel(assistedFactory = CategoryEditorViewModel.Factory::class)
@Suppress("TooManyFunctions")
class CategoryEditorViewModel @AssistedInject constructor(
    @Assisted private val route: CategoryEditorRoute,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(route: CategoryEditorRoute): CategoryEditorViewModel
    }

    private val _uiState = MutableStateFlow(
        CategoryEditorUiState(
            isLoading = route.categoryId != null,
            isNew = route.categoryId == null,
            type = route.initialType(),
        ),
    )
    val uiState: StateFlow<CategoryEditorUiState> = _uiState.asStateFlow()

    private val _events = Channel<CategoryEditorEvent>(Channel.BUFFERED)
    val events: Flow<CategoryEditorEvent> = _events.receiveAsFlow()

    /** Snapshot of the editable fields captured when the form became ready. */
    private val baseline = MutableStateFlow<FormSnapshot?>(null)

    /** True once the user changed a field away from its initial value. */
    val hasUnsavedChanges: StateFlow<Boolean> = combine(_uiState, baseline) { state, base ->
        base != null && base != state.snapshot()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    /** The unsaved edits, kept across the death of the process. */
    val draft = FormDraft.of(
        serializer = FormSnapshot.serializer(),
        current = { _uiState.value.snapshot() },
        isEdited = { _uiState.value.snapshot() != baseline.value },
        read = ::applyDraft,
    )

    /** Guards against a double-tap on save creating two categories; reset on failure. */
    private var isSaving = false

    /** The persisted category being edited; null in create mode. */
    private var existing: Category? = null

    init {
        val categoryId = route.categoryId
        if (categoryId == null) captureBaseline() else loadCategory(categoryId)
    }

    private fun loadCategory(categoryId: Long) {
        viewModelScope.launch {
            val category = categoryRepository.getCategory(categoryId)
            if (category == null) {
                _events.send(CategoryEditorEvent.CategoryMissing)
                return@launch
            }
            existing = category
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isNew = false,
                    name = category.name,
                    type = category.type,
                    color = category.color,
                    icon = category.icon,
                )
            }
            captureBaseline()
        }
    }

    fun onNameChanged(name: String) {
        _uiState.update { it.copy(name = name) }
    }

    fun onTypeChanged(type: CategoryType) {
        _uiState.update { it.copy(type = type) }
    }

    fun onColorSelected(color: Int) {
        _uiState.update { it.copy(color = color) }
    }

    fun onIconSelected(icon: String) {
        _uiState.update { it.copy(icon = icon) }
    }

    fun save() {
        val state = _uiState.value
        if (state.isLoading || isSaving) return
        if (!state.isNameValid) {
            _uiState.update { it.copy(showValidation = true) }
            return
        }
        val base = existing
        isSaving = true
        viewModelScope.launch {
            val result = suspendRunCatching {
                val category = Category(
                    id = base?.id ?: 0L,
                    name = state.name.trim(),
                    type = state.type,
                    color = state.color,
                    icon = state.icon,
                    // Each tab keeps its own position. A category keeps its slot
                    // while it stays in a tab, and appends to the end of a tab it
                    // newly enters (a fresh category, or a type change that adds it
                    // to a tab it wasn't in before).
                    sortOrder = sortPositionFor(
                        CategoryType.EXPENSE,
                        keptWhen = base?.type?.usableForExpenses == true,
                        current = base?.sortOrder,
                        isUsable = state.type.usableForExpenses,
                    ),
                    sortOrderIncome = sortPositionFor(
                        CategoryType.INCOME,
                        keptWhen = base?.type?.usableForIncomes == true,
                        current = base?.sortOrderIncome,
                        isUsable = state.type.usableForIncomes,
                    ),
                    isDefault = base?.isDefault ?: false,
                )
                categoryRepository.upsert(category)
            }
            // After a success it stays: the editor is closing, and a second tap
            // on its way out must not write again.
            if (result.isFailure) isSaving = false
            _events.send(
                if (result.isSuccess) CategoryEditorEvent.Saved else CategoryEditorEvent.WriteFailed,
            )
        }
    }

    /**
     * The position to store for one tab's sort key. A category keeps [current]
     * while it stays usable in the tab; it appends to the tab's end when it
     * newly enters it (a brand-new category, or a type change that adds it to a
     * tab it wasn't in before). When it is not usable in the tab the stored
     * value is inert, so the previous one is preserved.
     */
    private suspend fun sortPositionFor(
        type: CategoryType,
        keptWhen: Boolean,
        current: Int?,
        isUsable: Boolean,
    ): Int = when {
        isUsable && keptWhen -> current ?: categoryRepository.nextSortOrder(type)
        isUsable -> categoryRepository.nextSortOrder(type)
        else -> current ?: 0
    }

    /** Opens the appropriate deletion flow for the category being edited. */
    fun requestDelete() {
        val category = existing ?: return
        viewModelScope.launch {
            val count = transactionRepository.countForCategory(category.id)
            // A rule with no movement yet still files its future ones here:
            // deleting without a word would leave them all uncategorized.
            val rules = recurringRuleRepository.observeRules().first().filter { it.categoryId == category.id }
            // The category's budget goes away with it (CASCADE): say so upfront.
            val hasBudget = budgetRepository.getBudgets().any { it.categoryId == category.id }
            val dialog = when {
                count == 0 && rules.isEmpty() -> CategoryDeleteDialog.Confirm
                else -> {
                    val candidates = reassignCandidates(category, rules)
                    if (candidates.isEmpty()) {
                        CategoryDeleteDialog.ConfirmUncategorize(count, rules.size)
                    } else {
                        CategoryDeleteDialog.Reassign(
                            movementCount = count,
                            candidates = candidates,
                            selectedTargetId = defaultTarget(candidates).id,
                            ruleCount = rules.size,
                        )
                    }
                }
            }
            _uiState.update { it.copy(deleteDialog = dialog, deleteAlsoRemovesBudget = hasBudget) }
        }
    }

    fun onReassignTargetSelected(targetId: Long) {
        _uiState.update { state ->
            val dialog = state.deleteDialog as? CategoryDeleteDialog.Reassign ?: return@update state
            state.copy(deleteDialog = dialog.copy(selectedTargetId = targetId))
        }
    }

    fun confirmDelete() {
        val category = existing ?: return
        val dialog = _uiState.value.deleteDialog ?: return
        _uiState.update { it.copy(deleteDialog = null) }
        viewModelScope.launch {
            val result = suspendRunCatching {
                when (dialog) {
                    is CategoryDeleteDialog.Reassign ->
                        categoryRepository.deleteWithReassignment(category, dialog.selectedTargetId)

                    is CategoryDeleteDialog.Confirm,
                    is CategoryDeleteDialog.ConfirmUncategorize,
                    -> categoryRepository.delete(category)
                }
            }
            _events.send(
                if (result.isSuccess) CategoryEditorEvent.Deleted else CategoryEditorEvent.WriteFailed,
            )
        }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(deleteDialog = null) }
    }

    /**
     * Categories that can absorb [category]'s movements (not itself, and usable
     * for every type of movement and of [rules] actually filed under it).
     *
     * The filter keys off the movements, not off the category's declared type:
     * an "either" category may in practice label only expenses, and offering
     * only the other "either" categories would needlessly send its history to
     * the uncategorized bucket. It also blocks the opposite mistake, moving
     * expenses into an income-only category, which would then have them count
     * against that category's budget and ring slice.
     */
    private suspend fun reassignCandidates(category: Category, rules: List<RecurringRule>): List<Category> {
        val types = transactionRepository.transactionTypesForCategory(category.id) + rules.map { it.type }
        val needsExpenses = TransactionType.EXPENSE in types
        val needsIncomes = TransactionType.INCOME in types
        return categoryRepository.observeCategories().first().filter { candidate ->
            candidate.id != category.id &&
                (!needsExpenses || candidate.type.usableForExpenses) &&
                (!needsIncomes || candidate.type.usableForIncomes)
        }
    }

    /** Prefers the seeded "Other" bucket, otherwise the first candidate. */
    private fun defaultTarget(candidates: List<Category>): Category =
        candidates.firstOrNull { it.isDefault && it.icon == CategoryVisuals.defaultIconKey }
            ?: candidates.first()

    private fun CategoryEditorRoute.initialType(): CategoryType =
        initialTypeName
            ?.let { runCatching { CategoryType.valueOf(it) }.getOrNull() }
            ?: CategoryType.EXPENSE

    /** Records the current form as the baseline to detect later edits against. */
    private fun captureBaseline() {
        baseline.value = _uiState.value.snapshot()
        draft.onFormReady()
    }

    private fun applyDraft(edits: FormSnapshot) = _uiState.update {
        it.copy(name = edits.name, type = edits.type, color = edits.color, icon = edits.icon)
    }

    /** The user-editable fields: a change to any is an unsaved edit, and all of them are the draft. */
    @Serializable
    private data class FormSnapshot(
        val name: String,
        val type: CategoryType,
        val color: Int,
        val icon: String,
    )

    private fun CategoryEditorUiState.snapshot() = FormSnapshot(
        name = name,
        type = type,
        color = color,
        icon = icon,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
