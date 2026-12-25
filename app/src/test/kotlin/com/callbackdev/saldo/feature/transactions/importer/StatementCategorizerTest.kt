package com.callbackdev.saldo.feature.transactions.importer

import com.callbackdev.saldo.core.domain.model.TransactionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The category of a statement's row, from how its words were filed before (ADR 67). */
class StatementCategorizerTest {

    private val groceries = 1L
    private val dining = 2L
    private val salary = 3L

    private fun filed(description: String, category: Long, times: Int = 3, type: TransactionType = TransactionType.EXPENSE) =
        List(times) { FiledMovement(type, description, category) }

    private fun categoryOf(description: String, history: List<FiledMovement>, others: List<String> = emptyList()) =
        StatementCategorizer(history, others + description).categoryFor(TransactionType.EXPENSE, description)

    @Test
    fun `a shop typed by hand is found inside the bank's own words`() {
        assertEquals(groceries, categoryOf("PAGAMENTO POS 12/08 CARTA 1234 ESSELUNGA MILANO", filed("Esselunga", groceries)))
    }

    @Test
    fun `too few uses or a contested word say nothing`() {
        assertNull(categoryOf("POS ESSELUNGA", filed("Esselunga", groceries, times = 2)))
        assertNull(categoryOf("POS CONAD", filed("Conad", groceries) + filed("Conad bar", dining)))
    }

    @Test
    fun `two words that point apart cancel out, however strong one is`() {
        val history = filed("Esselunga", groceries, times = 9) + filed("Bar", dining)
        assertNull(categoryOf("BAR ESSELUNGA", history))
    }

    @Test
    fun `the formula of the bank is not a habit`() {
        // Every import so far was a supermarket: "pos" and "pagamento" would say groceries of anything.
        val history = listOf("CONAD", "COOP", "LIDL", "ESSELUNGA").flatMap { filed("PAGAMENTO POS $it", groceries) }
        assertNull(categoryOf("PAGAMENTO POS DECATHLON", history))
        assertEquals(groceries, categoryOf("PAGAMENTO POS LIDL", history))
        // The same, told by the file alone.
        val young = filed("PAGAMENTO POS CONAD", groceries)
        val file = listOf("PAGAMENTO POS FARMACIA", "PAGAMENTO POS LIBRERIA", "PAGAMENTO POS CONAD")
        assertNull(categoryOf("PAGAMENTO POS DECATHLON", young, file))
    }

    @Test
    fun `an expense learns nothing from the incomes, nor from a category's name`() {
        assertNull(categoryOf("ACME SPA", filed("Acme", salary, type = TransactionType.INCOME)))
        assertNull(categoryOf("CASA DEL CAFFE", emptyList()))
    }
}
