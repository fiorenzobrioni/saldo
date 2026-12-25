package com.callbackdev.saldo.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import com.callbackdev.saldo.core.database.entity.TransactionEntity
import com.callbackdev.saldo.core.database.relation.CategorySpendCurrencyDayRow
import com.callbackdev.saldo.core.database.relation.CurrencyCountRow
import com.callbackdev.saldo.core.database.relation.ForeignAccountDayRow
import com.callbackdev.saldo.core.database.relation.ForeignCategoryDayRow
import com.callbackdev.saldo.core.database.relation.ForeignDashboardFlowsRow
import com.callbackdev.saldo.core.database.relation.ForeignMonthlyDayRow
import com.callbackdev.saldo.core.database.relation.SpendCurrencyDayRow
import com.callbackdev.saldo.core.database.relation.TagSpendCurrencyDayRow
import kotlinx.coroutines.flow.Flow

/**
 * Foreign residue queries (ADR 40): the exact filters of their
 * single-currency twins in [TransactionDao] with the currency test inverted,
 * grouped by (currency, local day of the movement, ADR 7). The day
 * granularity is what lets the domain convert each bucket at the rate of the
 * movement's own date. Their own DAO rather than more rows in
 * [TransactionDao]: the family is cohesive and the twins stay untouched, so the
 * single-currency case never even runs these. The exception is the spend by
 * currency and day at the bottom, which has no twin: the budgets, the month
 * comparison and the widgets read it with conversion or without (ADR 59, 66).
 */
@Dao
interface ForeignFlowDao {

    /**
     * Foreign twin of [TransactionDao.observeDashboardTotals]: the same six window sums,
     * broken down per (currency, local day). Bounded by the widest window
     * (the previous month's start through today: every month figure is month-to-date, a
     * future-dated movement waits for its day); a bucket outside a given
     * sub-window contributes zero to that column, exactly like the CASE in the twin.
     */
    @Suppress("LongParameterList") // One day per window boundary; a DAO cannot take a POJO.
    @Query(
        """
        SELECT t.currency AS currency,
            (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(
                CASE WHEN (t.type = 'EXPENSE' OR t.isRefund = 1)
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :todayStartEpochDay
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :todayEndEpochDayExclusive
                THEN t.amountMinor ELSE 0 END
            ) AS todaySpendMinor,
            SUM(
                CASE WHEN t.type = 'INCOME' AND t.isRefund = 0
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :todayStartEpochDay
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :todayEndEpochDayExclusive
                THEN t.amountMinor ELSE 0 END
            ) AS todayIncomeMinor,
            SUM(
                CASE WHEN (t.type = 'EXPENSE' OR t.isRefund = 1)
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :monthStartEpochDay
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :todayEndEpochDayExclusive
                THEN t.amountMinor ELSE 0 END
            ) AS monthSpendMinor,
            SUM(
                CASE WHEN t.type = 'INCOME' AND t.isRefund = 0
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :monthStartEpochDay
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :todayEndEpochDayExclusive
                THEN t.amountMinor ELSE 0 END
            ) AS monthIncomeMinor,
            SUM(
                CASE WHEN (t.type = 'EXPENSE' OR t.isRefund = 1)
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :monthStartEpochDay
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :todayEndEpochDayExclusive
                THEN t.amountMinor ELSE 0 END
            ) AS monthToDateSpendMinor,
            SUM(
                CASE WHEN (t.type = 'EXPENSE' OR t.isRefund = 1)
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :previousStartEpochDay
                    AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :previousEndEpochDayExclusive
                THEN t.amountMinor ELSE 0 END
            ) AS previousToDateSpendMinor
        FROM transactions t
        WHERE t.isPending = 0 AND t.currency <> :currency AND t.type IN ('EXPENSE', 'INCOME')
            AND t.isExcludedFromStats = 0
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :previousStartEpochDay
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :todayEndEpochDayExclusive
        GROUP BY t.currency, epochDay
        """,
    )
    fun observeForeignDashboardFlows(
        todayStartEpochDay: Long,
        todayEndEpochDayExclusive: Long,
        monthStartEpochDay: Long,
        previousStartEpochDay: Long,
        previousEndEpochDayExclusive: Long,
        currency: String,
    ): Flow<List<ForeignDashboardFlowsRow>>

    /**
     * Foreign twin of [TransactionDao.observeCategoryTotals], per (category,
     * currency, local day): spend rows only (expenses plus refunds), like the twin.
     */
    @Query(
        """
        SELECT categoryId AS categoryId, currency AS currency,
            (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(amountMinor) AS totalMinor, COUNT(*) AS count
        FROM transactions
        WHERE (type = 'EXPENSE' OR (type = 'INCOME' AND isRefund = 1))
            AND isExcludedFromStats = 0
            AND isPending = 0
            AND currency <> :currency
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY categoryId, currency, epochDay
        """,
    )
    fun observeForeignCategoryTotals(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
        currency: String,
    ): Flow<List<ForeignCategoryDayRow>>

