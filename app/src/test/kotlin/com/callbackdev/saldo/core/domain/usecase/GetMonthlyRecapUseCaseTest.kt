package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.CategoryTotal
import com.callbackdev.saldo.core.domain.model.DailyActivity
import com.callbackdev.saldo.core.domain.model.RecapBusiestDay
import com.callbackdev.saldo.core.domain.model.RecapOriginalAmount
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.model.StatsPeriodTotals
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Currency

class GetMonthlyRecapUseCaseTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val month: YearMonth = YearMonth.of(2026, 6)

    private val repository = mockk<TransactionRepository>()
    private val useCase = GetMonthlyRecapUseCase(repository)

    private fun stub(
        totals: StatsPeriodTotals = StatsPeriodTotals(BigDecimal.ZERO, BigDecimal.ZERO),
        categoryTotals: List<CategoryTotal> = emptyList(),
        activity: List<DailyActivity> = emptyList(),
        biggestExpense: Transaction? = null,
        recurringSpend: BigDecimal = BigDecimal.ZERO,
        previousTotals: StatsPeriodTotals = StatsPeriodTotals(BigDecimal.ZERO, BigDecimal.ZERO),
        previousCategoryTotals: List<CategoryTotal> = emptyList(),
        loanDays: List<SpendDayTotal> = emptyList(),
    ) {
        val monthStart = month.atDay(1)
        coEvery { repository.getStatsPeriodTotals(monthStart, any(), eur) } returns totals
        coEvery { repository.getCategoryTotals(monthStart, any(), eur) } returns categoryTotals
        coEvery { repository.getDailyActivity(any(), any(), eur) } returns activity
        coEvery { repository.getBiggestExpense(any(), any(), eur) } returns biggestExpense
        coEvery { repository.getRecurringSpendTotal(any(), any(), eur) } returns recurringSpend
        every { repository.observeLoanPaymentsByCurrencyDay(monthStart, any()) } returns flowOf(loanDays)
        val previousStart = month.minusMonths(1).atDay(1)
        coEvery { repository.getStatsPeriodTotals(previousStart, monthStart, eur) } returns previousTotals
        coEvery { repository.getCategoryTotals(previousStart, monthStart, eur) } returns previousCategoryTotals
    }

    private fun expense(
        id: Long,
        amount: String,
        date: LocalDate,
        description: String? = null,
        categoryId: Long? = null,
    ) = Transaction(
        id = id,
        type = TransactionType.EXPENSE,
        amount = BigDecimal(amount),
        currency = eur,
        accountId = 1L,
        timestamp = date.atTime(12, 0).toInstant(ZoneOffset.ofHours(2)),
        zoneOffset = ZoneOffset.ofHours(2),
        categoryId = categoryId,
        description = description,
    )

    @Test
    fun `expense total is a positive magnitude with refunds netted`() = runTest {
        stub(
            totals = StatsPeriodTotals(BigDecimal("-350.00"), BigDecimal("2000.00")),
            activity = listOf(DailyActivity(month.atDay(3), 4, BigDecimal("-350.00"))),
        )

        val recap = useCase(month, eur)

        assertEquals(BigDecimal("350.00"), recap.expenseTotal)
        assertEquals(BigDecimal("2000.00"), recap.incomeTotal)
        assertEquals(BigDecimal("1650.00"), recap.net)
        assertTrue(recap.hasData)
    }

    @Test
    fun `a refund-dominated month clamps the expense total to zero`() = runTest {
        stub(totals = StatsPeriodTotals(BigDecimal("40.00"), BigDecimal.ZERO))

        assertEquals(BigDecimal.ZERO, useCase(month, eur).expenseTotal)
    }

    @Test
    fun `previous delta is null without a baseline month`() = runTest {
        stub(previousCategoryTotals = emptyList())

        assertNull(useCase(month, eur).previousExpenseTotal)
    }

    @Test
    fun `previous month spend is a positive magnitude when tracked`() = runTest {
        stub(
            previousCategoryTotals = listOf(CategoryTotal(1L, BigDecimal("-120.00"), 3)),
            previousTotals = StatsPeriodTotals(BigDecimal("-120.00"), BigDecimal.ZERO),
        )

        assertEquals(BigDecimal("120.00"), useCase(month, eur).previousExpenseTotal)
    }

    @Test
    fun `top categories are ordered capped at five with whole-month percents`() = runTest {
        val totals = (1L..7L).map { id ->
            CategoryTotal(id, BigDecimal("-${id * 10}.00"), id.toInt())
        }
        stub(categoryTotals = totals)

        val top = useCase(month, eur).topCategories

        assertEquals(5, top.size)
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L), top.map { it.categoryId })
        assertEquals(BigDecimal("70.00"), top.first().amount)
        // Percent shares are of the whole month's spend (280), not the top five.
        assertEquals(25, top.first().percent)
    }

    @Test
    fun `refund-dominated categories are excluded, uncategorized bucket kept`() = runTest {
        stub(
            categoryTotals = listOf(
                CategoryTotal(1L, BigDecimal("-90.00"), 2),
                CategoryTotal(2L, BigDecimal("15.00"), 1),
                CategoryTotal(null, BigDecimal("-10.00"), 1),
            ),
        )

        val top = useCase(month, eur).topCategories

        assertEquals(listOf(1L, null), top.map { it.categoryId })
        assertEquals(BigDecimal("10.00"), top.last().amount)
    }

    @Test
    fun `biggest expense carries magnitude, description and local date`() = runTest {
        stub(
            biggestExpense = expense(
                id = 9L,
                amount = "-89.90",
                date = LocalDate.of(2026, 6, 15),
                description = "Concert tickets",
                categoryId = 4L,
            ),
        )

        val biggest = useCase(month, eur).biggestExpense

        assertEquals(BigDecimal("89.90"), biggest?.amount)
        assertEquals("Concert tickets", biggest?.description)
        assertEquals(4L, biggest?.categoryId)
        assertEquals(LocalDate.of(2026, 6, 15), biggest?.date)
    }

    @Test
    fun `busiest day is picked by count with spend tie-break`() = runTest {
        stub(
            activity = listOf(
                DailyActivity(month.atDay(2), 3, BigDecimal("-20.00")),
                DailyActivity(month.atDay(10), 5, BigDecimal("-15.00")),
                DailyActivity(month.atDay(20), 5, BigDecimal("-45.00")),
            ),
        )

        val busiest = useCase(month, eur).busiestDay

        assertEquals(month.atDay(20), busiest?.date)
        assertEquals(5, busiest?.count)
        assertEquals(BigDecimal("45.00"), busiest?.spend)
    }

    @Test
    fun `recurring spend is a positive magnitude and zero when none`() = runTest {
        stub(recurringSpend = BigDecimal("-47.97"))
        assertEquals(BigDecimal("47.97"), useCase(month, eur).recurringSpend)

        stub(recurringSpend = BigDecimal.ZERO)
        assertEquals(BigDecimal.ZERO, useCase(month, eur).recurringSpend)
    }

    @Test
    fun `daily average spreads the spend over the month's days`() = runTest {
        // June has 30 days: 350 / 30 = 11.666..., rounded to the currency scale.
        stub(totals = StatsPeriodTotals(BigDecimal("-350.00"), BigDecimal.ZERO))

        assertEquals(BigDecimal("11.67"), useCase(month, eur).dailyAverageSpend)
    }

    @Test
    fun `daily average is zero without spend`() = runTest {
        stub(totals = StatsPeriodTotals(BigDecimal.ZERO, BigDecimal("100.00")))

        assertEquals(0, BigDecimal.ZERO.compareTo(useCase(month, eur).dailyAverageSpend))
    }

    @Test
    fun `savings rate is the floor percent of income kept`() = runTest {
        stub(totals = StatsPeriodTotals(BigDecimal("-1234.00"), BigDecimal("2000.00")))

        // Net 766 over 2000 = 38.3%, floored.
        assertEquals(38, useCase(month, eur).savingsRatePercent)
    }

    @Test
    fun `what went to a loan was not put aside`() = runTest {
        fun paid(amount: String) = listOf(SpendDayTotal(eur, month.atDay(1), BigDecimal(amount)))
        val totals = StatsPeriodTotals(BigDecimal("-1234.00"), BigDecimal("2000.00"))
        stub(totals = totals, loanDays = paid("-466.00"))
        val recap = useCase(month, eur)
        // 300 of 2000, not 766; the spend and the net stay those of the Statistics.
        assertEquals(15, recap.savingsRatePercent)
        assertEquals(BigDecimal("466.00"), recap.loanPayments)
        assertEquals(BigDecimal("766.00"), recap.net)

        stub(totals = totals, loanDays = paid("-800.00"))
        assertNull(useCase(month, eur).savingsRatePercent)
    }

    @Test
    fun `savings rate is null without positive income and positive net`() = runTest {
        stub(totals = StatsPeriodTotals(BigDecimal("-100.00"), BigDecimal.ZERO))
        assertNull(useCase(month, eur).savingsRatePercent)

        stub(totals = StatsPeriodTotals(BigDecimal("-300.00"), BigDecimal("200.00")))
        assertNull(useCase(month, eur).savingsRatePercent)
    }

    @Test
    fun `an empty month has no data`() = runTest {
        stub()

        val recap = useCase(month, eur)

        assertFalse(recap.hasData)
        assertEquals(0, recap.movementCount)
        assertNull(recap.biggestExpense)
        assertNull(recap.busiestDay)
        assertTrue(recap.topCategories.isEmpty())
    }

    @Test
    fun `windows are calendar months of local days`() = runTest {
        val start = slot<LocalDate>()
        val end = slot<LocalDate>()
        stub()
        coEvery { repository.getDailyActivity(capture(start), capture(end), eur) } returns emptyList()

        useCase(month, eur)

        assertEquals(month.atDay(1), start.captured)
        assertEquals(month.plusMonths(1).atDay(1), end.captured)
    }

    private val usd: Currency = Currency.getInstance("USD")

    /** 1 EUR = 3 USD, so that a rounding per movement would show. */
    private val rates = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 5, 1), BigDecimal("3"))))

    private fun abroad(id: Long, amount: String, date: LocalDate, categoryId: Long? = null) =
        expense(id, amount, date, categoryId = categoryId).copy(currency = usd)

    private fun stubForeign(vararg movements: Transaction) {
        coEvery {
            repository.getForeignStatsMovements(month.minusMonths(1).atDay(1), month.plusMonths(1).atDay(1), eur)
        } returns movements.toList()
    }

    @Test
    fun `foreign movements enter every figure converted, and each says so`() = runTest {
        stub(
            totals = StatsPeriodTotals(BigDecimal("-10.00"), BigDecimal("100.00")),
            categoryTotals = listOf(CategoryTotal(1L, BigDecimal("-10.00"), 1)),
            activity = listOf(DailyActivity(month.atDay(3), 2, BigDecimal("-10.00"))),
            biggestExpense = expense(1L, "-10.00", month.atDay(3)),
            previousTotals = StatsPeriodTotals(BigDecimal("-5.00"), BigDecimal.ZERO),
            previousCategoryTotals = listOf(CategoryTotal(1L, BigDecimal("-5.00"), 1)),
        )
        stubForeign(
            // One dollar in two halves: converted together it is 0.33, not twice 0.17.
            abroad(2L, "-0.50", month.atDay(20), categoryId = 2L),
            abroad(3L, "-0.50", month.atDay(20), categoryId = 2L),
            abroad(4L, "-60.00", month.atDay(20), categoryId = 2L).copy(recurringRuleId = 7L),
            abroad(5L, "9.00", month.atDay(21), categoryId = 2L).copy(type = TransactionType.INCOME, isRefund = true),
            abroad(6L, "30.00", month.atDay(22)).copy(type = TransactionType.INCOME),
            abroad(7L, "-3.00", month.minusMonths(1).atDay(31)),
        )

        val recap = useCase(month, eur, rates)

        // 10 + 61/3 - 9/3, rounded per day.
        assertEquals(BigDecimal("27.33"), recap.expenseTotal)
        assertEquals(BigDecimal("110.00"), recap.incomeTotal)
        assertEquals(BigDecimal("6.00"), recap.previousExpenseTotal)
        assertEquals(BigDecimal("20.00"), recap.recurringSpend)
        assertEquals(BigDecimal("0.91"), recap.dailyAverageSpend)
        assertEquals(7, recap.movementCount)
        assertEquals(
            listOf(2L to BigDecimal("17.33"), 1L to BigDecimal("10.00")),
            recap.topCategories.map { it.categoryId to it.amount },
        )
        assertEquals(listOf(true, false), recap.topCategories.map { it.isEstimated })
        assertEquals(BigDecimal("20.00"), recap.biggestExpense?.amount)
        assertEquals(RecapOriginalAmount(BigDecimal("60.00"), usd), recap.biggestExpense?.original)
        assertEquals(RecapBusiestDay(month.atDay(20), 3, BigDecimal("20.33"), isEstimated = true), recap.busiestDay)
        assertTrue(recap.isExpenseEstimated && recap.isIncomeEstimated && recap.isNetEstimated)
        assertTrue(recap.isPreviousExpenseEstimated && recap.isRecurringEstimated)
        assertEquals(0, recap.leftOutCount)
    }

    @Test
    fun `only the figures a foreign movement touches are estimates`() = runTest {
        stub(
            totals = StatsPeriodTotals(BigDecimal("-50.00"), BigDecimal.ZERO),
            categoryTotals = listOf(CategoryTotal(1L, BigDecimal("-50.00"), 1)),
            biggestExpense = expense(1L, "-50.00", month.atDay(3)),
            recurringSpend = BigDecimal("-50.00"),
        )
        stubForeign(abroad(2L, "30.00", month.atDay(9)).copy(type = TransactionType.INCOME))

        val recap = useCase(month, eur, rates)

        assertTrue(recap.isIncomeEstimated)
        assertFalse(recap.isExpenseEstimated || recap.isRecurringEstimated || recap.isPreviousExpenseEstimated)
        assertFalse(recap.topCategories.single().isEstimated)
        assertNull(recap.biggestExpense?.original)
    }

    @Test
    fun `the biggest expense is picked by value, not by digits`() = runTest {
        stub(biggestExpense = expense(1L, "-50.00", month.atDay(3)))
        stubForeign(abroad(2L, "-90.00", month.atDay(9)))

        assertEquals(BigDecimal("50.00"), useCase(month, eur, rates).biggestExpense?.amount)
    }

    @Test
    fun `a month spent entirely abroad has a recap and is a baseline for the next`() = runTest {
        stub()
        stubForeign(abroad(2L, "-90.00", month.atDay(9)), abroad(3L, "-30.00", month.minusMonths(1).atDay(9)))

        val recap = useCase(month, eur, rates)

        assertTrue(recap.hasData)
        assertEquals(BigDecimal("30.00"), recap.expenseTotal)
        assertEquals(BigDecimal("10.00"), recap.previousExpenseTotal)
    }

    @Test
    fun `a currency without rates stays out of the figures and is counted`() = runTest {
        stub(totals = StatsPeriodTotals(BigDecimal("-10.00"), BigDecimal.ZERO))
        stubForeign(abroad(2L, "-90.00", month.atDay(9)).copy(currency = Currency.getInstance("ARS")))

        val recap = useCase(month, eur, rates)

        assertEquals(BigDecimal("10.00"), recap.expenseTotal)
        assertFalse(recap.isNetEstimated)
        assertEquals(1, recap.leftOutCount)
    }

    @Test
    fun `with conversion off the foreign movements are not even read`() = runTest {
        stub(totals = StatsPeriodTotals(BigDecimal("-10.00"), BigDecimal.ZERO))

        val recap = useCase(month, eur)

        assertEquals(BigDecimal("10.00"), recap.expenseTotal)
        assertFalse(recap.isNetEstimated)
        assertEquals(0, recap.leftOutCount)
        coVerify(exactly = 0) { repository.getForeignStatsMovements(any(), any(), any()) }
    }
}
