package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.database.repository.RoomAccountRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRepository
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.rates.ConvertedAggregates
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.usecase.GetMonthlyRecapUseCase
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
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Currency

/**
 * The promise of the recap: the same month, on the same ledger, reads the same
 * in the recap and in the Statistics, converted movements included.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MonthlyRecapConversionTest {

    private val eur = Currency.getInstance("EUR")
    private val month = YearMonth.of(2026, 6)
    private val currencies = listOf("EUR", "USD", "GBP", "JPY", "ARS").map(Currency::getInstance)
    private val rates = RateTable.of(
        (0L until 90L).flatMap { offset ->
            val day = LocalDate.of(2026, 4, 1).plusDays(offset)
            listOf(
                ExchangeRate("USD", day, BigDecimal("1.1${offset % 10}37")),
                ExchangeRate("GBP", day, BigDecimal("0.8${offset % 10}21")),
                ExchangeRate("JPY", day, BigDecimal("16${offset % 10}.43")),
            )
        },
    )

    private lateinit var database: SaldoDatabase
    private lateinit var repository: RoomTransactionRepository

    @Before
    fun setUp() = runBlocking {
        database = Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SaldoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomTransactionRepository(
            database.transactionDao(),
            database.foreignFlowDao(),
            database.recurrenceCandidateDao(),
        )
        val account = RoomAccountRepository(database.accountDao()).upsert(
            Account(name = "a", type = AccountType.CASH, currency = eur, initialBalance = BigDecimal.ZERO),
        )
        // A spread of every kind of row the statistics tell apart, over three months.
        repeat(ROWS) { index -> repository.upsert(movement(index, account)) }
    }

    @After
    fun tearDown() = database.close()

    private fun movement(index: Int, account: Long): Transaction {
        val currency = currencies[index % currencies.size]
        val isIncome = index % 4 == 0
        val minor = (index * 7919L) % 9_000 + 1
        val amount = BigDecimal.valueOf(minor, currency.defaultFractionDigits)
        // Eighteen days shared by many rows, so buckets hold more than one.
        val day = LocalDate.of(2026, 5, 20).plusDays((index * 5L) % 54)
        return Transaction(
            type = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE,
            amount = if (isIncome) amount else amount.negate(),
            currency = currency,
            accountId = account,
            timestamp = day.atTime(23, 30).toInstant(ZoneOffset.ofHours(-5)),
            zoneOffset = ZoneOffset.ofHours(-5),
            isRefund = isIncome && index % 8 == 0,
            isExcludedFromStats = index % 11 == 0,
            isPending = index % 13 == 0,
        )
    }

    @Test
    fun `the recap and the statistics agree to the cent`() = runBlocking {
        val start = month.atDay(1)
        val end = month.plusMonths(1).atDay(1)

        val recap = GetMonthlyRecapUseCase(repository)(month, eur, rates)

        // What StatsViewModel computes for the month's bars and for the ring.
        val bars = ConvertedAggregates.mergeMonthlyTotals(
            repository.observeMonthlyTotals(start, end, eur).first(),
            repository.observeForeignMonthlyTotals(start, end, eur).first(),
            eur,
            rates,
        ).value.single()
        val ring = ConvertedAggregates.mergeCategoryTotals(
            repository.observeCategoryTotals(start, end, eur).first(),
            repository.observeForeignCategoryTotals(start, end, eur).first(),
            eur,
            rates,
        ).value.single()
        val foreignCounts = repository.observeOtherCurrencyCounts(start, end, eur).first()
            .associate { it.currencyCode to it.count }
        val ownCount = repository.getDailyActivity(start, end, eur).sumOf { it.count }

        assertEquals(bars.expense.negate(), recap.expenseTotal)
        assertEquals(bars.income, recap.incomeTotal)
        assertEquals(ring.total.negate(), recap.topCategories.single().amount)
        assertEquals(foreignCounts.getValue("ARS"), recap.leftOutCount)
        assertEquals(ownCount + foreignCounts.filterKeys { it != "ARS" }.values.sum(), recap.movementCount)
    }

    private companion object {
        const val ROWS = 600
    }
}