    /** Foreign twin of [TransactionDao.observeAccountSpendTotals], per (account, currency, local day). */
    @Query(
        """
        SELECT accountId AS accountId, currency AS currency,
            (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(amountMinor) AS totalMinor, COUNT(*) AS count
        FROM transactions
        WHERE (type = 'EXPENSE' OR (type = 'INCOME' AND isRefund = 1))
            AND isExcludedFromStats = 0
            AND isPending = 0
            AND currency <> :currency
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY accountId, currency, epochDay
        """,
    )
    fun observeForeignAccountSpendTotals(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
        currency: String,
    ): Flow<List<ForeignAccountDayRow>>

    /**
     * Foreign twin of [TransactionDao.observeMonthlyTotals], per (currency, local day); the
     * domain re-buckets the days into months after converting each one.
     */
    @Query(
        """
        SELECT currency AS currency,
            (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(
                CASE WHEN type = 'EXPENSE' OR (type = 'INCOME' AND isRefund = 1)
                THEN amountMinor ELSE 0 END
            ) AS expenseMinor,
            SUM(
                CASE WHEN type = 'INCOME' AND isRefund = 0
                THEN amountMinor ELSE 0 END
            ) AS incomeMinor
        FROM transactions
        WHERE type IN ('EXPENSE', 'INCOME')
            AND isExcludedFromStats = 0
            AND isPending = 0
            AND currency <> :currency
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY currency, epochDay
        """,
    )
    fun observeForeignMonthlyTotals(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
        currency: String,
    ): Flow<List<ForeignMonthlyDayRow>>

    /**
     * [TransactionDao.observeOtherCurrencyCount] broken down per currency, so the screen can
     * tell converted currencies apart from the ones no rate covers.
     */
    @Query(
        """
        SELECT currency AS currency, COUNT(*) AS count FROM transactions
        WHERE type IN ('EXPENSE', 'INCOME')
            AND isExcludedFromStats = 0
            AND isPending = 0
            AND currency <> :currency
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY currency
        """,
    )
    fun observeOtherCurrencyCounts(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
        currency: String,
    ): Flow<List<CurrencyCountRow>>

    /**
     * The statistics movements outside [currency] themselves, for the monthly
     * recap. Rows and not sums: one read serves every figure of the recap, and
     * the biggest expense can only be found by converting each one. A single
     * window of two months, asked once per recap.
     */
    @Query(
        """
        SELECT * FROM transactions
        WHERE type IN ('EXPENSE', 'INCOME')
            AND isExcludedFromStats = 0
            AND isPending = 0
            AND currency <> :currency
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        """,
    )
    suspend fun getForeignStatsMovements(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
        currency: String,
    ): List<TransactionEntity>

    /**
     * Budget-relevant signed spend per (currency, local day), every currency
     * included: one subscription serves every budget, whatever its currency and
     * its period, with the domain adding up the days of each and converting them
     * into the budget's own currency. Statistics rules: refunds net the spend,
     * transfers, adjustments, excluded and pending movements never count. Spend
     * on accounts excluded from the budget (`isIncludedInBudget = 0`) is left
     * out too.
     */
    @Query(
        """
        SELECT t.currency AS currency,
            (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(t.amountMinor) AS totalMinor
        FROM transactions t
        INNER JOIN accounts a ON a.id = t.accountId
        WHERE (t.type = 'EXPENSE' OR (t.type = 'INCOME' AND t.isRefund = 1))
            AND t.isExcludedFromStats = 0
            AND t.isPending = 0
            AND a.isIncludedInBudget = 1
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY t.currency, epochDay
        """,
    )
    fun observeSpendByCurrencyDay(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
    ): Flow<List<SpendCurrencyDayRow>>

    /**
     * Statistics spend per (currency, local day), every currency included: the
     * days behind the dashboard's month-to-date spend and the "At a glance"
     * card, with the predicate of [TransactionDao.observeMonthlyTotals] and
     * [TransactionDao.observeDashboardTotals] (ADR 66). Unlike
     * [observeSpendByCurrencyDay] it knows nothing of budgets: an account left
     * out of them still spends.
     */
    @Query(
        """
        SELECT currency AS currency,
            (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(amountMinor) AS totalMinor
        FROM transactions
        WHERE (type = 'EXPENSE' OR (type = 'INCOME' AND isRefund = 1))
            AND isExcludedFromStats = 0
            AND isPending = 0
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (timestampEpochMilli / 1000 + zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY currency, epochDay
        """,
    )
    fun observeStatsSpendByCurrencyDay(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
    ): Flow<List<SpendCurrencyDayRow>>

