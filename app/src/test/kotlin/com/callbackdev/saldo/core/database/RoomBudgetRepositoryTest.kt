package com.callbackdev.saldo.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.database.repository.RoomBudgetRepository
import com.callbackdev.saldo.core.database.repository.RoomTransactionRunner
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetCarryOver
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** The one write path of a budget, on real Room: one per scope, and what happens to its watermarks. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class RoomBudgetRepositoryTest {

    private lateinit var database: SaldoDatabase
    private lateinit var repository: RoomBudgetRepository
    private val overall = Budget(
        categoryId = null,
        amount = BigDecimal("100.00"),
        currency = Currency.getInstance("EUR"),
        carryOver = BudgetCarryOver(LocalDate.of(2026, 6, 1), BigDecimal("-12.50")),
    )

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            SaldoDatabase::class.java,
        ).build()
        repository = RoomBudgetRepository(database.budgetDao(), RoomTransactionRunner(database))
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `saving again replaces the budget and keeps its alerts`() = runBlocking {
        repository.save(overall)
        val id = repository.getBudgets().single().id
        repository.markNotified100(id, LocalDate.of(2026, 7, 1))

        repository.save(overall.copy(amount = BigDecimal("150.00"), carryOver = null))

        val budget = repository.getBudgets().single()
        assertEquals(id, budget.id)
        assertEquals(BigDecimal("150.00"), budget.amount)
        assertNull(budget.carryOver)
        assertEquals(LocalDate.of(2026, 7, 1), budget.lastNotified80Period)
        assertEquals(LocalDate.of(2026, 7, 1), budget.lastNotified100Period)
    }

    @Test
    fun `a new period arms the alerts again`() = runBlocking {
        repository.save(overall)
        repository.markNotified80(repository.getBudgets().single().id, LocalDate.of(2026, 7, 1))

        repository.save(overall.copy(periodRule = BudgetPeriodRule(BudgetPeriodType.MONTH, 27)))

        val budget = repository.getBudgets().single()
        assertEquals(27, budget.periodRule.anchor)
        assertNull(budget.lastNotified80Period)
    }

    @Test
    fun `a budget brought back by undo is itself, only free to alert again`() = runBlocking {
        repository.save(overall)
        val deleted = repository.getBudgets().single().copy(lastNotified80Period = LocalDate.of(2026, 7, 1))
        repository.deleteBudget(deleted.id)

        repository.save(deleted)

        val budget = repository.getBudgets().single()
        assertEquals(overall.carryOver, budget.carryOver)
        assertNull(budget.lastNotified80Period)
    }
}
