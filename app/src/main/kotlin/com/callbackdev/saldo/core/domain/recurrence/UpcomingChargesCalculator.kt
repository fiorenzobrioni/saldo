package com.callbackdev.saldo.core.domain.recurrence

import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/**
 * Pure companion of [RecurrenceCalculator] for the safe-to-spend figure: how
 * much recurring money is still due before a budget's period ends.
 */
object UpcomingChargesCalculator {

    /**
     * Positive total of the remaining expense charges of [rules] in
     * [currency] from [today] to [lastDay], both included.
     *
     * Only fixed-amount expense rules count: a variable-amount rule has no
     * knowable figure until confirmed. Each rule's window starts at the same
     * floor the dashboard uses (the day after `lastGeneratedDate`, when that
     * is in the future), so an occurrence already generated today is not
     * counted again: if it is confirmed it sits in the period's spend, if it
     * is pending the safe-to-spend committed figure carries it.
     */
    fun remainingExpenseCharges(
        rules: List<RecurringRule>,
        today: LocalDate,
        lastDay: LocalDate,
        currency: Currency,
        rates: RateTable = RateTable.EMPTY,
    ): BigDecimal {
        return rules
            .filter { rule ->
                rule.type == TransactionType.EXPENSE &&
                    !rule.isPaused &&
                    !rule.isVariableAmount &&
                    rule.amount != null
            }
            .fold(BigDecimal.ZERO) { acc, rule ->
                // A future charge has no historical rate: foreign rules enter
                // at the latest known one (ADR 40) or stay out without rates,
                // exactly as they did before conversion existed.
                val amount = when (rule.currency) {
                    currency -> rule.amount!!
                    else -> CurrencyConverter
                        .convertAtLatest(rule.amount!!, rule.currency, currency, rates)
                        ?.amount
                        ?: return@fold acc
                }
                val floor = rule.lastGeneratedDate?.plusDays(1)?.takeIf { it > today } ?: today
                if (floor > lastDay) return@fold acc
                val occurrences = RecurrenceCalculator.occurrencesInClosedRange(rule, floor, lastDay)
                if (occurrences.isEmpty()) return@fold acc
                acc.add(amount.multiply(BigDecimal(occurrences.size)))
            }
    }
}
