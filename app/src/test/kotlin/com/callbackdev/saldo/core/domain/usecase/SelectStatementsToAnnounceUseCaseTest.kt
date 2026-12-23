package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.creditcard.BillingCycle
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** The worker finds an unpaid statement every day; the user hears of it once. */
class SelectStatementsToAnnounceUseCaseTest {

    private val stored = MutableStateFlow(emptySet<String>())
    private val select = SelectStatementsToAnnounceUseCase(
        mockk<UserPreferencesRepository> {
            every { notifiedStatements } returns stored
            coEvery { setNotifiedStatements(any()) } answers { stored.value = firstArg() }
        },
    )

    private fun statement(card: Long, month: Int, autoPosted: Boolean = false) = DueStatement(
        accountId = card,
        cardName = "Card $card",
        amount = BigDecimal("40.00"),
        currency = Currency.getInstance("EUR"),
        cycle = BillingCycle(
            start = LocalDate.of(2026, month, 1),
            closing = LocalDate.of(2026, month, 28),
            paymentDue = LocalDate.of(2026, month + 1, 15),
        ),
        autoPosted = autoPosted,
    )

    @Test
    fun `a waiting statement is announced once, whatever its amount becomes`() = runTest {
        val waiting = statement(card = 1, month = 6)
        assertEquals(listOf(waiting), select(listOf(waiting)))
        assertEquals(emptyList<DueStatement>(), select(listOf(waiting)))
        assertEquals(emptyList<DueStatement>(), select(listOf(waiting.copy(amount = BigDecimal("55.00")))))
    }

    @Test
    fun `the next cycle and another card are news of their own`() = runTest {
        val june = statement(card = 1, month = 6)
        select(listOf(june))
        val july = statement(card = 1, month = 7)
        val other = statement(card = 2, month = 6)
        assertEquals(listOf(july, other), select(listOf(june, july, other)))
    }

    @Test
    fun `a paid statement is forgotten`() = runTest {
        select(listOf(statement(card = 1, month = 6)))
        select(emptyList())
        assertEquals(emptySet<String>(), stored.value)
    }

    @Test
    fun `a statement charged by itself is always announced`() = runTest {
        val posted = statement(card = 1, month = 6, autoPosted = true)
        assertEquals(listOf(posted), select(listOf(posted)))
        assertEquals(emptySet<String>(), stored.value)
    }
}
