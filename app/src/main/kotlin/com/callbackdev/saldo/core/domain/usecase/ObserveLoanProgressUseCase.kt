package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.LoanProgress
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.callbackdev.saldo.core.domain.recurrence.RecurrenceCalculator
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Clock
import java.time.LocalDate
import java.util.Currency
import javax.inject.Inject

/**
 * Joins every active loan account with its repayment state (PLANNING ADR 33),
 * keyed by account id for the accounts list. The residual debt is the
 * account's computed balance with the sign flipped; the installments are the
 * fixed-amount recurring transfers landing in the account in its currency,
 * found by destination because the rule-account link is not a column. Rules in
 * another currency are excluded, as for the savings goals: a cross-currency
 * transfer has its received amount only at confirmation, so it cannot be
 * projected. The remaining-installments estimate and the payoff date are
 * derived domain math (integer ceiling, monthly equivalents), which is why
 * this is a use case and not plain repository access (ADR 12). No interest,
 * no amortization plan: the numbers only read what the user recorded.
 */
class ObserveLoanProgressUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val clock: Clock,
) {

    operator fun invoke(): Flow<Map<Long, LoanProgress>> = combine(
        accountRepository.observeAccountsWithBalance(),
        recurringRuleRepository.observeRulesInForce(),
    ) { accounts, rules ->
        val today = LocalDate.now(clock)
        accounts
            .filter { it.account.type == AccountType.LOAN && !it.account.isArchived }
            .associate { it.account.id to progressOf(it, rules, today) }
    }

    private fun progressOf(
        item: AccountWithBalance,
        rules: List<RecurringRule>,
        today: LocalDate,
    ): LoanProgress {
        val account = item.account
        val currency = account.currency
        // Positive magnitudes in minor units: the debt still owed and the one
        // declared at creation. Both floor at zero - a repayment beyond the
        // debt (or a non-negative initial balance from old data) must read as
        // paid off, never as negative debt.
        val residualMinor = (-MoneyMapper.toMinorUnits(item.balance, currency)).coerceAtLeast(0)
        val initialMinor = (-MoneyMapper.toMinorUnits(account.initialBalance, currency)).coerceAtLeast(0)
        val isPaidOff = residualMinor == 0L

        val linked = rules.filter { RecurrenceCalculator.isPlannedTransferInto(it, account.id, currency, today) }
        val plannedMinor = RecurrenceCalculator.plannedMonthlyTransfersMinor(rules, account.id, currency, today)
        // The earliest upcoming charge among the linked rules; a rule whose
        // schedule is over contributes nothing.
        val next = linked
            .mapNotNull { rule ->
                RecurrenceCalculator.nextCharge(rule, today)?.let { date -> date to rule }
            }
            .minByOrNull { (date, _) -> date }
        val payoff = if (isPaidOff) null else payoffOf(residualMinor, linked, currency, today)

        return LoanProgress(
            account = account,
            residual = MoneyMapper.toAmount(residualMinor, currency),
            fraction = repaidFraction(initialMinor, residualMinor, isPaidOff),
            percent = repaidPercent(initialMinor, residualMinor, isPaidOff),
            isPaidOff = isPaidOff,
            plannedMonthly = if (linked.isEmpty()) null else MoneyMapper.toAmount(plannedMinor, currency),
            nextInstallmentAmount = next?.second?.amount,
            nextInstallmentDate = next?.first,
            remainingInstallments = payoff?.installments,
            projectedPayoffDate = payoff?.date,
        )
    }

    /**
     * The repaid share of the initial debt, clamped to 0..1: an adjustment can
     * raise the debt above the declared one (fraction floors at zero) and a
     * degenerate initial balance of zero reads as fully repaid only when the
     * account actually is.
     */
    private fun repaidFraction(initialMinor: Long, residualMinor: Long, isPaidOff: Boolean): Float = when {
        isPaidOff -> 1f
        initialMinor <= 0L -> 0f
        else -> (1f - residualMinor.toFloat() / initialMinor.toFloat()).coerceIn(0f, 1f)
    }

    /** The same share in whole percent, never rounded up: 100 is a loan paid off. */
    private fun repaidPercent(initialMinor: Long, residualMinor: Long, isPaidOff: Boolean): Int = when {
        isPaidOff -> WHOLE
        initialMinor <= 0L || residualMinor >= initialMinor -> 0
        else -> ((initialMinor - residualMinor) * WHOLE / initialMinor).toInt()
    }

    /** How many installments are left, and the day of the last; no day when the rules end before the debt does. */
    private data class Payoff(val installments: Long, val date: LocalDate?)

    /**
     * Takes the installments off the residual one by one, in the order the
     * linked [rules] will charge them: one every two months, or two rules
     * together, count for what they are and not as so much a month. Null when
     * nothing is linked, or past [MAX_INSTALLMENTS], where it says nothing useful.
     */
    private fun payoffOf(
        residualMinor: Long,
        rules: List<RecurringRule>,
        currency: Currency,
        today: LocalDate,
    ): Payoff? {
        class Upcoming(val amountMinor: Long, val dates: Iterator<LocalDate>) {
            var next: LocalDate? = advance()
            fun advance(): LocalDate? = if (dates.hasNext()) dates.next() else null
        }
        val upcoming = rules.mapNotNull { rule ->
            val minor = MoneyMapper.toMinorUnits(rule.amount ?: return@mapNotNull null, currency)
            if (minor <= 0) null else Upcoming(minor, RecurrenceCalculator.chargesAhead(rule, today).iterator())
        }
        var left = residualMinor
        var count = 0L
        var date: LocalDate? = null
        while (left > 0) {
            val charge = upcoming.filter { it.next != null }.minByOrNull { checkNotNull(it.next) }
                ?: return if (count > 0) Payoff(count, date = null) else null
            if (count == MAX_INSTALLMENTS) return null
            date = charge.next
            left -= charge.amountMinor
            count++
            charge.next = charge.advance()
        }
        return Payoff(count, date)
    }

    private companion object {
        const val WHOLE = 100

        /** A daily installment for some fourteen years. */
        const val MAX_INSTALLMENTS = 5_000L
    }
}
