package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetLevel
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategorySpendDayTotal
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Currency

class ObserveBudgetProgressUseCaseTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val usd: Currency = Currency.getInstance("USD")
    private val clock: Clock =
        Clock.fixed(Instant.parse("2026-07-12T09:00:00Z"), ZoneId.of("Europe/Rome"))

    private val today: LocalDate = LocalDate.now(clock)

    private val budgetRepository = mockk<BudgetRepository>()
    private val transactionRepository = mockk<TransactionRepository>()
    private val categoryRepository = mockk<CategoryRepository>()

    private val groceries = Category(
        id = 10L,
        name = "Groceries",
        type = CategoryType.EXPENSE,
        color = 0x66BB6A,
        icon = "cart",
    )
    private val transport = Category(
        id = 11L,
        name = "Transport",
        type = CategoryType.EXPENSE,
        color = 0x111111,
        icon = "bus",
    )

    private fun useCase(
        budgets: List<Budget>,
        totalSpend: BigDecimal = BigDecimal.ZERO,
        categorySpends: List<CategorySpendDayTotal> = emptyList(),
        categories: List<Category> = listOf(groceries, transport),
    ): ObserveBudgetProgressUseCase {
        every { budgetRepository.observeBudgets() } returns flowOf(budgets)
        every {
            transactionRepository.observeSpendByCurrencyDay(any(), any())
        } returns flowOf(listOf(SpendDayTotal(eur, today, totalSpend)))
        every {
            transactionRepository.observeCategorySpendByCurrencyDay(any(), any())
        } returns flowOf(categorySpends)
        every { categoryRepository.observeCategories() } returns flowOf(categories)
        return ObserveBudgetProgressUseCase(
            budgetRepository = budgetRepository,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            clock = clock,
        )
    }

    private fun overall(amount: String) =
        Budget(id = 1L, categoryId = null, amount = BigDecimal(amount), currency = eur)

    private fun forCategory(id: Long, categoryId: Long, amount: String, currency: Currency = eur) =
        Budget(id = id, categoryId = categoryId, amount = BigDecimal(amount), currency = currency)

    @Test
    fun `thresholds are exact on minor units`() = runTest {
        // Signed convention: spend arrives negative from the queries.
        suspend fun levelFor(spend: String): BudgetLevel =
            useCase(budgets = listOf(overall("100.00")), totalSpend = BigDecimal(spend))
                .invoke(eur).first().single().level

        assertEquals(BudgetLevel.UNDER, levelFor("-79.99"))
        assertEquals(BudgetLevel.WARNING, levelFor("-80.00"))
        assertEquals(BudgetLevel.WARNING, levelFor("-99.99"))
        assertEquals(BudgetLevel.OVER, levelFor("-100.00"))
        assertEquals(BudgetLevel.OVER, levelFor("-250.00"))
    }

    @Test
    fun `a refund-only month reads as zero spent, never negative`() = runTest {
        val progress = useCase(
            budgets = listOf(overall("100.00")),
            // Net positive: refunds exceeded expenses this month.
            totalSpend = BigDecimal("25.00"),
        ).invoke(eur).first().single()

        assertEquals(BigDecimal.ZERO, progress.spent)
        assertEquals(0f, progress.fraction)
        assertEquals(BudgetLevel.UNDER, progress.level)
    }

    @Test
    fun `budgets in another currency are not listed`() = runTest {
        val progresses = useCase(
            budgets = listOf(
                overall("100.00"),
                forCategory(id = 2L, categoryId = 10L, amount = "50.00", currency = usd),
            ),
        ).invoke(eur).first()

        assertEquals(listOf(1L), progresses.map { it.budget.id })
    }

    @Test
    fun `overall comes first and categories sort by descending fraction`() = runTest {
        val progresses = useCase(
            budgets = listOf(
                forCategory(id = 2L, categoryId = 10L, amount = "100.00"),
                forCategory(id = 3L, categoryId = 11L, amount = "100.00"),
                overall("500.00"),
            ),
            totalSpend = BigDecimal("-120.00"),
            categorySpends = listOf(
                CategorySpendDayTotal(10L, eur, today, BigDecimal("-20.00")),
                CategorySpendDayTotal(11L, eur, today, BigDecimal("-90.00")),
            ),
        ).invoke(eur).first()

        assertEquals(listOf(1L, 3L, 2L), progresses.map { it.budget.id })
        assertTrue(progresses.first().budget.isOverall)
        assertEquals(transport, progresses[1].category)
    }

    @Test
    fun `equal fractions break the tie by category name, not id`() = runTest {
        // Nothing spent yet, so every fraction is zero: the list must read
        // alphabetically (Groceries before Transport) even though the Transport
        // budget has the lower id.
        val progresses = useCase(
            budgets = listOf(
                forCategory(id = 2L, categoryId = 11L, amount = "100.00"),
                forCategory(id = 3L, categoryId = 10L, amount = "100.00"),
            ),
        ).invoke(eur).first()

        assertEquals(listOf("Groceries", "Transport"), progresses.map { it.category?.name })
        assertEquals(listOf(3L, 2L), progresses.map { it.budget.id })
    }

    @Test
    fun `category spend maps by id and missing spend means zero`() = runTest {
        val progresses = useCase(
            budgets = listOf(forCategory(id = 2L, categoryId = 10L, amount = "80.00")),
            categorySpends = listOf(
                CategorySpendDayTotal(11L, eur, today, BigDecimal("-70.00")),
            ),
        ).invoke(eur).first()

        assertEquals(BigDecimal.ZERO, progresses.single().spent)
        assertEquals(BudgetLevel.UNDER, progresses.single().level)
    }

    @Test
    fun `a budget whose category vanished is skipped`() = runTest {
        val progresses = useCase(
            budgets = listOf(forCategory(id = 2L, categoryId = 99L, amount = "80.00")),
        ).invoke(eur).first()

        assertTrue(progresses.isEmpty())
    }

    @Test
    fun `fraction reports the overshoot instead of capping at one`() = runTest {
        val progress = useCase(
            budgets = listOf(overall("100.00")),
            totalSpend = BigDecimal("-112.00"),
        ).invoke(eur).first().single()

        assertEquals(1.12f, progress.fraction, 0.0001f)
    }

    @Test
    fun `each budget counts only the days of its own period`() = runTest {
        // Sunday July 12th: the week started on Monday the 6th, the month from
        // the 27th on June 27th.
        val rows = listOf(
            CategorySpendDayTotal(10L, eur, LocalDate.of(2026, 6, 28), BigDecimal("-40.00")),
            CategorySpendDayTotal(10L, eur, LocalDate.of(2026, 7, 8), BigDecimal("-5.00")),
            CategorySpendDayTotal(11L, eur, LocalDate.of(2026, 7, 2), BigDecimal("-30.00")),
            CategorySpendDayTotal(11L, eur, LocalDate.of(2026, 7, 8), BigDecimal("-7.00")),
        )
        val progresses = useCase(
            budgets = listOf(
                forCategory(id = 2L, categoryId = 10L, amount = "100.00")
                    .copy(periodRule = BudgetPeriodRule(BudgetPeriodType.MONTH, 27)),
                forCategory(id = 3L, categoryId = 11L, amount = "100.00")
                    .copy(periodRule = BudgetPeriodRule(BudgetPeriodType.WEEK, 1)),
            ),
            categorySpends = rows,
        ).invoke(eur).first().associateBy { it.budget.id }

        assertEquals(BigDecimal("45.00"), progresses.getValue(2L).spent)
        assertEquals(BigDecimal("7.00"), progresses.getValue(3L).spent)
        // One read serves both, from the earliest day any of them needs.
        verify {
            transactionRepository.observeCategorySpendByCurrencyDay(LocalDate.of(2026, 6, 27), today.plusDays(1))
        }
    }
}
