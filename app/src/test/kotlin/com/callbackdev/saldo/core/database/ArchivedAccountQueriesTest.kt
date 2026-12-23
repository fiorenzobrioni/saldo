package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.database.repository.RoomAccountRepository
import com.callbackdev.saldo.core.database.repository.RoomRecurringRuleRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRunner
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.usecase.GenerateRecurringMovementsUseCase
import com.callbackdev.saldo.core.domain.usecase.ObserveUpcomingMovementsUseCase
import com.callbackdev.saldo.core.domain.usecase.SetAccountArchivedUseCase
import io.mockk.mockk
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

/** An archived account stands still, on a real database: nothing written, announced or forecast on it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ArchivedAccountQueriesTest {

    private val eur = Currency.getInstance("EUR")
    private val today = LocalDate.of(2026, 7, 15)
    private val clock = Clock.fixed(today.atTime(10, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    private lateinit var database: SaldoDatabase
    private lateinit var accounts: RoomAccountRepository
    private lateinit var rules: RoomRecurringRuleRepository
    private lateinit var transactions: RoomTransactionRepository
    private lateinit var generate: GenerateRecurringMovementsUseCase
    private lateinit var setArchived: SetAccountArchivedUseCase

    @Before
    fun setUp() {
        database = Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SaldoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = RoomAccountRepository(database.accountDao())
        rules = RoomRecurringRuleRepository(database.recurringRuleDao())
        transactions = RoomTransactionRepository(
            database.transactionDao(),
            database.foreignFlowDao(),
            database.recurrenceCandidateDao(),
        )
        val runner = RoomTransactionRunner(database)
        generate = GenerateRecurringMovementsUseCase(rules, transactions, runner, clock)
        setArchived = SetAccountArchivedUseCase(accounts, rules, runner, clock)
    }

    @After
    fun tearDown() = database.close()

    private suspend fun account(name: String): Account {
        val account = Account(name = name, type = AccountType.CHECKING, currency = eur, initialBalance = BigDecimal.ZERO)
        return account.copy(id = accounts.upsert(account))
    }

    private suspend fun weeklyRule(from: Account, to: Account? = null): Long = rules.upsert(
        RecurringRule(
            name = "Rule",
            type = if (to == null) TransactionType.EXPENSE else TransactionType.TRANSFER,
            currency = eur,
            accountId = from.id,
            frequency = RecurrenceFrequency.WEEKLY,
            startDate = today.minusWeeks(3),
            amount = BigDecimal("5.00"),
            transferAccountId = to?.id,
            transferAmount = to?.let { BigDecimal("5.00") },
            transferCurrency = to?.let { eur },
        ),
    )

    private suspend fun movement(on: Account, day: LocalDate, isPending: Boolean, to: Account? = null) =
        transactions.upsert(
            Transaction(
                type = if (to == null) TransactionType.EXPENSE else TransactionType.TRANSFER,
                amount = BigDecimal("-5.00"),
                currency = eur,
                accountId = on.id,
                timestamp = day.atTime(12, 0).toInstant(ZoneOffset.UTC),
                zoneOffset = ZoneOffset.UTC,
                transferAccountId = to?.id,
                transferAmount = to?.let { BigDecimal("5.00") },
                transferCurrency = to?.let { eur },
                isPending = isPending,
                hasReminder = !isPending,
            ),
        )

    @Test
    fun `rules using an archived account generate nothing, on either side of a transfer`() = runBlocking {
        val open = account("Open")
        val closed = account("Closed")
        weeklyRule(closed)
        weeklyRule(open, to = closed)
        val running = weeklyRule(open)
        setArchived(closed, archived = true)

        assertEquals(listOf(running), rules.observeRulesInForce().first().map { it.id })
        assertEquals(setOf(running), generate(today).map { it.ruleId }.toSet())
        assertEquals("Every rule stays on file", 3, rules.observeRules().first().size)
    }

    @Test
    fun `a restored account starts again from today, without what it missed`() = runBlocking {
        val closed = account("Closed")
        weeklyRule(closed)
        generate(today)
        setArchived(closed, archived = true)
        generate(today.plusWeeks(2))
        setArchived(closed, archived = false, today = today.plusWeeks(2).plusDays(1))

        val resumed = generate(today.plusWeeks(3))
        assertEquals(listOf(today.plusWeeks(3)), resumed.map { it.date })
    }

    @Test
    fun `restoring on a charge's own day still charges it, and never twice`() = runBlocking {
        val closed = account("Closed")
        weeklyRule(closed)
        generate(today.minusDays(1))
        setArchived(closed, archived = true)
        setArchived(closed, archived = false)

        assertEquals(listOf(today), generate(today).map { it.date })
        setArchived(closed, archived = true)
        setArchived(closed, archived = false)
        assertEquals(emptyList<LocalDate>(), generate(today).map { it.date })
    }

    @Test
    fun `what waits on an archived account is out of sight until it is restored`() = runBlocking {
        val open = account("Open")
        val closed = account("Closed")
        val kept = movement(open, today, isPending = true)
        val hidden = movement(closed, today, isPending = true)
        val hiddenTransfer = movement(open, today, isPending = true, to = closed)
        suspend fun pending() = transactions.observePendingTransactions().first().map { it.id }.toSet()

        setArchived(closed, archived = true)
        assertEquals(setOf(kept), pending())
        setArchived(closed, archived = false)
        assertEquals(setOf(kept, hidden, hiddenTransfer), pending())
    }

    @Test
    fun `future movements are ahead only while one of their accounts is in use`() = runBlocking {
        val open = account("Open")
        val closed = account("Closed")
        val day = today.plusDays(3)
        val own = movement(open, day, isPending = false)
        movement(closed, day, isPending = false)
        val outgoing = movement(closed, day, isPending = false, to = open)
        setArchived(closed, archived = true)

        val upcoming = ObserveUpcomingMovementsUseCase(
            transactions,
            accounts,
            mockk<UserPreferencesRepository>(),
            mockk(),
            clock,
        )
        assertEquals(setOf(own, outgoing), upcoming.movements(today).first().map { it.id }.toSet())
        assertEquals(listOf(own), transactions.getDueReminders(today, day).map { it.id })
    }
}
