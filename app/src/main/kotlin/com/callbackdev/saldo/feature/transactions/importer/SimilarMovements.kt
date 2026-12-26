package com.callbackdev.saldo.feature.transactions.importer

import com.callbackdev.saldo.core.domain.money.MoneyMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

/**
 * What a movement of the ledger did to one account: the line the account's bank writes for it. A
 * transfer has two, one per account.
 */
data class LedgerLine(
    val date: LocalDate,
    val accountName: String,
    /** Signed effect on the account, in [currency]. */
    val amount: BigDecimal,
    val currency: Currency,
    val description: String?,
    /** What to call it in the preview: its description, or its category, or the other account. */
    val label: String?,
    /** The [MovementSignature] of the movement, on its own account's line only. */
    val signature: String?,
)

/**
 * Finds the rows of a statement that are probably already in the ledger under other words
 * (ADR 67): the expense typed at the counter and the same one as the bank tells it, or the
 * installment recorded as a transfer and read here as an expense. Same account, same amount to
 * the cent, and a day not far apart, because a bank books a card payment days later.
 *
 * Two lines that say the same thing on different days are left alone: they come from the same
 * source and they are two tickets, two coffees. Each ledger line answers for one row, the nearest
 * in time.
 */
internal object SimilarMovements {

    /** How many days after the ledger's day the bank may date the same movement. */
    const val MAX_DAYS_LATER = 5L

    /** How many days before: a movement typed the day after. */
    const val MAX_DAYS_EARLIER = 1L

    data class Row(
        val number: Int,
        val date: LocalDate,
        val accountName: String,
        val amount: BigDecimal,
        val currency: Currency,
        val description: String?,
    )

    private data class Key(val account: String, val currency: Currency, val minorUnits: Long)

    /** The ledger line each row probably is, by row number. */
    fun find(rows: List<Row>, ledger: List<LedgerLine>): Map<Int, LedgerLine> {
        val free = ledger.groupByTo(mutableMapOf()) { keyOf(it.accountName, it.currency, it.amount) }
        val found = mutableMapOf<Int, LedgerLine>()
        for (distance in 0L..MAX_DAYS_LATER) {
            rows.filter { it.number !in found && it.amount.signum() != 0 }.forEach { row ->
                val lines = free[keyOf(row.accountName, row.currency, row.amount)].orEmpty()
                val line = lines.firstOrNull { it.isDaysFrom(row, distance) && !it.isSameWording(row) }
                if (line != null) {
                    free.getValue(keyOf(row.accountName, row.currency, row.amount)).remove(line)
                    found[row.number] = line
                }
            }
        }
        return found
    }

    private fun LedgerLine.isDaysFrom(row: Row, distance: Long): Boolean {
        val later = ChronoUnit.DAYS.between(date, row.date)
        return abs(later) == distance && later >= -MAX_DAYS_EARLIER
    }

    private fun LedgerLine.isSameWording(row: Row): Boolean {
        val words = StatementWords.of(description)
        return words.isNotEmpty() && words == StatementWords.of(row.description)
    }

    private fun keyOf(accountName: String, currency: Currency, amount: BigDecimal) = Key(
        account = accountName.trim().lowercase(Locale.ROOT).replace(WHITESPACE, " "),
        currency = currency,
        minorUnits = MoneyMapper.toMinorUnits(amount, currency),
    )

    private val WHITESPACE = "\\s+".toRegex()
}
