package com.callbackdev.saldo.feature.accounts

import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.LoanProgress
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.usecase.DueStatement
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/**
 * One account-type section of the accounts list: the [type] and its accounts,
 * already ordered (manual position, then name). [subtotal] sums the group's
 * balances for the section header, in [currency]; both are null when the group
 * mixes currencies (a single figure would be meaningless), so the header then
 * shows the type label alone. [subtotalAsOfToday] is the same sum counting each
 * account's balance as of today, surfaced under the subtotal only when it
 * diverges (future-dated movements in the group), mirroring the per-account line.
 */
data class AccountTypeGroup(
    val type: AccountType,
    val accounts: List<AccountWithBalance>,
    val subtotal: BigDecimal? = null,
    val currency: Currency? = null,
    val subtotalAsOfToday: BigDecimal? = null,
    /**
     * True when [subtotal] mixes currencies converted at the latest known
     * rate (ADR 40): the header shows it with the "≈" estimate marker.
     */
    val subtotalEstimated: Boolean = false,
)

/** Immutable UI state for the accounts list screen. */
data class AccountsUiState(
    val isLoading: Boolean = true,
    /** Active accounts grouped by type (CHECKING first) and sorted by name within each type. */
    val activeGroups: List<AccountTypeGroup> = emptyList(),
    /** Archived accounts, sorted by type then name, shown in a single collapsed card. */
    val archived: List<AccountWithBalance> = emptyList(),
    /** Credit card statements waiting to be paid, keyed by account id. */
    val dueStatements: Map<Long, DueStatement> = emptyMap(),
    /** Repayment state of the active loan accounts, keyed by account id. */
    val loanProgressById: Map<Long, LoanProgress> = emptyMap(),
    /** Estimated countervalue per foreign account id (ADR 40); empty with conversion off. */
    val countervalues: Map<Long, CurrencyConverter.Estimate> = emptyMap(),
    /** The primary currency the countervalues are expressed in. */
    val primaryCurrency: Currency? = null,
    /** Publication day of the stalest rate the countervalues lean on. */
    val ratesDay: LocalDate? = null,
) {
    val isEmpty: Boolean get() = !isLoading && activeGroups.isEmpty() && archived.isEmpty()

    /** The statement due for [accountId], or null. */
    fun dueStatement(accountId: Long): DueStatement? = dueStatements[accountId]

    /** Whether the account paying the statements of [card] is archived, so that they wait for another one. */
    fun isPayerArchived(card: Account): Boolean =
        card.creditCard?.linkedAccountId?.let { payer -> archived.any { it.account.id == payer } } ?: false

    /** The loan repayment state for [accountId], or null for non-loans. */
    fun loanProgress(accountId: Long): LoanProgress? = loanProgressById[accountId]
}

/** Modal flows on top of the account detail (and shared with any account surface). */
sealed interface AccountsDialog {

    /**
     * Balance adjustment: the user types the real balance, compared with
     * [currentBalance] (as of today, future movements out); [delta] is the
     * resulting adjustment (null while the input does not parse).
     */
    data class AdjustBalance(
        val account: Account,
        val currentBalance: BigDecimal,
        val input: String = "",
        val delta: BigDecimal? = null,
    ) : AccountsDialog

    /** The account has no movements: deletion is allowed after confirmation. */
    data class ConfirmDelete(
        val account: Account,
        /** Names of the cards whose statements this account pays: they lose the link. */
        val linkedCards: List<String> = emptyList(),
    ) : AccountsDialog

    /**
     * The account has movements or recurring rules: deletion is refused,
     * archiving is proposed.
     */
    data class ArchiveInstead(
        val account: Account,
        val movementCount: Int,
        val ruleCount: Int = 0,
    ) : AccountsDialog
}

/** One-shot events consumed by the accounts screens (snackbars), list and detail alike. */
sealed interface AccountsEvent {

    /** Shown with an undo action that restores the account. */
    data class AccountArchived(val account: Account) : AccountsEvent

    data class BalanceAdjusted(val delta: BigDecimal, val currency: Currency) : AccountsEvent

    /** A credit card statement was paid: the transfer covered [amount]. */
    data class StatementSettled(val amount: BigDecimal, val currency: Currency) : AccountsEvent

    data object AccountDeleted : AccountsEvent

    /** A write failed: nothing changed, let the user retry. */
    data object WriteFailed : AccountsEvent
}
