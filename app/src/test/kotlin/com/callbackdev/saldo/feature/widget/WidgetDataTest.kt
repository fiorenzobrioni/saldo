package com.callbackdev.saldo.feature.widget

import com.callbackdev.saldo.core.domain.budget.UsualSpend
import com.callbackdev.saldo.core.domain.model.BudgetLevel
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.TransactionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** What the cards decide before any word of them is chosen (ADR 61). */
class WidgetDataTest {

    private val eur = Currency.getInstance("EUR")
    private val today = LocalDate.of(2026, 10, 16)

    // ---- The charges ahead ----

    private fun rule(
        name: String,
        day: Int,
        type: TransactionType = TransactionType.EXPENSE,
        lastGenerated: LocalDate? = null,
        paused: Boolean = false,
        variable: Boolean = false,
        amount: String = "10.00",
        frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
        month: Int = 1,
    ) = RecurringRule(
        name = name,
        type = type,
        currency = eur,
        accountId = 1L,
        frequency = frequency,
        startDate = LocalDate.of(2026, month, day),
        amount = BigDecimal(amount),
        lastGeneratedDate = lastGenerated,
        isPaused = paused,
        isVariableAmount = variable,
    )

    private fun names(vararg rules: RecurringRule) = nextCharges(rules.toList(), today).map { it.name }

    @Test
    fun `the charges ahead, the nearest first`() {
        assertEquals(listOf("Gym", "Phone", "Rent"), names(rule("Rent", 1), rule("Gym", 23), rule("Phone", 28)))
    }

    /** The user's case: a charge added today, due today, reads as today's until it is recorded. */
    @Test
    fun `a charge due today and not yet recorded is today's`() {
        val next = nextCharges(listOf(rule("Netflix", 16, lastGenerated = LocalDate.of(2026, 9, 16))), today)
        assertEquals(today, next.single().date)
    }

    @Test
    fun `once recorded, today's charge moves on to its next date`() {
        val next = nextCharges(listOf(rule("Netflix", 16, lastGenerated = today)), today)
        assertEquals(LocalDate.of(2026, 11, 16), next.single().date)
    }

    @Test
    fun `paused rules, incomes and transfers are not charges`() {
        val rules = arrayOf(
            rule("Paused", 17, paused = true),
            rule("Salary", 18, type = TransactionType.INCOME),
            rule("Savings", 19, type = TransactionType.TRANSFER),
        )
        assertEquals(emptyList<String>(), names(*rules))
    }

    @Test
    fun `a variable charge has no amount`() {
        assertNull(nextCharges(listOf(rule("Power", 20, variable = true)), today).single().amount)
    }

    @Test
    fun `on one day the larger charge comes first, then the name`() {
        val rules = arrayOf(rule("B", 20, amount = "5.00"), rule("A", 20, amount = "5.00"), rule("C", 20, amount = "50.00"))
        assertEquals(listOf("C", "A", "B"), names(*rules))
    }

    @Test
    fun `a charge months away is listed only when it is the next one`() {
        val yearly = rule("Insurance", 5, frequency = RecurrenceFrequency.ANNUAL, month = 6)
        assertEquals(listOf("Gym"), names(rule("Gym", 23), yearly))
        assertEquals(listOf("Insurance"), names(yearly))
    }

    // ---- The month against the usual one ----

    private fun month(spent: String, byToday: String = "1000.00", month: String = "2000.00") = MonthSpend(
        spent = CardAmount(BigDecimal(spent)),
        usual = UsualSpend(BigDecimal(month), BigDecimal(byToday), 3, false),
    )

    @Test
    fun `a difference under a twentieth of a usual month is as usual`() {
        assertEquals(Pace.USUAL, month("1100.00").pace)
        assertEquals(Pace.USUAL, month("900.00").pace)
        assertEquals(Pace.ABOVE, month("1100.01").pace)
        assertEquals(Pace.BELOW, month("899.99").pace)
    }

    @Test
    fun `with no month to compare with there is no pace`() {
        val first = MonthSpend(CardAmount(BigDecimal("80.00")))
        assertNull(first.pace)
        assertEquals(0f, first.share)
    }

    @Test
    fun `the ring is the share of a usual month, its mark where a usual one would be`() {
        val month = month("1500.00")
        assertEquals(0.75f, month.share)
        assertEquals(0.5f, month.usualShare)
        assertEquals(BigDecimal("-500.00"), month.lessThanUsual)
    }

    // ---- The budgets ----

    private fun budget(id: Long, limit: String, spent: String, category: Boolean = true) = CardBudget(
        id = id,
        name = "Budget $id".takeIf { category },
        icon = null,
        categoryId = id.takeIf { category },
        currency = eur,
        period = BudgetPeriod.calendarMonthOf(today),
        limit = BigDecimal(limit),
        spent = BigDecimal(spent),
        fraction = spent.toFloat() / limit.toFloat(),
        level = BudgetLevel.UNDER,
    )

    private fun data(vararg budgets: CardBudget) = WidgetData(
        today = today,
        currency = eur,
        hasAccounts = true,
        amountsAllowed = true,
        month = MonthSpend(CardAmount(BigDecimal.ZERO)),
        balance = CardAmount(BigDecimal.ZERO),
        budgets = budgets.toList(),
    )

    @Test
    fun `a card shows the budget it was given, and none when that one is gone`() {
        val data = data(budget(1, "100", "10", category = false), budget(2, "100", "90"), budget(3, "100", "20"))
        assertEquals(1L, data.budget(BudgetChoice.Overall)?.id)
        // The use case lists the closest to its limit first.
        assertEquals(2L, data.budget(BudgetChoice.Closest)?.id)
        assertEquals(3L, data.budget(BudgetChoice.Of(3))?.id)
        assertNull(data.budget(BudgetChoice.Of(9)))
    }

    @Test
    fun `with no overall budget, or no other, the card shows the one there is`() {
        assertEquals(2L, data(budget(2, "100", "90")).budget(BudgetChoice.Overall)?.id)
        assertEquals(1L, data(budget(1, "100", "10", category = false)).budget(BudgetChoice.Closest)?.id)
        assertNull(data().budget(BudgetChoice.Overall))
    }

    @Test
    fun `a budget runs ahead while more of it is gone than of its days`() {
        // The 16th of a month of 31: a little over half of it, today included.
        assertTrue(budget(1, "100", "60").ahead(today))
        assertFalse(budget(1, "100", "50").ahead(today))
        // Past its limit it is over, which says more.
        assertFalse(budget(1, "100", "101").ahead(today))
        assertTrue(budget(1, "100", "101").over)
        assertFalse(budget(1, "100", "100").over)
    }
}
