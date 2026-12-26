package com.callbackdev.saldo.core.domain.recurrence

import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.model.UpcomingMovement
import com.callbackdev.saldo.core.domain.model.UpcomingOrigin
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency

class BalanceForecastCalculatorTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val usd: Currency = Currency.getInstance("USD")

    private fun rule(
        id: Long = 1L,
        type: TransactionType = TransactionType.EXPENSE,
        frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
        startDate: LocalDate = LocalDate.of(2026, 1, 20),
        dayOfReference: Int? = 20,
        amount: BigDecimal? = BigDecimal("10.00"),
        currency: Currency = eur,
        lastGenerated: LocalDate? = null,
        isVariable: Boolean = false,
        isPaused: Boolean = false,
        accountId: Long = 1L,
        toAccountId: Long? = null,
        received: BigDecimal? = amount,
        toCurrency: Currency = currency,
    ) = RecurringRule(
        id = id,
        name = "rule-$id",
        type = type,
        currency = currency,
        accountId = accountId,
        frequency = frequency,
        startDate = startDate,
        amount = amount,
        dayOfReference = dayOfReference,
        isVariableAmount = isVariable,
        lastGeneratedDate = lastGenerated,
        isPaused = isPaused,
        transferAccountId = toAccountId,
        transferAmount = received.takeIf { toAccountId != null },
        transferCurrency = toCurrency.takeIf { toAccountId != null },
    )

    private fun forecast(
        balance: String = "100.00",
        today: LocalDate = LocalDate.of(2026, 7, 10),
        dailySpend: String? = "0.00",
        rules: List<RecurringRule> = emptyList(),
        includedAccountIds: Set<Long> = setOf(1L),
        upcoming: Map<LocalDate, BigDecimal> = emptyMap(),
        materializedOccurrences: Set<RuleOccurrence> = emptySet(),
        rates: RateTable = RateTable.EMPTY,
    ) = BalanceForecastCalculator.projectToEndOfMonth(
        balanceAsOfToday = BigDecimal(balance),
        today = today,
        dailySpend = dailySpend?.let(::BigDecimal),
        rules = rules,
        includedAccountIds = includedAccountIds,
        upcoming = upcoming,
        materializedOccurrences = materializedOccurrences,
        currency = eur,
        rates = rates,
    )

    @Test
    fun `covers every day from tomorrow to the end of the month`() {
        val points = forecast(today = LocalDate.of(2026, 7, 10))

        assertEquals(21, points.size)
        assertEquals(LocalDate.of(2026, 7, 11), points.first().date)
        assertEquals(LocalDate.of(2026, 7, 31), points.last().date)
    }

    @Test
    fun `the last day of the month yields no forecast`() {
        assertTrue(forecast(today = LocalDate.of(2026, 7, 31)).isEmpty())
    }

    @Test
    fun `a paused rule leaves the projection flat`() {
        // The 20th is ahead of the 10th, but a paused rule will not charge.
        val points = forecast(balance = "100.00", rules = listOf(rule(isPaused = true)))

        assertEquals(BigDecimal("100.00"), points.first().balance)
        assertEquals(BigDecimal("100.00"), points.last().balance)
    }

    @Test
    fun `the daily pace is subtracted each day`() {
        // 5.00/day for the remaining 21 days.
        val points = forecast(balance = "100.00", dailySpend = "5.00")

        assertEquals(BigDecimal("95.00"), points.first().balance)
        assertEquals(BigDecimal("-5.00"), points.last().balance)
    }

    @Test
    fun `without a pace there is no estimate`() {
        assertTrue(forecast(dailySpend = null, rules = listOf(rule())).isEmpty())
    }

    // --- Recurring transfers (ADR 30, 33) ---

    @Test
    fun `an installment to a loan outside the total lowers the estimate on its day`() {
        val points = forecast(
            balance = "1000.00",
            rules = listOf(rule(type = TransactionType.TRANSFER, amount = BigDecimal("700.00"), toAccountId = 9L)),
        )

        val byDate = points.associate { it.date to it.balance }
        assertEquals(BigDecimal("1000.00"), byDate[LocalDate.of(2026, 7, 19)])
        assertEquals(BigDecimal("300.00"), byDate[LocalDate.of(2026, 7, 20)])
        assertEquals(BigDecimal("300.00"), points.last().balance)
    }

    @Test
    fun `a transfer inside the total moves nothing and one coming from outside raises it`() {
        val savings = rule(type = TransactionType.TRANSFER, amount = BigDecimal("50.00"), toAccountId = 2L)
        assertEquals(
            BigDecimal("100.00"),
            forecast(rules = listOf(savings), includedAccountIds = setOf(1L, 2L)).last().balance,
        )
        assertEquals(
            BigDecimal("150.00"),
            forecast(rules = listOf(savings), includedAccountIds = setOf(2L)).last().balance,
        )
    }

    @Test
    fun `a transfer between currencies counts what is sent until what is received is known`() {
        val rates = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 7, 9), BigDecimal("2"))))
        val abroad = rule(
            type = TransactionType.TRANSFER,
            amount = BigDecimal("50.00"),
            received = null,
            toAccountId = 2L,
            toCurrency = usd,
        )
        assertEquals(
            BigDecimal("100.00"),
            forecast(rules = listOf(abroad), includedAccountIds = setOf(1L, 2L), rates = rates).last().balance,
        )
        assertEquals(BigDecimal("50.00"), forecast(rules = listOf(abroad), rates = rates).last().balance)
    }

    @Test
    fun `a rule on an account outside the total does not bend the tail`() {
        assertEquals(BigDecimal("100.00"), forecast(rules = listOf(rule(accountId = 9L))).last().balance)
    }

    @Test
    fun `an installment already waiting for confirmation is counted once`() {
        val points = forecast(
            rules = listOf(rule(type = TransactionType.TRANSFER, amount = BigDecimal("70.00"), toAccountId = 9L)),
            upcoming = mapOf(LocalDate.of(2026, 7, 20) to BigDecimal("-70.00")),
            materializedOccurrences = setOf(RuleOccurrence(1L, LocalDate.of(2026, 7, 20))),
        )

        assertEquals(BigDecimal("30.00"), points.last().balance)
    }

    @Test
    fun `an already-charged recurrence does not bend the tail when there is no variable spend`() {
        // The user's case: a 1.00 monthly rule fired on the 1st, no other spend.
        // Its amount lands in the balance, not in the daily pace (0),
        // and its next occurrence is next month, so the tail stays flat.
        val points = forecast(
            balance = "100.00",
            today = LocalDate.of(2026, 7, 10),
            rules = listOf(
                rule(amount = BigDecimal("1.00"), dayOfReference = 1, lastGenerated = LocalDate.of(2026, 7, 1)),
            ),
        )

        assertEquals(BigDecimal("100.00"), points.first().balance)
        assertEquals(BigDecimal("100.00"), points.last().balance)
    }

    @Test
    fun `a recurring expense lands on its due date`() {
        val points = forecast(rules = listOf(rule()))

        val byDate = points.associate { it.date to it.balance }
        assertEquals(BigDecimal("100.00"), byDate[LocalDate.of(2026, 7, 19)])
        assertEquals(BigDecimal("90.00"), byDate[LocalDate.of(2026, 7, 20)])
        assertEquals(BigDecimal("90.00"), points.last().balance)
    }

    @Test
    fun `a recurring income raises the balance on its due date`() {
        val points = forecast(
            rules = listOf(rule(type = TransactionType.INCOME, amount = BigDecimal("2000.00"), dayOfReference = 27)),
        )

        val byDate = points.associate { it.date to it.balance }
        assertEquals(BigDecimal("100.00"), byDate[LocalDate.of(2026, 7, 26)])
        assertEquals(BigDecimal("2100.00"), byDate[LocalDate.of(2026, 7, 27)])
    }

    @Test
    fun `weekly rules count every remaining occurrence`() {
        // Mondays 13, 20, 27 July from Friday the 10th.
        val points = forecast(
            rules = listOf(
                rule(
                    frequency = RecurrenceFrequency.WEEKLY,
                    startDate = LocalDate.of(2026, 7, 6),
                    dayOfReference = null,
                ),
            ),
        )

        assertEquals(BigDecimal("70.00"), points.last().balance)
    }

    @Test
    fun `variable-amount and foreign-currency rules are ignored`() {
        val points = forecast(
            rules = listOf(
                rule(id = 1L, isVariable = true, amount = null),
                rule(id = 2L, currency = usd),
            ),
        )

        assertEquals(BigDecimal("100.00"), points.last().balance)
    }

    @Test
    fun `an occurrence already generated ahead of time is not counted again`() {
        val points = forecast(
            rules = listOf(rule(lastGenerated = LocalDate.of(2026, 7, 20))),
        )

        assertEquals(BigDecimal("100.00"), points.last().balance)
    }

    @Test
    fun `expenses and incomes on the same day net out`() {
        val points = forecast(
            rules = listOf(
                rule(id = 1L, amount = BigDecimal("30.00")),
                rule(id = 2L, type = TransactionType.INCOME, amount = BigDecimal("50.00")),
            ),
        )

        val byDate = points.associate { it.date to it.balance }
        assertEquals(BigDecimal("120.00"), byDate[LocalDate.of(2026, 7, 20)])
    }

    // --- Future movements and pending occurrences (Phase 13, ADR 36) ---

    @Test
    fun `a confirmed future movement lands on its own day, once`() {
        val points = forecast(
            upcoming = mapOf(LocalDate.of(2026, 7, 15) to BigDecimal("-40.00")),
        )

        val byDate = points.associate { it.date to it.balance }
        assertEquals(BigDecimal("100.00"), byDate[LocalDate.of(2026, 7, 14)])
        assertEquals(BigDecimal("60.00"), byDate[LocalDate.of(2026, 7, 15)])
        assertEquals(BigDecimal("60.00"), points.last().balance)
    }

    @Test
    fun `a future movement generated by a rule is counted once, not twice`() {
        // The occurrence of the 20th already exists as a dated movement: the
        // schedule slot it fills must drop out of the rules walk.
        val points = forecast(
            rules = listOf(rule(amount = BigDecimal("10.00"), dayOfReference = 20)),
            upcoming = mapOf(LocalDate.of(2026, 7, 20) to BigDecimal("-10.00")),
            materializedOccurrences = setOf(RuleOccurrence(1L, LocalDate.of(2026, 7, 20))),
        )

        assertEquals(BigDecimal("90.00"), points.last().balance)
    }

    @Test
    fun `without the occurrence guard the same charge would land twice`() {
        // The counter-test of the one above: same inputs, no guard. It documents
        // what the guard is for rather than a behaviour anyone should rely on.
        val points = forecast(
            rules = listOf(rule(amount = BigDecimal("10.00"), dayOfReference = 20)),
            upcoming = mapOf(LocalDate.of(2026, 7, 20) to BigDecimal("-10.00")),
        )

        assertEquals(BigDecimal("80.00"), points.last().balance)
    }

    @Test
    fun `a pending occurrence of the month lowers the projected balance`() {
        val points = forecast(
            upcoming = mapOf(LocalDate.of(2026, 7, 25) to BigDecimal("-30.00")),
        )

        assertEquals(BigDecimal("70.00"), points.last().balance)
    }

    @Test
    fun `upcoming entries beyond the month do not reach the tail`() {
        val points = forecast(
            upcoming = mapOf(LocalDate.of(2026, 8, 3) to BigDecimal("-500.00")),
        )

        assertEquals(BigDecimal("100.00"), points.last().balance)
    }

    // --- upcomingNetByDay ---

    private fun movement(
        id: Long,
        accountId: Long,
        amount: String,
        date: LocalDate,
        type: TransactionType = TransactionType.EXPENSE,
        transferAccountId: Long? = null,
        transferAmount: String? = null,
    ) = UpcomingMovement(
        transaction = Transaction(
            id = id,
            type = type,
            amount = BigDecimal(amount),
            currency = eur,
            accountId = accountId,
            timestamp = date.atStartOfDay().toInstant(ZoneOffset.UTC),
            zoneOffset = ZoneOffset.UTC,
            transferAccountId = transferAccountId,
            transferAmount = transferAmount?.let(::BigDecimal),
            transferCurrency = transferAccountId?.let { eur },
        ),
        date = date,
        origin = UpcomingOrigin.MANUAL,
    )

    @Test
    fun `only movements on accounts that count toward the total contribute`() {
        val net = BalanceForecastCalculator.upcomingNetByDay(
            movements = listOf(
                movement(1L, accountId = 1L, amount = "-50.00", date = LocalDate.of(2026, 7, 15)),
                movement(2L, accountId = 9L, amount = "-999.00", date = LocalDate.of(2026, 7, 15)),
            ),
            includedAccountIds = setOf(1L),
            firstForecastDay = LocalDate.of(2026, 7, 11),
            lastForecastDay = LocalDate.of(2026, 7, 31),
        )

        assertEquals(BigDecimal("-50.00"), net[LocalDate.of(2026, 7, 15)])
    }

    @Test
    fun `both legs of a transfer between included accounts net to zero`() {
        val net = BalanceForecastCalculator.upcomingNetByDay(
            movements = listOf(
                movement(
                    1L,
                    accountId = 1L,
                    amount = "-100.00",
                    date = LocalDate.of(2026, 7, 15),
                    type = TransactionType.TRANSFER,
                    transferAccountId = 2L,
                    transferAmount = "100.00",
                ),
            ),
            includedAccountIds = setOf(1L, 2L),
            firstForecastDay = LocalDate.of(2026, 7, 11),
            lastForecastDay = LocalDate.of(2026, 7, 31),
        )

        assertEquals(0, net.getValue(LocalDate.of(2026, 7, 15)).signum())
    }

    @Test
    fun `a transfer toward an excluded account only loses its source leg`() {
        val net = BalanceForecastCalculator.upcomingNetByDay(
            movements = listOf(
                movement(
                    1L,
                    accountId = 1L,
                    amount = "-100.00",
                    date = LocalDate.of(2026, 7, 15),
                    type = TransactionType.TRANSFER,
                    transferAccountId = 9L,
                    transferAmount = "100.00",
                ),
            ),
            includedAccountIds = setOf(1L),
            firstForecastDay = LocalDate.of(2026, 7, 11),
            lastForecastDay = LocalDate.of(2026, 7, 31),
        )

        assertEquals(BigDecimal("-100.00"), net[LocalDate.of(2026, 7, 15)])
    }

    @Test
    fun `a pending movement dated in the past applies on the first forecast day`() {
        // Committed money that has not left the account: dropping it would make
        // the tail optimistic by exactly its amount.
        val net = BalanceForecastCalculator.upcomingNetByDay(
            movements = listOf(
                movement(1L, accountId = 1L, amount = "-20.00", date = LocalDate.of(2026, 7, 5)),
            ),
            includedAccountIds = setOf(1L),
            firstForecastDay = LocalDate.of(2026, 7, 11),
            lastForecastDay = LocalDate.of(2026, 7, 31),
        )

        assertEquals(BigDecimal("-20.00"), net[LocalDate.of(2026, 7, 11)])
    }

    @Test
    fun `an empty forecast window yields no entries`() {
        val net = BalanceForecastCalculator.upcomingNetByDay(
            movements = listOf(
                movement(1L, accountId = 1L, amount = "-20.00", date = LocalDate.of(2026, 7, 31)),
            ),
            includedAccountIds = setOf(1L),
            firstForecastDay = LocalDate.of(2026, 8, 1),
            lastForecastDay = LocalDate.of(2026, 7, 31),
        )

        assertTrue(net.isEmpty())
    }
}
