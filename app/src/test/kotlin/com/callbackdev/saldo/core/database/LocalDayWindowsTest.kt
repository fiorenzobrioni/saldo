package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.database.entity.AccountEntity
import com.callbackdev.saldo.core.database.entity.CategoryEntity
import com.callbackdev.saldo.core.database.entity.TagEntity
import com.callbackdev.saldo.core.database.entity.TransactionTagCrossRef
import com.callbackdev.saldo.core.database.repository.RoomTransactionRepository
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.DashboardWindows
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.model.localDate
import kotlinx.coroutines.flow.Flow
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

/**
 * A movement counts in the period of the day it is listed under, wherever it
 * was written (ADR 7). The figures once asked for a range of instants in the
 * device's current zone, so an expense written in New York on the evening of
 * October 31st was listed in October and counted in November once back in Rome.
 *
 * Real Room on the JVM, through the repository, so the CI runs it: every
 * windowed figure is asked for October and for November, on a ledger whose
 * only movements sit on the far side of the month border in UTC.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LocalDayWindowsTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val usd: Currency = Currency.getInstance("USD")
    private val october = LocalDate.of(2026, 10, 1)
    private val november = LocalDate.of(2026, 11, 1)
    private val december = LocalDate.of(2026, 12, 1)

    private lateinit var database: SaldoDatabase
    private lateinit var repository: RoomTransactionRepository
    private var accountId = 0L
    private var categoryId = 0L
    private var tagId = 0L

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SaldoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomTransactionRepository(
            database.transactionDao(),
            database.foreignFlowDao(),
            database.recurrenceCandidateDao(),
        )
        accountId = database.accountDao().insert(
            AccountEntity(name = "acc", type = AccountType.CHECKING, currency = "EUR", initialBalanceMinor = 0L),
        )
        categoryId = database.categoryDao().insert(
            CategoryEntity(name = "Dining", type = CategoryType.EXPENSE, color = 0xEF5350, icon = "restaurant"),
        )
        tagId = database.tagDao().insert(TagEntity(name = "Holiday"))
        for (currency in listOf(eur, usd)) {
            // 21:00 on October 31st in New York: November 1st, 01:00 UTC.
            write("-10.00", currency, LocalDateTime.of(2026, 10, 31, 21, 0), ZoneOffset.ofHours(-4))
            // 08:00 on November 1st in Tokyo: October 31st, 23:00 UTC.
            write("-7.00", currency, LocalDateTime.of(2026, 11, 1, 8, 0), ZoneOffset.ofHours(9))
        }
    }

    @After
    fun tearDown() = database.close()

    private suspend fun write(amount: String, currency: Currency, at: LocalDateTime, offset: ZoneOffset) {
        val id = repository.upsert(
            Transaction(
                type = TransactionType.EXPENSE,
                amount = BigDecimal(amount),
                currency = currency,
                accountId = accountId,
                timestamp = at.toInstant(offset),
                zoneOffset = offset,
                categoryId = categoryId,
            ),
        )
        database.tagDao().insertCrossRef(TransactionTagCrossRef(id, tagId))
    }

    /** Asks [figure] for each month: October holds the New York expense only, November the Tokyo one. */
    private fun assertMonths(name: String, figure: suspend (LocalDate, LocalDate) -> BigDecimal) = runBlocking {
        assertEquals("$name, October", BigDecimal("-10.00"), figure(october, november))
        assertEquals("$name, November", BigDecimal("-7.00"), figure(november, december))
    }

    private suspend fun <T> Flow<List<T>>.only(): T = first().single()

    @Test
    fun `the list and every figure put a movement in the same month`() {
        assertMonths("list") { start, end ->
            repository.observeTransactionsBetween(start, end).first().single { it.currency == eur }
                .also { assertTrue(it.localDate >= start && it.localDate < end) }
                .amount
        }
        assertMonths("categories") { s, e -> repository.observeCategoryTotals(s, e, eur).only().total }
        assertMonths("accounts") { s, e -> repository.observeAccountSpendTotals(s, e, eur).only().total }
        assertMonths("months") { s, e -> repository.observeMonthlyTotals(s, e, eur).only().expense }
    }

    @Test
    fun `the monthly recap follows the same days`() {
        assertMonths("totals") { s, e -> repository.getStatsPeriodTotals(s, e, eur).expense }
        assertMonths("categories") { s, e -> repository.getCategoryTotals(s, e, eur).single().total }
        assertMonths("biggest expense") { s, e -> repository.getBiggestExpense(s, e, eur)!!.amount }
        assertMonths("daily activity") { s, e -> repository.getDailyActivity(s, e, eur).single().spend }
    }

    @Test
    fun `the converted figures follow the same days`() = runBlocking {
        assertMonths("categories") { s, e -> repository.observeForeignCategoryTotals(s, e, eur).only().total }
        assertMonths("accounts") { s, e -> repository.observeForeignAccountSpendTotals(s, e, eur).only().total }
        assertMonths("months") { s, e -> repository.observeForeignMonthlyTotals(s, e, eur).only().expense }
        assertMonths("budget") { s, e ->
            repository.observeSpendByCurrencyDay(s, e).first().map { it.total }.distinct().single()
        }
        assertMonths("month comparison") { s, e ->
            repository.observeStatsSpendByCurrencyDay(s, e).first().map { it.total }.distinct().single()
        }
        assertMonths("tags") { s, e ->
            repository.observeTagSpendByCurrencyDay(s, e).first().filter { it.tagId == tagId }
                .map { it.spend.total }.distinct().single()
        }
        assertMonths("daily pace") { s, e ->
            repository.observeOccasionalSpendByCurrencyDay(s, e).first().map { it.total }.distinct().single()
        }
        assertMonths("budget, one shot") { s, e ->
            repository.getSpendByCurrencyDay(s, e).single { it.currency == usd }.total
        }
        assertMonths("category budgets") { s, e ->
            repository.observeCategorySpendByCurrencyDay(s, e).first().single { it.currency == usd }.total
        }
        assertMonths("category budgets, one shot") { s, e ->
            repository.getCategorySpendByCurrencyDay(s, e).single { it.currency == usd }.total
        }
        assertEquals(1, repository.observeOtherCurrencyCount(october, november, eur).first())
        assertEquals(1, repository.observeOtherCurrencyCounts(october, november, eur).only().count)
    }

    @Test
    fun `the card statement closes on the movement's own day`() {
        assertMonths("charges") { s, e ->
            // The statement sums the account whole, whatever the row's currency: both rows of the month.
            repository.sumOwnMovements(accountId, s, e, eur).divide(BigDecimal(2))
        }
    }

    @Test
    fun `an open window takes the whole ledger`() = runBlocking {
        // What the card statement asks for: from the first movement to the last.
        assertEquals(
            BigDecimal("-34.00"),
            repository.sumOwnMovements(accountId, LocalDate.MIN, LocalDate.MAX, eur),
        )
    }

    @Test
    fun `the dashboard cards follow the same days`() = runBlocking {
        val lastOfOctober = DashboardWindows.around(LocalDate.of(2026, 10, 31))
        val firstOfNovember = DashboardWindows.around(november)

        val atOctober = repository.observeDashboardTotals(lastOfOctober, eur).first()
        assertEquals(BigDecimal("-10.00"), atOctober.today.spend)
        assertEquals(BigDecimal("-10.00"), atOctober.month.spend)

        val atNovember = repository.observeDashboardTotals(firstOfNovember, eur).first()
        assertEquals(BigDecimal("-7.00"), atNovember.today.spend)
        assertEquals(BigDecimal("-7.00"), atNovember.month.spend)
        // Through October 1st only: the New York expense is dated the 31st.
        assertEquals(0, atNovember.previousMonthToDateSpend.signum())

        val foreign = repository.observeForeignDashboardFlows(firstOfNovember, eur).first()
        assertEquals(BigDecimal("-7.00"), foreign.single { it.day == firstOfNovember.todayStart }.today.spend)
        assertEquals(0, foreign.single { it.day == lastOfOctober.todayStart }.month.spend.signum())
    }
}
