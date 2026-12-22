package com.callbackdev.saldo.core.domain.repository

import com.callbackdev.saldo.core.domain.model.Budget
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Read/write access to budgets (one overall, plus per-category caps). */
interface BudgetRepository {

    /** Every budget, overall first, then category budgets in creation order. */
    fun observeBudgets(): Flow<List<Budget>>

    /** One-shot read for the threshold check (which runs off the UI). */
    suspend fun getBudgets(): List<Budget>

    suspend fun getBudget(id: Long): Budget?

    /**
     * Creates or replaces the budget of [budget]'s scope (the overall one, or its
     * category's), whatever its id. Runs transactionally: SQLite's unique index
     * cannot enforce a single NULL-category row, so this upsert is the only write
     * path for the overall budget. The notification watermarks are the
     * repository's own business: kept on a replace, unless the period changed.
     */
    suspend fun save(budget: Budget)

    suspend fun deleteBudget(id: Long)

    /** Advances the 80% notification watermark to the period starting on [periodStart]. */
    suspend fun markNotified80(id: Long, periodStart: LocalDate)

    /** Advances both watermarks (crossing 100% implies 80%). */
    suspend fun markNotified100(id: Long, periodStart: LocalDate)
}
