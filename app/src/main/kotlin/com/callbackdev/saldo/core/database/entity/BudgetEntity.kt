package com.callbackdev.saldo.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType

/**
 * Room row for a budget. A row with a null [categoryId] is the overall budget;
 * rows with a category id cap a single expense category. The unique index keeps
 * one budget per category; SQLite treats NULLs as distinct, so the
 * single-overall-budget rule is enforced by the repository (every overall write
 * goes through one transactional upsert).
 *
 * [amountMinor] is the limit of one period as a positive magnitude, and
 * [periodType] with [periodAnchor] say when a period starts
 * ([com.callbackdev.saldo.core.domain.model.BudgetPeriodRule]).
 * [carryOverSinceEpochDay] is null when nothing is carried over; the amount
 * carried is computed, never stored, from [carryOverOpeningMinor] on (ADR 59).
 *
 * The two watermarks record the first day of the last period each threshold
 * notification was posted for, so every threshold fires at most once per period
 * per budget (same pattern as [RecurringRuleEntity.lastReminderEpochDay]).
 */
@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("categoryId", unique = true)],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val categoryId: Long?,
    val amountMinor: Long,
    val currency: String,
    val periodType: BudgetPeriodType = BudgetPeriodType.MONTH,
    val periodAnchor: Int = 1,
    val carryOverSinceEpochDay: Long? = null,
    val carryOverOpeningMinor: Long = 0L,
    val lastNotified80EpochDay: Long? = null,
    val lastNotified100EpochDay: Long? = null,
)
