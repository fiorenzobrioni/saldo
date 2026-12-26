package com.callbackdev.saldo.core.domain.recurrence

import com.callbackdev.saldo.core.domain.model.DailyBalance
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.model.UpcomingMovement
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/**
 * End-of-month balance forecast for the dashboard sparkline's dashed tail: an
 * estimated end-of-day balance for each day from tomorrow to the last day of
 * [LocalDate.getMonth]. Pure date/amount math, fully unit-testable.
 *
 * The estimate walks day by day from the balance **as of today** - the point
 * the drawn sparkline ends on - subtracting what goes out on an ordinary day and
 * applying, on their own dates, three kinds of things that are known to be
 * coming (ADR 36):
 *
 * 1. fixed-amount recurring expenses, incomes *and* transfers, from their
 *    schedules. A transfer counts only when it crosses the edge of the total:
 *    a loan installment leaves an included account for one that is not
 *    (ADR 33), a payment to savings kept in the total moves nothing.
 *    Incomes matter: a salary landing on the 27th is the difference between a
 *    forecast that dips and one that recovers, and ignoring it would make the
 *    tail systematically pessimistic. Variable-amount rules have no knowable
 *    figure and are skipped, like in [UpcomingChargesCalculator];
 * 2. confirmed movements already dated in the future, which the headline
 *    balance carries but the "as of today" figure does not;
 * 3. the month's pending occurrences, which no balance carries at all until
 *    they are confirmed.
 *
 * The walk starts from the today figure precisely so each of these is added
 * exactly once, on the day it lands. Anchoring it to the headline balance
 * instead would book every future movement immediately, on the first day of the
 * tail, and disagree with the point the solid line ends on.
 *
 * The daily pace comes from `UsualSpendCalculator.dailyPace` and is built from
 * *non-recurring* spend only: a recurring charge would otherwise be counted a
 * second time against its explicit future occurrences. Recurring spending is
 * thus modelled once, on its dates. It is the pace of the complete months and
 * not of the one under way, so one exceptional expense, or the first days of a
 * month, do not bend the tail.
 *
 * Double counting between (1) and the other two is what the occurrence guard
 * prevents: an upcoming movement that materializes a rule occurrence takes that
 * occurrence out of the schedule walk, whatever the generation watermark says.
 *
 * Known and accepted approximations (the tail is always presented as an
 * estimate): occurrences due today but not yet generated are skipped, since
 * catch-up folds them into the actual balance shortly; a pending occurrence
 * whose date has already passed is applied on the first forecast day, because
 * it is committed money that has not left yet and there is no future day of its
 * own to place it on.
 */
object BalanceForecastCalculator {

    /**
     * Estimated balances for each day after [today] through the end of its
     * month; empty when [today] is the last day of the month, or without a
     * [dailySpend]: an estimate that does not know what is spent is not one.
     *
     * [balanceAsOfToday] is the balance counting movements dated up to today,
     * i.e. the last point of the drawn sparkline, so the dashed tail attaches
     * exactly where the solid line ends. [upcoming] holds the confirmed
     * future-dated movements and the pending occurrences, already reduced to
     * their signed effect on that same total by [upcomingNetByDay].
     * [includedAccountIds] are the accounts that make that total: a rule moves
     * it only through them.
     */
    @Suppress("LongParameterList") // One argument per forecast ingredient, all required.
    fun projectToEndOfMonth(
        balanceAsOfToday: BigDecimal,
        today: LocalDate,
        dailySpend: BigDecimal?,
        rules: List<RecurringRule>,
        includedAccountIds: Set<Long>,
        upcoming: Map<LocalDate, BigDecimal>,
        materializedOccurrences: Set<RuleOccurrence>,
        currency: Currency,
        rates: RateTable = RateTable.EMPTY,
    ): List<DailyBalance> {
        val endOfMonth = today.withDayOfMonth(today.lengthOfMonth())
        if (dailySpend == null || today >= endOfMonth) return emptyList()

        val netByDay =
            recurringNetByDay(rules, includedAccountIds, today, endOfMonth, materializedOccurrences, currency, rates)

        var running = balanceAsOfToday
        return generateSequence(today.plusDays(1)) { it.plusDays(1) }
            .takeWhile { it <= endOfMonth }
            .map { day ->
                running = running
                    .subtract(dailySpend)
                    .add(netByDay[day] ?: BigDecimal.ZERO)
                    .add(upcoming[day] ?: BigDecimal.ZERO)
                DailyBalance(day, running)
            }
            .toList()
    }

