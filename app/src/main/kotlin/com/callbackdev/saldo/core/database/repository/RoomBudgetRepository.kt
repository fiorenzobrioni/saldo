package com.callbackdev.saldo.core.database.repository

import com.callbackdev.saldo.core.database.dao.BudgetDao
import com.callbackdev.saldo.core.database.mapper.toDomain
import com.callbackdev.saldo.core.database.mapper.toEntity
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRunner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class RoomBudgetRepository @Inject constructor(
    private val budgetDao: BudgetDao,
    private val transactionRunner: TransactionRunner,
) : BudgetRepository {

    override fun observeBudgets(): Flow<List<Budget>> =
        budgetDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getBudgets(): List<Budget> =
        budgetDao.getAll().map { it.toDomain() }

    override suspend fun getBudget(id: Long): Budget? =
        budgetDao.getById(id)?.toDomain()

    /**
     * Select-then-write inside a transaction: the unique index protects
     * category budgets, while the overall budget (NULL category, which the
     * index cannot constrain) stays unique because this is its only write path.
     * Replacing the amount preserves the row id and both notification
     * watermarks: re-editing a budget mid-period must not re-arm its alerts. A
     * new period does, because it measures something else.
     */
    override suspend fun save(budget: Budget) {
        transactionRunner.inTransaction {
            val categoryId = budget.categoryId
            val existing =
                if (categoryId == null) budgetDao.getOverall() else budgetDao.getByCategoryId(categoryId)
            val row = budget.toEntity()
            if (existing == null) {
                budgetDao.insert(row.copy(id = 0L, lastNotified80EpochDay = null, lastNotified100EpochDay = null))
            } else {
                val samePeriod =
                    existing.periodType == row.periodType && existing.periodAnchor == row.periodAnchor
                budgetDao.update(
                    row.copy(
                        id = existing.id,
                        lastNotified80EpochDay = existing.lastNotified80EpochDay.takeIf { samePeriod },
                        lastNotified100EpochDay = existing.lastNotified100EpochDay.takeIf { samePeriod },
                    ),
                )
            }
        }
    }

    override suspend fun deleteBudget(id: Long) = budgetDao.deleteById(id)

    override suspend fun markNotified80(id: Long, periodStart: LocalDate) =
        budgetDao.markNotified80(id, periodStart.toEpochDay())

    override suspend fun markNotified100(id: Long, periodStart: LocalDate) =
        budgetDao.markNotified100(id, periodStart.toEpochDay())
}
