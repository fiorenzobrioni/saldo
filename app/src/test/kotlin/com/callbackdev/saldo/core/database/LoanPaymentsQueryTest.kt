package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.database.repository.RoomAccountRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRepository
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Currency

/** What counts as an installment (ADR 33), on a real database, and that no spend figure holds one. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LoanPaymentsQueryTest {

    private val eur = Currency.getInstance("EUR")
    private val november = LocalDate.of(2026, 11, 1)
    private val december = LocalDate.of(2026, 12, 1)

    private lateinit var database: SaldoDatabase
    private lateinit var accounts: RoomAccountRepository
    private lateinit var transactions: RoomTransactionRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SaldoDatabase::class.java).allowMainThreadQueries().build()
        accounts = RoomAccountRepository(database.accountDao())
        transactions = RoomTransactionRepository(
            database.transactionDao(),
            database.foreignFlowDao(),
            database.recurrenceCandidateDao(),
        )
    }

    @After
    fun tearDown() = database.close()

    private suspend fun account(type: AccountType, isArchived: Boolean = false) = accounts.upsert(
        Account(
            name = type.name,
            type = type,
            currency = eur,
            initialBalance = BigDecimal.ZERO,
            isIncludedInTotal = type != AccountType.LOAN,
            isArchived = isArchived,
        ),
    )

    private suspend fun transfer(
        from: Long,
        to: Long,
        amount: String,
        at: LocalDateTime = LocalDateTime.of(2026, 11, 20, 12, 0),
        offset: ZoneOffset = ZoneOffset.UTC,
        isPending: Boolean = false,
    ) = transactions.upsert(
        Transaction(
            type = TransactionType.TRANSFER,
            amount = BigDecimal(amount).negate(),
            currency = eur,
            accountId = from,
            timestamp = at.toInstant(offset),
            zoneOffset = offset,
            transferAccountId = to,
            transferAmount = BigDecimal(amount),
            transferCurrency = eur,
            isPending = isPending,
        ),
    )

    @Test
    fun `only confirmed transfers into a loan from outside the loans are installments`() = runBlocking {
        val checking = account(AccountType.CHECKING)
        val savings = account(AccountType.SAVINGS)
        val loan = account(AccountType.LOAN)
        val paidOff = account(AccountType.LOAN, isArchived = true)
        transfer(checking, loan, "700.00")
        transfer(checking, paidOff, "50.00")
        transfer(checking, savings, "200.00")
        transfer(loan, checking, "5000.00")
        transfer(loan, paidOff, "900.00")
        transfer(checking, loan, "700.00", isPending = true)

        val days = transactions.observeLoanPaymentsByCurrencyDay(november, december).first()
        assertEquals(listOf(SpendDayTotal(eur, LocalDate.of(2026, 11, 20), BigDecimal("-750.00"))), days)
        // ADR 8 stands: the statistics know nothing of them.
        assertTrue(transactions.observeStatsSpendByCurrencyDay(november, december).first().isEmpty())
        assertTrue(transactions.observeMonthlyTotals(november, december, eur).first().isEmpty())
    }

    @Test
    fun `an installment belongs to its own local day`() = runBlocking {
        val checking = account(AccountType.CHECKING)
        val loan = account(AccountType.LOAN)
        // 21:00 on the 30th in New York is December in UTC.
        transfer(checking, loan, "10.00", LocalDateTime.of(2026, 11, 30, 21, 0), ZoneOffset.ofHours(-4))
        assertEquals(1, transactions.observeLoanPaymentsByCurrencyDay(november, december).first().size)
        assertTrue(
            transactions.observeLoanPaymentsByCurrencyDay(december, december.plusMonths(1)).first().isEmpty(),
        )
    }
}
