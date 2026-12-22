package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.BudgetLevel
import com.callbackdev.saldo.core.domain.model.BudgetProgress
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * A budget threshold newly crossed in the budget's current period, to be
 * notified. [categoryName] is null for the overall budget; [percent] is the
 * floored share of the limit already spent (can exceed 100).
 */
data class BudgetAlert(
    /** Its level is [BudgetLevel.WARNING] or [BudgetLevel.OVER], never UNDER. */
    val progress: BudgetProgress,
    val categoryName: String?,
    val percent: Int,
)

/**
 * One-shot check of every budget against the statistics spend of its current
 * period, deduplicated by the per-budget watermarks: each threshold fires at
 * most once per period (crossing 100% directly advances both, so a jump
 * straight past the limit produces a single OVER alert). The watermark
 * advances even if the caller ends up not posting (e.g. notification
 * permission denied), mirroring the pre-renewal reminders; and it never
 * rolls back when spending drops below a threshold again.
 *
 * A period with nothing spent never alerts, even when the previous one left it
 * no room at all: a notification is about spending, not about a day that comes.
 *
 * Idempotent and cheap, so it is safe to invoke from both the daily worker
 * and the reactive watcher; each budget is evaluated in its own currency.
 */
class CheckBudgetThresholdsUseCase @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    private val getBudgetProgress: GetBudgetProgressUseCase,
    private val clock: Clock,
) {

    suspend operator fun invoke(): List<BudgetAlert> {
        val budgets = budgetRepository.getBudgets()
        if (budgets.isEmpty()) return emptyList()
        return getBudgetProgress(budgets, LocalDate.now(clock)).mapNotNull { alertFor(it) }
    }

    private suspend fun alertFor(progress: BudgetProgress): BudgetAlert? {
        val budget = progress.budget
        val period = progress.period.start
        if (progress.spent.signum() == 0) return null
        val alerted: Boolean = when {
            progress.level == BudgetLevel.OVER && budget.lastNotified100Period.isBefore(period) -> {
                budgetRepository.markNotified100(budget.id, period)
                true
            }

            progress.level == BudgetLevel.WARNING && budget.lastNotified80Period.isBefore(period) -> {
                budgetRepository.markNotified80(budget.id, period)
                true
            }

            else -> false
        }
        if (!alerted) return null
        val spentMinor = MoneyMapper.toMinorUnits(progress.spent, budget.currency)
        val limitMinor = MoneyMapper.toMinorUnits(progress.limit, budget.currency)
        return BudgetAlert(
            progress = progress,
            categoryName = budget.categoryId?.let { categoryRepository.getCategory(it)?.name },
            percent = if (limitMinor > 0) {
                (spentMinor * PERCENT / limitMinor).toInt()
            } else {
                PERCENT.toInt()
            },
        )
    }

    private fun LocalDate?.isBefore(period: LocalDate): Boolean = this == null || this < period

    private companion object {
        const val PERCENT = 100L
    }
}
