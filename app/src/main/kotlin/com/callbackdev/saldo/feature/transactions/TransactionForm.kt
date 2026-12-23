package com.callbackdev.saldo.feature.transactions

import com.callbackdev.saldo.core.designsystem.component.DaySerializer
import com.callbackdev.saldo.core.domain.model.TransactionType
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime

/** Raw form fields; resolved against repository flows in [uiState]. */
internal data class TransactionForm(
    val isLoading: Boolean,
    val isNew: Boolean,
    val type: TransactionType,
    val date: LocalDate,
    val time: LocalTime,
    val isTypeLocked: Boolean = false,
    /** True when the type was chosen upfront (a quick action), so it is not offered as a choice. */
    val isTypePreset: Boolean = false,
    val amountInput: String = "",
    val toAmountInput: String = "",
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    val description: String = "",
    /** The long free-text note; blank means "no note" and persists as null. */
    val note: String = "",
    val selectedTagIds: Set<Long> = emptySet(),
    val isExcludedFromStats: Boolean = false,
    /**
     * The exclusion flag the user had chosen before marking the movement as
     * a loan, restored when the mark is removed: forcing the flag on must
     * not silently rewrite a choice the user made by hand.
     */
    val excludedBeforeCounterparty: Boolean = false,
    val isCounterparty: Boolean = false,
    val counterparty: String = "",
    val isRefund: Boolean = false,
    /** Whether to be reminded before a future-dated movement falls due (ADR 36). */
    val hasReminder: Boolean = false,
    /**
     * The movement date already reminded about, carried through untouched
     * unless the date changes: it is a watermark, not a user choice, and
     * rewriting it here would either re-notify or silence a real reminder.
     */
    val lastReminderDate: LocalDate? = null,
    /** Read-only metadata: kept out of [snapshot] so it never marks the form dirty. */
    val isRecurring: Boolean = false,
    val recurringRuleName: String? = null,
    val duplicateAccountReplaced: Boolean = false,
    val showValidation: Boolean = false,
)

/** The user-editable fields: a change to any is an unsaved edit, and all of them are the draft. */
@Serializable
internal data class TransactionFormSnapshot(
    val type: TransactionType,
    @Serializable(with = DaySerializer::class)
    val date: LocalDate,
    val timeNanoOfDay: Long,
    val amountInput: String,
    val toAmountInput: String,
    val accountId: Long?,
    val toAccountId: Long?,
    val categoryId: Long?,
    val description: String,
    val note: String,
    val selectedTagIds: Set<Long>,
    val isExcludedFromStats: Boolean,
    val isRefund: Boolean,
    val isCounterparty: Boolean,
    val counterparty: String,
    val hasReminder: Boolean,
)

internal fun TransactionForm.snapshot() = TransactionFormSnapshot(
    type = type,
    date = date,
    timeNanoOfDay = time.toNanoOfDay(),
    amountInput = amountInput,
    toAmountInput = toAmountInput,
    accountId = accountId,
    toAccountId = toAccountId,
    categoryId = categoryId,
    description = description,
    note = note,
    selectedTagIds = selectedTagIds,
    isExcludedFromStats = isExcludedFromStats,
    isRefund = isRefund,
    isCounterparty = isCounterparty,
    counterparty = counterparty,
    hasReminder = hasReminder,
)

/** This form with its editable fields as [edits] has them. */
internal fun TransactionForm.withEdits(edits: TransactionFormSnapshot): TransactionForm = copy(
    type = edits.type,
    date = edits.date,
    time = LocalTime.ofNanoOfDay(edits.timeNanoOfDay),
    amountInput = edits.amountInput,
    toAmountInput = edits.toAmountInput,
    accountId = edits.accountId,
    toAccountId = edits.toAccountId,
    categoryId = edits.categoryId,
    description = edits.description,
    note = edits.note,
    selectedTagIds = edits.selectedTagIds,
    isExcludedFromStats = edits.isExcludedFromStats,
    isRefund = edits.isRefund,
    isCounterparty = edits.isCounterparty,
    counterparty = edits.counterparty,
    hasReminder = edits.hasReminder,
)
