package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.creditcard.BillingCycleCalculator
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.model.localDate
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * Pure computation behind the "delete but keep current balances" cleanup.
 *
 * A balance is always computed (`initialBalance + Σ movements`, ADR 3), so
 * deleting movements removes their net effect from the balance. To leave the
 * current balance untouched, each affected account gets a carry-over
 * [TransactionType.ADJUSTMENT] that adds back exactly what the deletion removes,
 * and a second one when the deleted movements also reach past today.
 * Adjustments are excluded from statistics at query level (ADR 8), so the
 * carry-over never counts as spend or income.
 */
object CarryOverCalculator {

    /**
     * The net effect the [transactions] apply to each account's balance, keyed
     * by account id. For every movement the signed [Transaction.amount] lands on
     * its [Transaction.accountId]; a transfer also lands its
     * [Transaction.transferAmount] on the destination account. Insertion order
     * is preserved so callers render a stable list.
     */
    fun netByAccount(transactions: List<Transaction>): Map<Long, BigDecimal> {
        val net = LinkedHashMap<Long, BigDecimal>()
        transactions.forEach { transaction ->
            net.merge(transaction.accountId, transaction.amount, BigDecimal::add)
            if (transaction.type == TransactionType.TRANSFER) {
                val destination = transaction.transferAccountId
                val destinationAmount = transaction.transferAmount
                if (destination != null && destinationAmount != null) {
                    net.merge(destination, destinationAmount, BigDecimal::add)
                }
            }
        }
        return net
    }

    /**
     * The carry-over [TransactionType.ADJUSTMENT] movements needed to preserve
     * every balance after deleting [transactions]. One per affected account with
     * a non-zero net (in the account's own currency), dated at the most recent
     * deleted movement so the collapse sits at the boundary of the removed range
     * and the kept period's balance-over-time is unchanged.
     *
     * Movements dated after [today] are carried over apart, on their own last
     * day: a single adjustment dated there would take what already happened out
     * of today's balance until that day comes.
     *
     * A credit card is carried over cycle by cycle instead ([collapseCard]): a
     * single adjustment would move its charges and its payments across closing
     * days, and the next statement would ask again for what was already paid.
     *
     * Accounts absent from [accountsById] are skipped. Each carry-over carries
     * [description] so it is recognisable in the ledger. Empty when
     * [transactions] is empty.
     */
    fun adjustments(
        transactions: List<Transaction>,
        accountsById: Map<Long, Account>,
        today: LocalDate,
        description: String? = null,
    ): List<Transaction> {
        val (future, happened) = transactions.partition { it.localDate > today }
        val (cards, others) = accountsById.values.partition { it.creditCard != null }
        return collapse(happened, others.associateBy { it.id }, description) +
            cards.flatMap { collapseCard(happened, it, today, description) } +
            collapse(future, accountsById, description)
    }

    /** One adjustment per account with a non-zero net, at the last of [transactions]. */
    private fun collapse(
        transactions: List<Transaction>,
        accountsById: Map<Long, Account>,
        description: String?,
    ): List<Transaction> {
        // maxByOrNull is null exactly when there is nothing to delete.
        val boundary = transactions.maxByOrNull { it.timestamp } ?: return emptyList()
        return netByAccount(transactions).mapNotNull { (accountId, net) ->
            accountsById[accountId]?.let { adjustment(it, net, boundary.timestamp, boundary.zoneOffset, description) }
        }
    }

    /**
     * The carry-overs of a credit card, built so that every statement still to
     * settle owes what it owed before
     * ([SettleCreditCardStatementUseCase.statementAmounts]): what the card spent
     * stays in its own cycle, and what it received, which pays the oldest debt
     * whenever it arrives, goes before the first cycle still open.
     */
    private fun collapseCard(
        transactions: List<Transaction>,
        card: Account,
        today: LocalDate,
        description: String?,
    ): List<Transaction> {
        val config = card.creditCard ?: return emptyList()
        val settled = config.lastSettledClosing
        // Never settled: before any cycle a run would still look back to.
        val beforeOpenCycles = settled ?: today.minusMonths(BillingCycleCalculator.MAX_LOOKBACK + 1L)
        val spent = transactions
            .filter { it.accountId == card.id }
            .groupBy { own ->
                if (settled != null && own.localDate <= settled) {
                    settled
                } else {
                    BillingCycleCalculator.closingOnOrAfter(own.localDate, config.statementClosingDay)
                }
            }
            .values
            .mapNotNull { cycle ->
                val last = cycle.maxBy { it.timestamp }
                adjustment(card, cycle.sumOf { it.amount }, last.timestamp, last.zoneOffset, description)
            }
        val payments = transactions.filter { it.type == TransactionType.TRANSFER && it.transferAccountId == card.id }
        val lastPayment = payments.maxByOrNull { it.timestamp } ?: return spent
        val received = payments.sumOf { it.transferAmount ?: BigDecimal.ZERO }
        val paidOn = if (lastPayment.localDate <= beforeOpenCycles) {
            lastPayment.timestamp
        } else {
            beforeOpenCycles.atTime(LocalTime.NOON).toInstant(lastPayment.zoneOffset)
        }
        return spent + listOfNotNull(adjustment(card, received, paidOn, lastPayment.zoneOffset, description))
    }

    private fun adjustment(
        account: Account,
        rawNet: BigDecimal,
        timestamp: Instant,
        zoneOffset: ZoneOffset,
        description: String?,
    ): Transaction? {
        val net = rawNet.setScale(MoneyMapper.fractionDigits(account.currency), RoundingMode.HALF_UP)
        if (net.signum() == 0) return null
        return Transaction(
            type = TransactionType.ADJUSTMENT,
            amount = net,
            currency = account.currency,
            accountId = account.id,
            timestamp = timestamp,
            zoneOffset = zoneOffset,
            description = description,
        )
    }
}
