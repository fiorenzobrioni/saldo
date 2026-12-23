package com.callbackdev.saldo.core.domain.repository

import com.callbackdev.saldo.core.domain.model.RecurringRule
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Read/write access to recurring rules. The generation engine lives in Phase 6. */
interface RecurringRuleRepository {

    /** Every rule on file, for the places that list or name them. */
    fun observeRules(): Flow<List<RecurringRule>>

    /**
     * The rules that can still charge something: all but those using an archived
     * account, on either side of a transfer. Whatever prices, forecasts or
     * announces a rule reads these, so an archived account stands still
     * everywhere at once.
     */
    fun observeRulesInForce(): Flow<List<RecurringRule>>

    /** One-shot [observeRulesInForce], for the generation engine and the reminders. */
    suspend fun getRulesInForce(): List<RecurringRule>

    suspend fun getRule(id: Long): RecurringRule?

    /** Inserts a new rule (id == 0) or updates an existing one. Returns its id. */
    suspend fun upsert(rule: RecurringRule): Long

    suspend fun delete(rule: RecurringRule)

    /** How many rules charge, credit or transfer into the account, for the deletion guard. */
    suspend fun countForAccount(accountId: Long): Int

    /** Records that a pre-renewal reminder was posted for the occurrence on [date]. */
    suspend fun updateLastReminderDate(ruleId: Long, date: LocalDate)

    /**
     * Advances the generation watermark to [date] without touching the rest
     * of the rule, so a concurrent edit from the editor is never overwritten.
     */
    suspend fun updateLastGeneratedDate(ruleId: Long, date: LocalDate)

    /**
     * Gives up the occurrences the rules of [accountId] owe up to [date]
     * included: they are never back-filled. A watermark already past it stays.
     */
    suspend fun skipOccurrencesThrough(accountId: Long, date: LocalDate)
}
