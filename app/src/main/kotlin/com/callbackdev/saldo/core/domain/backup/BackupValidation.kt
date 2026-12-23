package com.callbackdev.saldo.core.domain.backup

import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.RecurrenceMode
import com.callbackdev.saldo.core.domain.model.TransactionType
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency

/**
 * Semantic validation of a decoded backup payload, run as part of
 * [BackupCodec.decode] so a bad file is rejected at the *inspect* step,
 * before the restore transaction ever replaces the current data.
 *
 * The restore transaction still validates on its own (enum `valueOf` and
 * currency checks in the entity mappers roll it back), but that safety net
 * only covers failures *during* the write: a value that decodes fine and
 * then crashes on the first read after commit (e.g. an unknown ISO 4217
 * code hitting `Currency.getInstance`) would slip through it and leave the
 * database unreadable. Everything the read path will trust is checked here.
 *
 * Throws [IllegalArgumentException] on the first violation; the codec maps
 * it to [BackupDecodeException.Corrupted].
 */
internal fun BackupData.validatePayload() {
    requireSummableAmounts()
    accounts.forEach { account ->
        AccountType.valueOf(account.type)
        requireKnownCurrency(account.currency)
        account.statementClosingDay?.let {
            require(it in DAY_OF_MONTH_RANGE) { "Account ${account.id} has an invalid closing day" }
        }
        account.paymentDueDay?.let {
            require(it in DAY_OF_MONTH_RANGE) { "Account ${account.id} has an invalid payment day" }
        }
        requireReadableDays("Account ${account.id}", account.lastSettledClosingEpochDay)
    }
    categories.forEach { category -> CategoryType.valueOf(category.type) }
    recurringRules.forEach { rule ->
        TransactionType.valueOf(rule.type)
        RecurrenceFrequency.valueOf(rule.frequency)
        RecurrenceMode.valueOf(rule.mode)
        requireKnownCurrency(rule.currency)
        rule.transferCurrency?.let(::requireKnownCurrency)
        rule.dayOfReference?.let {
            require(it in DAY_OF_MONTH_RANGE) { "Rule ${rule.id} has an invalid day of the month" }
        }
        requireReadableDays(
            "Rule ${rule.id}",
            rule.startDateEpochDay,
            rule.endDateEpochDay,
            rule.lastGeneratedEpochDay,
            rule.lastReminderEpochDay,
        )
    }
    transactions.forEach { transaction ->
        val type = TransactionType.valueOf(transaction.type)
        requireKnownCurrency(transaction.currency)
        transaction.transferCurrency?.let(::requireKnownCurrency)
        require(transaction.zoneOffsetSeconds in ZONE_OFFSET_SECONDS) {
            "Transaction ${transaction.id} has an invalid zone offset"
        }
        requireReadableDays(
            "Transaction ${transaction.id}",
            Math.floorDiv(transaction.timestampEpochMilli, MILLIS_PER_DAY),
            transaction.recurringOccurrenceEpochDay,
            transaction.lastReminderEpochDay,
        )
        if (type == TransactionType.TRANSFER) {
            require(transaction.transferAccountId != null) {
                "Transfer ${transaction.id} is missing its destination account"
            }
            // The amount received may still be unknown while the movement waits
            // for confirmation: a cross-currency occurrence gets it there (ADR 24).
            require(transaction.isPending || transaction.transferAmountMinor != null) {
                "Transfer ${transaction.id} is missing its destination amount"
            }
        }
    }
    budgets.forEach { budget ->
        requireKnownCurrency(budget.currency)
        require(budget.periodAnchor in BudgetPeriodType.valueOf(budget.periodType).anchors) {
            "Budget ${budget.id} has an invalid period start"
        }
        // The carry-over is worked out period by period from this day on: a
        // day out of any real ledger would make that walk endless.
        requireRealDay(budget.carryOverSinceEpochDay) { "Budget ${budget.id} has an invalid carry-over start" }
        requireRealDay(budget.lastNotified80EpochDay) { "Budget ${budget.id} has an invalid 80% watermark" }
        requireRealDay(budget.lastNotified100EpochDay) { "Budget ${budget.id} has an invalid 100% watermark" }
    }
    require(budgets.count { it.categoryId == null } <= 1) {
        "More than one overall budget"
    }
    savingsGoals.forEach { goal ->
        requireKnownCurrency(goal.currency)
        requireReadableDays("Savings goal ${goal.id}", goal.targetDateEpochDay)
    }
    require(savingsGoals.map { it.accountId }.toSet().size == savingsGoals.size) {
        "More than one savings goal per account"
    }
}

/**
 * Amounts the app itself could have written: SQLite adds them up in 64 bits and
 * fails past that, at every start, on the balances.
 */
private fun BackupData.requireSummableAmounts() {
    val amounts = accounts.flatMap { listOf(it.initialBalanceMinor, it.creditLimitMinor) } +
        transactions.flatMap { listOf(it.amountMinor, it.transferAmountMinor) } +
        recurringRules.flatMap { listOf(it.amountMinor, it.transferAmountMinor) } +
        budgets.map { it.amountMinor } +
        savingsGoals.map { it.targetAmountMinor }
    require(amounts.all { it == null || it in -MAX_AMOUNT_MINOR..MAX_AMOUNT_MINOR }) { "An amount is out of range" }
}

/** Twelve integer digits, the most a field takes, in a currency with three decimals. */
private const val MAX_AMOUNT_MINOR = 1_000_000_000_000_000L

private fun requireKnownCurrency(code: String) {
    Currency.getInstance(code)
}

/**
 * Days both `LocalDate` and SQLite's date functions can read back; null is a
 * day not set. Wide on purpose, before 1970 included: an old movement is data.
 */
private fun requireReadableDays(owner: String, vararg epochDays: Long?) {
    require(epochDays.all { it == null || it in READABLE_EPOCH_DAYS }) { "$owner has an unreadable date" }
}

/** Years 1 to 9999: what `strftime` answers with a month, never with NULL. */
private val READABLE_EPOCH_DAYS = LocalDate.of(1, 1, 1).toEpochDay()..LocalDate.of(9999, 12, 31).toEpochDay()

private const val MILLIS_PER_DAY = 86_400_000L

/** What `ZoneOffset` accepts: 18 hours on either side of UTC. */
private val ZONE_OFFSET_SECONDS = ZoneOffset.MIN.totalSeconds..ZoneOffset.MAX.totalSeconds

/** A day `LocalDate.ofEpochDay` can read back, and one a ledger can hold; null is a day not set. */
private fun requireRealDay(epochDay: Long?, message: () -> String) {
    require(epochDay == null || epochDay in REAL_EPOCH_DAYS, message)
}

/** From 1970 to the end of the year 9999. */
private val REAL_EPOCH_DAYS = 0L..LocalDate.of(9999, 12, 31).toEpochDay()

/** Valid day-of-month values for the credit card cycle configuration. */
private const val MAX_DAY_OF_MONTH = 31
private val DAY_OF_MONTH_RANGE = 1..MAX_DAY_OF_MONTH