    /**
     * Signed effect of [movements] on the total balance, keyed by the forecast
     * day they land on. Only movements touching an account that counts toward
     * the total in the shown currency contribute, which is what
     * [includedAccountIds] carries: the set already encodes "included in the
     * total, not archived, denominated in the primary currency", exactly like
     * the balance query's own filters.
     *
     * Both legs of a transfer count, each against its own account: a transfer
     * between two included accounts nets to zero, one toward an excluded
     * account (or another currency) legitimately does not.
     *
     * Dates before [firstForecastDay] collapse onto it: a pending occurrence
     * from earlier in the month is committed money that no balance carries yet,
     * and dropping it would make the tail optimistic by exactly its amount.
     */
    @Suppress("LongParameterList") // The three conversion arguments default to "no conversion".
    fun upcomingNetByDay(
        movements: List<UpcomingMovement>,
        includedAccountIds: Set<Long>,
        firstForecastDay: LocalDate,
        lastForecastDay: LocalDate,
        currencyByAccountId: Map<Long, Currency> = emptyMap(),
        target: Currency? = null,
        rates: RateTable = RateTable.EMPTY,
    ): Map<LocalDate, BigDecimal> {
        if (firstForecastDay > lastForecastDay) return emptyMap()
        // A future flow has no historical rate by definition, so a foreign
        // amount is valued at the latest known rate (ADR 40, stock rule): the
        // tail is an estimate and says so. No rate at all -> the movement
        // stays out, like its account stays out of the total.
        fun contribution(amount: BigDecimal, accountId: Long): BigDecimal? {
            val from = currencyByAccountId[accountId]
            if (target == null || from == null || from == target) return amount
            return CurrencyConverter.convertAtLatest(amount, from, target, rates)?.amount
        }

        val net = mutableMapOf<LocalDate, BigDecimal>()
        movements.forEach { movement ->
            val day = movement.date.coerceAtLeast(firstForecastDay)
            if (day > lastForecastDay) return@forEach
            val transaction = movement.transaction
            if (transaction.accountId in includedAccountIds) {
                contribution(transaction.amount, transaction.accountId)
                    ?.let { net.merge(day, it, BigDecimal::add) }
            }
            val destination = transaction.transferAccountId
                ?.takeIf { transaction.type == TransactionType.TRANSFER && it in includedAccountIds }
            val received = transaction.transferAmount
            if (destination != null && received != null) {
                contribution(received, destination)
                    ?.let { net.merge(day, it, BigDecimal::add) }
            }
        }
        return net
    }

    /**
     * Signed net effect of the fixed-amount recurring flows on each day after
     * [today] through [endOfMonth]. Each rule's window starts the day after
     * `lastGeneratedDate` when that is in the future, mirroring
     * [UpcomingChargesCalculator], and any occurrence already materialized by
     * an upcoming movement is skipped: the row itself is counted, the schedule
     * that produced it is not.
     */
    @Suppress("LongParameterList") // Same ingredient list as the public entry point.
    private fun recurringNetByDay(
        rules: List<RecurringRule>,
        includedAccountIds: Set<Long>,
        today: LocalDate,
        endOfMonth: LocalDate,
        materializedOccurrences: Set<RuleOccurrence>,
        currency: Currency,
        rates: RateTable,
    ): Map<LocalDate, BigDecimal> {
        val tomorrow = today.plusDays(1)
        val net = mutableMapOf<LocalDate, BigDecimal>()
        rules
            .filter { rule -> !rule.isPaused && !rule.isVariableAmount && rule.amount != null }
            .forEach { rule ->
                val floor = rule.lastGeneratedDate?.plusDays(1)?.takeIf { it > tomorrow } ?: tomorrow
                if (floor > endOfMonth) return@forEach
                val effect = effectOnTotal(rule, includedAccountIds, currency, rates)
                if (effect.signum() == 0) return@forEach
                RecurrenceCalculator.occurrencesInClosedRange(rule, floor, endOfMonth)
                    .filterNot { date -> RuleOccurrence(rule.id, date) in materializedOccurrences }
                    .forEach { date -> net.merge(date, effect, BigDecimal::add) }
            }
        return net
    }

    /**
     * What one occurrence of [rule] does to the total of [includedAccountIds]:
     * each leg counts against its own account, as in [upcomingNetByDay], so a
     * transfer inside the total is worth nothing and one across its edge is
     * worth its amount. A cross-currency transfer does not know what will be
     * received until confirmed (ADR 24): the amount sent stands in for it.
     * Foreign amounts enter at the latest known rate (a future flow has no
     * historical one) and stay out without it.
     */
    private fun effectOnTotal(
        rule: RecurringRule,
        includedAccountIds: Set<Long>,
        target: Currency,
        rates: RateTable,
    ): BigDecimal {
        fun inTarget(amount: BigDecimal, from: Currency): BigDecimal = when (from) {
            target -> amount
            else -> CurrencyConverter.convertAtLatest(amount, from, target, rates)?.amount ?: BigDecimal.ZERO
        }

        val sent = rule.amount ?: return BigDecimal.ZERO
        val own = if (rule.accountId in includedAccountIds) inTarget(sent, rule.currency) else BigDecimal.ZERO
        return when (rule.type) {
            TransactionType.INCOME -> own
            TransactionType.TRANSFER -> {
                val receivedAmount = rule.transferAmount
                val receivedCurrency = rule.transferCurrency
                val received = when {
                    rule.transferAccountId !in includedAccountIds -> BigDecimal.ZERO
                    receivedAmount != null && receivedCurrency != null -> inTarget(receivedAmount, receivedCurrency)
                    else -> inTarget(sent, rule.currency)
                }
                received.subtract(own)
            }
            else -> own.negate()
        }
    }
}

/**
 * One occurrence of one rule, the key that tells a schedule slot apart from the
 * movement that fills it. Keyed on the occurrence date rather than the
 * movement's own date: editing a generated movement's date moves the movement,
 * not the slot it came from.
 */
data class RuleOccurrence(val ruleId: Long, val date: LocalDate)
