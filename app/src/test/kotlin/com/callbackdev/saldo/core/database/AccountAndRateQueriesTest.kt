package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.database.repository.RoomAccountRepository
import com.callbackdev.saldo.core.database.repository.RoomBudgetRepository
import com.callbackdev.saldo.core.database.repository.RoomExchangeRateRepository
import com.callbackdev.saldo.core.database.repository.RoomRecurringRuleRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRunner
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.CreditCardConfig
import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.usecase.AdjustBalanceUseCase
import com.callbackdev.saldo.core.domain.usecase.DeleteFilteredTransactionsUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Currency

/**
 * Behaviours that live between a use case and the queries under it, on a real
 * database: today's balance with future movements around, the account deletion
 * guard and the currencies whose rates are loaded.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AccountAndRateQueriesTest {

    private val eur = Currency.getInstance("EUR")
    private val usd = Currency.getInstance("USD")
    private val today = LocalDate.of(2026, 7, 15)
    private val clock = Clock.fixed(Instant.parse("2026-07-15T10:00:00Z"), ZoneId.of("Europe/Rome"))

    private lateinit var database: SaldoDatabase
    private lateinit var accounts: RoomAccountRepository
    private lateinit var transactions: RoomTransactionRepository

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
    }

    @After
    fun tearDown() = database.close()

    private suspend fun account(name: String, initial: String) = accounts.upsert(
        Account(name = name, type = AccountType.CHECKING, currency = eur, initialBalance = BigDecimal(initial)),
    )

    private suspend fun expense(accountId: Long, amount: String, day: LocalDate): Transaction {
        val transaction = Transaction(
            type = TransactionType.EXPENSE,
            amount = BigDecimal(amount),
            currency = eur,
            accountId = accountId,
            timestamp = day.atTime(12, 0).toInstant(ZoneOffset.UTC),
            zoneOffset = ZoneOffset.UTC,
        )
        return transaction.copy(id = transactions.upsert(transaction))
    }

    /** Today's balance and the one with every future movement in. */
    private suspend fun balances(accountId: Long): Pair<BigDecimal, BigDecimal> {
        val item = accounts.observeAccountsWithBalanceAsOfToday(today.plusDays(1).toEpochDay()).first()
            .single { it.account.id == accountId }
        return (item.balanceAsOfToday ?: item.balance) to item.balance
    }

    @Test
    fun `adjusting to the real balance leaves today on it and keeps the future expense`() = runBlocking {
        val id = account("Checking", "1000.00")
        expense(id, "-100.00", today.plusDays(5))

        AdjustBalanceUseCase(accounts, transactions, clock)(id, BigDecimal("980.00"))

        assertEquals(BigDecimal("980.00") to BigDecimal("880.00"), balances(id))
    }

    @Test
    fun `deleting while keeping balances moves neither today's nor the final one`() = runBlocking {
        val id = account("Checking", "100.00")
        val deleted = listOf(
            expense(id, "-50.00", today.minusDays(2)),
            expense(id, "-30.00", today.plusDays(3)),
        )
        val before = balances(id)
        assertEquals(BigDecimal("50.00") to BigDecimal("20.00"), before)

        DeleteFilteredTransactionsUseCase(accounts, transactions, clock)(deleted, preserveBalances = true)

        assertEquals(before, balances(id))
    }

    @Test
    fun `an account a rule transfers into counts as used`() = runBlocking {
        val source = account("Checking", "0.00")
        val destination = account("Savings", "0.00")
        val rules = RoomRecurringRuleRepository(database.recurringRuleDao())
        rules.upsert(
            RecurringRule(
                name = "Piggy bank",
                type = TransactionType.TRANSFER,
                currency = eur,
                accountId = source,
                frequency = RecurrenceFrequency.MONTHLY,
                startDate = today,
                amount = BigDecimal("100.00"),
                transferAccountId = destination,
                transferAmount = BigDecimal("100.00"),
                transferCurrency = eur,
            ),
        )

        assertEquals(1, rules.countForAccount(source))
        assertEquals(1, rules.countForAccount(destination))
    }

    @Test
    fun `rates are loaded for the chosen primary currency and for the budgets`() = runBlocking {
        account("Checking", "10.00")
        val rates = RoomExchangeRateRepository(database.exchangeRateDao())
        rates.store(listOf(ExchangeRate("USD", today, BigDecimal("1.1")), ExchangeRate("CHF", today, BigDecimal("0.9"))))

        assertFalse(rates.observeRateTable().first().covers("USD"))
        val chosen = rates.observeRateTable(primaryOverride = usd).first()
        assertTrue(chosen.covers("USD"))
        assertFalse(chosen.covers("CHF"))

        RoomBudgetRepository(database.budgetDao(), RoomTransactionRunner(database)).save(
            Budget(categoryId = null, amount = BigDecimal("500.00"), currency = usd),
        )
        assertTrue(rates.observeRateTable().first().covers("USD"))
    }

    @Test
    fun `deleting an account clears it from the card it paid for`() = runBlocking {
        val checking = account("Checking", "0.00")
        val other = account("Other", "0.00")
        suspend fun card(linked: Long) = accounts.upsert(
            Account(
                name = "Card",
                type = AccountType.CREDIT_CARD,
                currency = eur,
                initialBalance = BigDecimal.ZERO,
                creditCard = CreditCardConfig(statementClosingDay = 5, paymentDueDay = 20, linkedAccountId = linked),
            ),
        )
        val orphaned = card(checking)
        val untouched = card(other)

        accounts.delete(accounts.getAccount(checking)!!)

        assertEquals(null, accounts.getAccount(checking))
        assertEquals(null, accounts.getAccount(orphaned)?.creditCard?.linkedAccountId)
        assertEquals(other, accounts.getAccount(untouched)?.creditCard?.linkedAccountId)
    }
}
