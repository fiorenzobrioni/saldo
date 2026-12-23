package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.creditcard.BillingCycle
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.CreditCardConfig
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Currency

/** A statement is offered only when paying it would do something. */
class ObserveDueStatementsUseCaseTest {

    private val eur = Currency.getInstance("EUR")
    private val clock = Clock.fixed(Instant.parse("2026-07-21T10:00:00Z"), ZoneId.of("Europe/Rome"))
    private val accountRepository = mockk<AccountRepository>()
    private val settleStatement = mockk<SettleCreditCardStatementUseCase> {
        coEvery { statementAmounts(any(), any()) } answers {
            secondArg<List<BillingCycle>>().map { BigDecimal("40.00") }
        }
    }

    private val card = Account(
        id = 1L,
        name = "Card",
        type = AccountType.CREDIT_CARD,
        currency = eur,
        initialBalance = BigDecimal.ZERO,
        creditCard = CreditCardConfig(
            statementClosingDay = 5,
            paymentDueDay = 20,
            linkedAccountId = 2L,
            // Still open: the cycle closed on 5 June, charged on 20 July.
            lastSettledClosing = LocalDate.of(2026, 5, 5),
        ),
    )

    private fun checking(currency: Currency, isArchived: Boolean = false) = Account(
        id = 2L,
        name = "Checking",
        type = AccountType.CHECKING,
        currency = currency,
        isArchived = isArchived,
        initialBalance = BigDecimal.ZERO,
    )

    private suspend fun due(vararg accounts: Account): List<Long> {
        every { accountRepository.observeAccountsWithBalance() } returns
            flowOf(accounts.map { AccountWithBalance(it, BigDecimal.ZERO) })
        return ObserveDueStatementsUseCase(accountRepository, settleStatement, clock)().first().map { it.accountId }
    }

    @Test
    fun `a statement with an account to pay it from is offered`() = runTest {
        assertEquals(listOf(1L), due(card, checking(eur)))
    }

    @Test
    fun `with the linked account gone, archived or in another currency there is nothing to press`() = runTest {
        assertTrue(due(card).isEmpty())
        assertTrue(due(card, checking(eur, isArchived = true)).isEmpty())
        assertTrue(due(card, checking(Currency.getInstance("USD"))).isEmpty())
    }
}
