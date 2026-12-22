package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.budget.BudgetPeriodCalculator
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetCarryOver
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRunner
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.util.Currency
import javax.inject.Inject

/**
 * Creates the budget of a scope, or changes the one it has, and decides where
 * its carry-over starts from (ADR 59):
 *
 * - switched on, or with a period (or currency) that changed: from the current
 *   period, with nothing carried. A leftover measured on other periods has no
 *   meaning in the new ones;
 * - with a cap that changed: from the current period, keeping what had been
 *   carried into it under the old cap. One that already starts there keeps its
 *   opening as stored: read back it would be cut to the cap being replaced, and
 *   a cap mistyped and then put right would erase an overspend;
 * - otherwise it stays where it was.
 */
class SaveBudgetUseCase @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val getBudgetProgress: GetBudgetProgressUseCase,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
) {

    /** [categoryId] is null for the overall budget. */
    suspend operator fun invoke(
        categoryId: Long?,
        amount: BigDecimal,
        currency: Currency,
        periodRule: BudgetPeriodRule,
        carryOver: Boolean,
    ) = transactionRunner.inTransaction {
        val existing = budgetRepository.getBudgets().firstOrNull { it.categoryId == categoryId }
        budgetRepository.save(
            Budget(
                categoryId = categoryId,
                amount = amount,
                currency = currency,
                periodRule = periodRule,
                carryOver = if (carryOver) carryOverFor(existing, amount, currency, periodRule) else null,
            ),
        )
    }

    private suspend fun carryOverFor(
        existing: Budget?,
        amount: BigDecimal,
        currency: Currency,
        periodRule: BudgetPeriodRule,
    ): BudgetCarryOver {
        val today = LocalDate.now(clock)
        val currentStart = BudgetPeriodCalculator.periodContaining(today, periodRule).start
        val previous = existing?.carryOver
            ?.takeIf { existing.periodRule == periodRule && existing.currency == currency }
            ?: return BudgetCarryOver(since = currentStart)
        if (existing.amount.compareTo(amount) == 0 || previous.since >= currentStart) return previous
        val carried = getBudgetProgress(listOf(existing), today).single().carriedOver
        return BudgetCarryOver(since = currentStart, opening = carried)
    }
}
