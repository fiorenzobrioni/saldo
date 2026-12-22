package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.budget.BudgetProgressCalculator
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetProgress
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategorySpendDayTotal
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.util.Currency
import javax.inject.Inject

/**
 * Joins every budget with the statistics spend of its current period (refunds
 * netted, transfers/adjustments/excluded/pending never counted, like the
 * statistics screens; the dashboard's month card is a cash figure and can
 * legitimately differ). Pending recurring movements are money already
 * committed but not yet confirmed: they stay out of budget progress on
 * purpose and are accounted for by the safe-to-spend figure instead.
 *
 * With conversion off, only the budgets in [Currency] are shown and only that
 * currency's spend counts, the pre-conversion behavior. With conversion on
 * (ADR 40) every budget is shown, whatever its currency (closing review
 * limit 2: a budget no longer vanishes when the primary currency changes),
 * and each budget's spend converts every movement into the budget's own
 * currency at the rate of the movement's day; what cannot be converted stays
 * out, as it always did.
 *
 * The overall budget comes first, then category budgets by descending
 * fraction (the closest to its cap on top), breaking ties by category name so
 * the list stays alphabetical when nothing has been spent yet. The periods are
 * resolved from [clock] when the flow is created: a screen that stays open
 * across midnight asks for a new one.
 */
class ObserveBudgetProgressUseCase @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val clock: Clock,
) {

    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(
        currency: Currency,
        conversion: ConversionState = ConversionState.INACTIVE,
    ): Flow<List<BudgetProgress>> {
        val today = LocalDate.now(clock)
        return budgetRepository.observeBudgets()
            .map { budgets -> budgets.filter { conversion.active || it.currency == currency } }
            .distinctUntilChanged()
            .flatMapLatest { budgets ->
                val start = BudgetProgressCalculator.firstDay(budgets, today)
                    ?: return@flatMapLatest flowOf(emptyList())
                combine(
                    overallSpend(budgets, start, today.plusDays(1)),
                    categorySpend(budgets, start, today.plusDays(1)),
                    categoryRepository.observeCategories(),
                ) { overall, byCategory, categories ->
                    val rates = if (conversion.active) conversion.rates else RateTable.EMPTY
                    val categoryById = categories.associateBy { it.id }
                    val spendByCategory = byCategory.groupBy { it.categoryId }
                    sorted(
                        budgets.mapNotNull { budget ->
                            BudgetProgressCalculator
                                .progressOf(budget, today, overall, spendByCategory, rates)
                                .withCategory(categoryById)
                        },
                    )
                }
            }
    }

    private fun overallSpend(budgets: List<Budget>, start: LocalDate, end: LocalDate): Flow<List<SpendDayTotal>> =
        if (budgets.any { it.isOverall }) {
            transactionRepository.observeSpendByCurrencyDay(start, end)
        } else {
            flowOf(emptyList())
        }

    private fun categorySpend(
        budgets: List<Budget>,
        start: LocalDate,
        end: LocalDate,
    ): Flow<List<CategorySpendDayTotal>> =
        if (budgets.any { !it.isOverall }) {
            transactionRepository.observeCategorySpendByCurrencyDay(start, end)
        } else {
            flowOf(emptyList())
        }

    /**
     * Null when the category is gone: deleting it cascades its budget away, and
     * the two flows can emit out of step for a moment.
     */
    private fun BudgetProgress.withCategory(categoryById: Map<Long, Category>): BudgetProgress? {
        val categoryId = budget.categoryId ?: return this
        return categoryById[categoryId]?.let { copy(category = it) }
    }

    /**
     * Category budgets: closest to the cap first. When fractions tie (every
     * budget sits at zero when its period starts) fall back to the category
     * name, so the list reads alphabetically instead of by id.
     */
    private fun sorted(progresses: List<BudgetProgress>): List<BudgetProgress> {
        val categoryOrder = compareByDescending<BudgetProgress> { it.fraction }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.category?.name.orEmpty() }
            .thenBy { it.budget.id }
        return progresses.filter { it.budget.isOverall } +
            progresses.filterNot { it.budget.isOverall }.sortedWith(categoryOrder)
    }
}
