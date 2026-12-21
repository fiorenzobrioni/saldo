package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.budget.BudgetProgressCalculator
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetProgress
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.ExchangeRateRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

/**
 * One-shot twin of [ObserveBudgetProgressUseCase], for the work that runs off
 * the UI: where each of the given budgets stands on a day, each in its own
 * currency and without its category. With conversion on (ADR 40) every movement
 * enters at the rate of its own day, exactly like the budget cards.
 */
class GetBudgetProgressUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val userPreferences: UserPreferencesRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
) {

    suspend operator fun invoke(budgets: List<Budget>, today: LocalDate): List<BudgetProgress> {
        val start = BudgetProgressCalculator.firstDay(budgets, today) ?: return emptyList()
        val end = today.plusDays(1)
        val rates = if (userPreferences.currencyConversionEnabled.first()) {
            exchangeRateRepository.observeRateTable().first()
        } else {
            RateTable.EMPTY
        }
        val overall = if (budgets.any { it.isOverall }) {
            transactionRepository.getSpendByCurrencyDay(start, end)
        } else {
            emptyList()
        }
        val byCategory = if (budgets.any { !it.isOverall }) {
            transactionRepository.getCategorySpendByCurrencyDay(start, end).groupBy { it.categoryId }
        } else {
            emptyMap()
        }
        return budgets.map { BudgetProgressCalculator.progressOf(it, today, overall, byCategory, rates) }
    }
}
