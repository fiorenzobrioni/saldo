package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.database.repository.RoomAccountRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRunner
import com.callbackdev.saldo.core.domain.creditcard.BillingCycleCalculator
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.CreditCardConfig
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.usecase.DeleteFilteredTransactionsUseCase
import com.callbackdev.saldo.core.domain.usecase.SettleCreditCardStatementUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency

/**
 * Deleting movements "keeping the balances" on a credit card, on a real database: the statements
 * still to settle ask for what they asked before, whichever movements went.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class CardCarryOverTest {

    private val eur = Currency.getInstance("EUR")
    private val today = LocalDate.of(2026, 12, 20)
    private val clock = Clock.fixed(today.atTime(10, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    private lateinit var database: SaldoDatabase
    private lateinit var accounts: RoomAccountRepository
    private lateinit var transactions: RoomTransactionRepository
    private lateinit var settle: SettleCreditCardStatementUseCase

    @Before
    fun setUp() {
        database = Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SaldoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = RoomAccountRepository(database.accountDao())
        transactions = RoomTransactionRepository(
            database.transactionDao(),
            database.foreignFlowDao(),
            database.recurrenceCandidateDao(),
        )
        settle = SettleCreditCardStatementUseCase(accounts, transactions, RoomTransactionRunner(database), clock)
    }

    @After
    fun tearDown() = database.close()

    private suspend fun save(account: Account): Account = account.copy(id = accounts.upsert(account))

    private suspend fun movement(from: Account, day: LocalDate, amount: String, to: Account? = null) {
        transactions.upsert(
            Transaction(
                type = if (to == null) TransactionType.EXPENSE else TransactionType.TRANSFER,
                amount = BigDecimal(amount).negate(),
                currency = eur,
                accountId = from.id,
                timestamp = day.atTime(9, 0).toInstant(ZoneOffset.UTC),
                zoneOffset = ZoneOffset.UTC,
                transferAccountId = to?.id,
                transferAmount = to?.let { BigDecimal(amount) },
                transferCurrency = to?.let { eur },
            ),
        )
    }

    /** What the card owes for each open cycle, the running one included, and every balance. */
    private suspend fun figures(card: Account): Pair<List<BigDecimal>, List<BigDecimal>> {
        val config = checkNotNull(card.creditCard)
        val open = listOf(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 31))
            .filter { closing -> config.lastSettledClosing?.let { closing > it } ?: true }
            .map { BillingCycleCalculator.cycleEndingOn(it, config) }
        return settle.statementAmounts(card, open) to accounts.observeAccountsWithBalance().first().map { it.balance }
    }

    private fun assertUnchanged(lastSettled: LocalDate?, matching: (Transaction) -> Boolean) = runBlocking {
        val bank = save(Account("Bank", AccountType.CHECKING, eur, BigDecimal("1000.00")))
        val card = save(
            Account(
                name = "Card",
                type = AccountType.CREDIT_CARD,
                currency = eur,
                initialBalance = BigDecimal("0.00"),
                creditCard = CreditCardConfig(
                    statementClosingDay = 31,
                    paymentDueDay = 15,
                    linkedAccountId = bank.id,
                    lastSettledClosing = lastSettled,
                ),
            ),
        )
        movement(card, LocalDate.of(2026, 9, 10), "100.00")
        movement(card, LocalDate.of(2026, 10, 10), "200.00")
        movement(bank, LocalDate.of(2026, 10, 15), "100.00", to = card)
        movement(card, LocalDate.of(2026, 11, 10), "50.00")
        movement(bank, LocalDate.of(2026, 11, 15), "200.00", to = card)
        movement(card, LocalDate.of(2026, 11, 20), "30.00")
        movement(card, LocalDate.of(2026, 12, 5), "7.00")
        // Paid by hand after the November closing, before it is settled.
        movement(bank, LocalDate.of(2026, 12, 10), "20.00", to = card)
        val before = figures(card)

        DeleteFilteredTransactionsUseCase(accounts, transactions, clock)(
            transactions = transactions.observeTransactions().first().filter(matching),
            preserveBalances = true,
        )

        assertEquals(before, figures(card))
    }

    @Test
    fun `deleting the payments`() =
        assertUnchanged(lastSettled = LocalDate.of(2026, 10, 31)) { it.type == TransactionType.TRANSFER }

    @Test
    fun `deleting the payments of a card never settled by the app`() =
        assertUnchanged(lastSettled = null) { it.type == TransactionType.TRANSFER }

    @Test
    fun `deleting the spending`() =
        assertUnchanged(lastSettled = LocalDate.of(2026, 10, 31)) { it.type == TransactionType.EXPENSE }

    @Test
    fun `deleting everything`() = assertUnchanged(lastSettled = LocalDate.of(2026, 10, 31)) { true }
}
