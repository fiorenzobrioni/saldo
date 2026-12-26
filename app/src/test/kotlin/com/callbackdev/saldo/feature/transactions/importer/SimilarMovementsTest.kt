package com.callbackdev.saldo.feature.transactions.importer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** The statement's rows that are in the ledger under other words (ADR 67). */
class SimilarMovementsTest {

    private val eur = Currency.getInstance("EUR")

    private fun row(number: Int, day: Int, amount: String = "-12.50", description: String? = "POS PIZZERIA", account: String = "Checking") =
        SimilarMovements.Row(number, LocalDate.of(2026, 7, day), account, BigDecimal(amount), eur, description)

    private fun line(day: Int, amount: String = "-12.50", description: String? = "Pizza", account: String = "Checking") = LedgerLine(
        date = LocalDate.of(2026, 7, day), accountName = account, amount = BigDecimal(amount), currency = eur,
        description = description, label = description, signature = null,
    )

    private fun found(rows: List<SimilarMovements.Row>, vararg lines: LedgerLine) =
        SimilarMovements.find(rows, lines.toList()).mapValues { it.value.date.dayOfMonth }

    @Test
    fun `the bank's day may be up to five days after the user's, or one before`() {
        val rows = listOf(row(1, day = 10))
        assertEquals(mapOf(1 to 5), found(rows, line(5)))
        assertEquals(mapOf(1 to 11), found(rows, line(11)))
        assertTrue(found(rows, line(4)).isEmpty())
        assertTrue(found(rows, line(12)).isEmpty())
    }

    @Test
    fun `account, amount and sign must be the same`() {
        val rows = listOf(row(1, day = 10))
        assertTrue(found(rows, line(10, amount = "-12.51")).isEmpty())
        assertTrue(found(rows, line(10, amount = "12.50")).isEmpty())
        assertTrue(found(rows, line(10, account = "Savings")).isEmpty())
        assertEquals(mapOf(1 to 10), found(rows, line(10, account = " checking ")))
    }

    @Test
    fun `the nearest movement answers, and for one row only`() {
        // Two rows of the same amount, one recorded: the one of its day is it, whatever the order.
        val rows = listOf(row(1, day = 11), row(2, day = 10))
        assertEquals(mapOf(2 to 10), found(rows, line(10)))
        assertEquals(mapOf(2 to 10, 1 to 9), found(rows, line(9), line(10)))
    }

    @Test
    fun `the same words on another day are another movement`() {
        val ticket = "POS 09/07 CARTA 1234 METRO MILANO"
        val rows = listOf(row(1, day = 10, description = "POS 10/07 CARTA 1234 METRO MILANO"))
        assertTrue(found(rows, line(9, description = ticket)).isEmpty())
        // Without words there is nothing to tell them apart by.
        assertEquals(mapOf(1 to 9), found(rows, line(9, description = null)))
    }
}
