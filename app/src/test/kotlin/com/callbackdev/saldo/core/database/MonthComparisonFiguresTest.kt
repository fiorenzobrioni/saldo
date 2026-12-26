package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.database.repository.RoomAccountRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRepository
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.DashboardWindows
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.rates.ConvertedAggregates
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.feature.dashboard.buildMonthComparison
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
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency

/**
 * The month comparison draws its lines from one query and writes its sentence from another: on a
 * real database the lines must end on the figures of the sentence, and both on those of the
 * statistics (ADR 66), whatever the ledger holds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MonthComparisonFiguresTest {

    private val eur = Currency.getInstance("EUR")
    private val usd = Currency.getInstance("USD")
    private val rates = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 1, 2), BigDecimal("1.1370"))))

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

    private suspend fun account(
        name: String,
        currency: Currency = eur,
        isArchived: Boolean = false,
        isIncludedInBudget: Boolean = true,
    ): Long =
        accounts.upsert(
            Account(
                name = name,
                type = AccountType.CHECKING,
                currency = currency,
                initialBalance = BigDecimal.ZERO,
                isArchived = isArchived,
                isIncludedInBudget = isIncludedInBudget,
            ),
        )

    private suspend fun write(
        accountId: Long,
        day: LocalDate,
        amount: String,
        currency: Currency = eur,
        change: Transaction.() -> Transaction = { this },
    ) = transactions.upsert(
        Transaction(
            type = TransactionType.EXPENSE,
            amount = BigDecimal(amount),
            currency = currency,
            accountId = accountId,
            timestamp = day.atTime(12, 0).toInstant(ZoneOffset.UTC),
            zoneOffset = ZoneOffset.UTC,
        ).change(),
    )

    /** July and June alike, day by day: every kind of movement the spend counts or leaves out. */
    private suspend fun seed() {
        val main = account("Main")
        val dollars = account("Dollars", usd)
        val closed = account("Closed", isArchived = true)
        val unbudgeted = account("Out of the budget", isIncludedInBudget = false)
        for (month in listOf(6, 7)) {
            for (day in listOf(1, 9, 15, 30)) {
                val date = LocalDate.of(2026, month, day)
                write(main, date, "-${month * day}.35")
                write(dollars, date, "-${day + month}.17", usd)
                write(main, date, "-2.00") { copy(isExcludedFromStats = true, counterparty = "Luca") }
                write(main, date, "-50.00") { copy(isPending = true) }
                write(closed, date, "-70.00")
                write(main, date, "4.00") { copy(type = TransactionType.INCOME, isRefund = true) }
                write(main, date, "100.00") { copy(type = TransactionType.INCOME) }
                write(main, date, "30.00") {
                    copy(type = TransactionType.INCOME, isExcludedFromStats = true, counterparty = "Luca")
                }
                write(unbudgeted, date, "-3.00")
            }
        }
    }

    private suspend fun assertLinesEndOnTheFigures(today: LocalDate, rates: RateTable) {
        val windows = DashboardWindows.around(today)
        val totals = ConvertedAggregates.mergeDashboardTotals(
            transactions.observeDashboardTotals(windows, eur).first(),
            transactions.observeForeignDashboardFlows(windows, eur).first(),
            eur,
            rates,
        ).value
        val lines = buildMonthComparison(
            transactions.observeStatsSpendByCurrencyDay(windows.previousStart, windows.todayEnd).first(),
            eur,
            today,
            rates,
        )
        val sameDay = minOf(today.dayOfMonth, lines.previous.size)
        assertEquals(totals.monthToDateSpend.setScale(2), lines.current.last().setScale(2))
        assertEquals(totals.previousMonthToDateSpend.setScale(2), lines.previous[sameDay - 1].setScale(2))
    }

    @Test
    fun `the lines end on the figures of the sentence`() = runBlocking {
        seed()
        for (today in listOf(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 15), LocalDate.of(2026, 7, 31))) {
            assertLinesEndOnTheFigures(today, RateTable.EMPTY)
            assertLinesEndOnTheFigures(today, rates)
        }
    }

    @Test
    fun `the month on the dashboard is the month in the statistics`() = runBlocking {
        seed()
        for (today in listOf(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 15), LocalDate.of(2026, 7, 31))) {
            val windows = DashboardWindows.around(today)
            for (table in listOf(RateTable.EMPTY, rates)) {
                val dashboard = ConvertedAggregates.mergeDashboardTotals(
                    transactions.observeDashboardTotals(windows, eur).first(),
                    transactions.observeForeignDashboardFlows(windows, eur).first(),
                    eur,
                    table,
                ).value.month
                val statistics = ConvertedAggregates.mergeMonthlyTotals(
                    transactions.observeMonthlyTotals(windows.monthStart, windows.todayEnd, eur).first(),
                    transactions.observeForeignMonthlyTotals(windows.monthStart, windows.todayEnd, eur).first(),
                    eur,
                    table,
                ).value.single()
                assertEquals(statistics.expense.setScale(2), dashboard.spend.setScale(2))
                assertEquals(statistics.income.setScale(2), dashboard.income.setScale(2))
            }
        }
    }
}