    /**
     * [observeStatsSpendByCurrencyDay] broken down per tag. A movement counts
     * whole under each of its tags, so the tags do not add up to the spend.
     */
    @Query(
        """
        SELECT x.tagId AS tagId, t.currency AS currency,
            (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(t.amountMinor) AS totalMinor
        FROM transactions t
        INNER JOIN transaction_tag_cross_ref x ON x.transactionId = t.id
        WHERE (t.type = 'EXPENSE' OR (t.type = 'INCOME' AND t.isRefund = 1))
            AND t.isExcludedFromStats = 0
            AND t.isPending = 0
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY x.tagId, t.currency, epochDay
        """,
    )
    fun observeTagSpendByCurrencyDay(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
    ): Flow<List<TagSpendCurrencyDayRow>>

    /**
     * What went to a loan per (currency, local day): the transfers into an
     * account of type LOAN, as they left the paying one (negative). In no spend
     * figure, because an installment pays a debt off and consumes nothing (ADR
     * 33); the statistics say it apart. Moving a debt from a loan to another is
     * no payment. An archived loan keeps the ones it had.
     */
    @Query(
        """
        SELECT t.currency AS currency,
            (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(t.amountMinor) AS totalMinor
        FROM transactions t
        INNER JOIN accounts source ON source.id = t.accountId
        INNER JOIN accounts loan ON loan.id = t.transferAccountId
        WHERE t.type = 'TRANSFER' AND t.isPending = 0
            AND loan.type = 'LOAN' AND source.type <> 'LOAN'
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY t.currency, epochDay
        """,
    )
    fun observeLoanPaymentsByCurrencyDay(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
    ): Flow<List<SpendCurrencyDayRow>>

    /**
     * The part of [observeStatsSpendByCurrencyDay] that no rule generated and
     * that lowers the total balance: what the end-of-month estimate takes the
     * daily pace from (ADR 30). Recurring charges are left out because the
     * estimate counts them on their own dates, accounts out of the total
     * because their spend never reaches it.
     */
    @Query(
        """
        SELECT t.currency AS currency,
            (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(t.amountMinor) AS totalMinor
        FROM transactions t
        INNER JOIN accounts a ON a.id = t.accountId
        WHERE (t.type = 'EXPENSE' OR (t.type = 'INCOME' AND t.isRefund = 1))
            AND t.isExcludedFromStats = 0
            AND t.isPending = 0
            AND t.recurringRuleId IS NULL
            AND a.isIncludedInTotal = 1 AND a.isArchived = 0
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY t.currency, epochDay
        """,
    )
    fun observeOccasionalSpendByCurrencyDay(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
    ): Flow<List<SpendCurrencyDayRow>>

    /** One-shot variant of [observeSpendByCurrencyDay] for the budget threshold check. */
    @Query(
        """
        SELECT t.currency AS currency,
            (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(t.amountMinor) AS totalMinor
        FROM transactions t
        INNER JOIN accounts a ON a.id = t.accountId
        WHERE (t.type = 'EXPENSE' OR (t.type = 'INCOME' AND t.isRefund = 1))
            AND t.isExcludedFromStats = 0
            AND t.isPending = 0
            AND a.isIncludedInBudget = 1
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY t.currency, epochDay
        """,
    )
    suspend fun getSpendByCurrencyDay(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
    ): List<SpendCurrencyDayRow>

    /**
     * Per-category twin of [observeSpendByCurrencyDay]: expenses plus refunds
     * only, so pure incomes in a BOTH category never offset its budget.
     */
    @Query(
        """
        SELECT t.categoryId AS categoryId, t.currency AS currency,
            (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(t.amountMinor) AS totalMinor
        FROM transactions t
        INNER JOIN accounts a ON a.id = t.accountId
        WHERE t.categoryId IS NOT NULL
            AND (t.type = 'EXPENSE' OR (t.type = 'INCOME' AND t.isRefund = 1))
            AND t.isExcludedFromStats = 0
            AND t.isPending = 0
            AND a.isIncludedInBudget = 1
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY t.categoryId, t.currency, epochDay
        """,
    )
    fun observeCategorySpendByCurrencyDay(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
    ): Flow<List<CategorySpendCurrencyDayRow>>

    /** One-shot variant of [observeCategorySpendByCurrencyDay] for the budget threshold check. */
    @Query(
        """
        SELECT t.categoryId AS categoryId, t.currency AS currency,
            (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 AS epochDay,
            SUM(t.amountMinor) AS totalMinor
        FROM transactions t
        INNER JOIN accounts a ON a.id = t.accountId
        WHERE t.categoryId IS NOT NULL
            AND (t.type = 'EXPENSE' OR (t.type = 'INCOME' AND t.isRefund = 1))
            AND t.isExcludedFromStats = 0
            AND t.isPending = 0
            AND a.isIncludedInBudget = 1
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 >= :startEpochDay
            AND (t.timestampEpochMilli / 1000 + t.zoneOffsetSeconds) / 86400 < :endEpochDayExclusive
        GROUP BY t.categoryId, t.currency, epochDay
        """,
    )
    suspend fun getCategorySpendByCurrencyDay(
        startEpochDay: Long,
        endEpochDayExclusive: Long,
    ): List<CategorySpendCurrencyDayRow>
}
