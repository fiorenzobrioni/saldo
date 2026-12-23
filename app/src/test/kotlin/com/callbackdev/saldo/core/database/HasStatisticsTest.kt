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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.util.Currency

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class HasStatisticsTest {

    @Test
    fun `only what the statistics count is data, whatever its age`() = runBlocking {
        val database = Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SaldoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val eur = Currency.getInstance("EUR")
        val account = RoomAccountRepository(database.accountDao())
            .upsert(Account("Bank", AccountType.CHECKING, eur, BigDecimal.ZERO))
        val transactions =
            RoomTransactionRepository(database.transactionDao(), database.foreignFlowDao(), database.recurrenceCandidateDao())
        val old = Transaction(
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-5.00"),
            currency = eur,
            accountId = account,
            timestamp = Instant.parse("2019-01-01T10:00:00Z"),
            zoneOffset = ZoneOffset.UTC,
        )
        suspend fun has(currency: String?) =
            transactions.observeHasStatistics(currency?.let(Currency::getInstance)).first()

        transactions.upsert(old.copy(type = TransactionType.ADJUSTMENT))
        transactions.upsert(old.copy(isPending = true))
        transactions.upsert(old.copy(isExcludedFromStats = true))
        assertEquals(false, has(null))

        transactions.upsert(old)
        assertEquals(listOf(true, true, false), listOf(has(null), has("EUR"), has("USD")))
        database.close()
    }
}
