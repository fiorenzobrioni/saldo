package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetCarryOver
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.ExchangeRateRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRunner
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Currency

/** Where a carry-over starts from when a budget is saved (ADR 59). */
class SaveBudgetUseCaseTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val clock: Clock = Clock.fixed(Instant.parse("2026-07-12T09:00:00Z"), ZoneId.of("Europe/Rome"))
    private val month = BudgetPeriodRule()

    private val budgetRepository = mockk<BudgetRepository>()
    private val transactionRepository = mockk<TransactionRepository>()
    private val userPreferences = mockk<UserPreferencesRepository>()
    private val exchangeRateRepository = mockk<ExchangeRateRepository>()

    /** June 1st, 100.00 a month, 40.00 spent in June: 60.00 carried into July. */
    private val carrying = Budget(
        id = 3L,
        categoryId = null,
        amount = BigDecimal("100.00"),
        currency = eur,
        carryOver = BudgetCarryOver(since = LocalDate.of(2026, 6, 1)),
    )

    private suspend fun saved(
        existing: Budget?,
        amount: String = "100.00",
        rule: BudgetPeriodRule = month,
        carryOver: Boolean = true,
    ): Budget {
        val saved = slot<Budget>()
        coEvery { budgetRepository.getBudgets() } returns listOfNotNull(existing)
        coEvery { budgetRepository.save(capture(saved)) } returns Unit
        coEvery { transactionRepository.getSpendByCurrencyDay(any(), any()) } returns
            listOf(SpendDayTotal(eur, LocalDate.of(2026, 6, 10), BigDecimal("-40.00")))
        every { userPreferences.currencyConversionEnabled } returns flowOf(false)
        val useCase = SaveBudgetUseCase(
            budgetRepository = budgetRepository,
            getBudgetProgress = GetBudgetProgressUseCase(
                transactionRepository,
                userPreferences,
                exchangeRateRepository,
            ),
            transactionRunner = object : TransactionRunner {
                override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
            },
            clock = clock,
        )
        useCase(null, BigDecimal(amount), eur, rule, carryOver)
        return saved.captured
    }

    @Test
    fun `switched on, it starts from the current period with nothing carried`() = runTest {
        val expected = BudgetCarryOver(since = LocalDate.of(2026, 7, 1))
        assertEquals(expected, saved(existing = null).carryOver)
        assertEquals(expected, saved(existing = carrying.copy(carryOver = null)).carryOver)
    }

    @Test
    fun `switched off, nothing of it stays`() = runTest {
        assertNull(saved(existing = carrying, carryOver = false).carryOver)
    }

    @Test
    fun `saved without a change, it stays where it was`() = runTest {
        // The same amount at another scale is not a change.
        assertEquals(carrying.carryOver, saved(existing = carrying, amount = "100").carryOver)
    }

    @Test
    fun `a new cap keeps what the old one had left`() = runTest {
        // Worked out again with 150.00, June would leave 110.00 nobody ever had.
        val carryOver = saved(existing = carrying, amount = "150.00").carryOver!!
        assertEquals(LocalDate.of(2026, 7, 1), carryOver.since)
        assertEquals(BigDecimal("60.00"), carryOver.opening)
    }

    @Test
    fun `a cap mistyped and put right gives back the whole overspend`() = runTest {
        // 400.00 overspent before July leave 100.00 of July's 500.00.
        val overspent = carrying.copy(
            amount = BigDecimal("500.00"),
            carryOver = BudgetCarryOver(since = LocalDate.of(2026, 7, 1), opening = BigDecimal("-400.00")),
        )
        val mistyped = saved(existing = overspent, amount = "50.00")
        assertEquals(overspent.carryOver, mistyped.carryOver)
        assertEquals(overspent.carryOver, saved(existing = mistyped, amount = "500.00").carryOver)
    }

    @Test
    fun `a new period starts again from zero`() = runTest {
        val weekly = BudgetPeriodRule(BudgetPeriodType.WEEK, 1)
        val budget = saved(existing = carrying, rule = weekly)
        assertEquals(weekly, budget.periodRule)
        assertEquals(BudgetCarryOver(since = LocalDate.of(2026, 7, 6)), budget.carryOver)
    }
}
