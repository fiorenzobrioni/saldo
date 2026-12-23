package com.callbackdev.saldo.feature.recurring

import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.RecurrenceMode
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import com.callbackdev.saldo.core.domain.usecase.GenerateRecurringMovementsUseCase
import com.callbackdev.saldo.navigation.RecurringRuleEditorRoute
import com.callbackdev.saldo.testing.MainDispatcherExtension
import app.cash.turbine.test
import io.mockk.coEvery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import org.junit.jupiter.api.extension.ExtendWith
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Currency

@ExtendWith(MainDispatcherExtension::class)
class RecurringRuleEditorViewModelTest {

    private val eur: Currency = Currency.getInstance("EUR")
    private val jpy: Currency = Currency.getInstance("JPY")
    private val clock: Clock = Clock.fixed(Instant.parse("2026-07-09T09:00:00Z"), ZoneId.of("Europe/Rome"))
    private val today: LocalDate = LocalDate.of(2026, 7, 9)

    private val recurringRuleRepository = mockk<RecurringRuleRepository>()
    private val accountRepository = mockk<AccountRepository>()
    private val categoryRepository = mockk<CategoryRepository>()
    private val generateRecurringMovements = mockk<GenerateRecurringMovementsUseCase>(relaxed = true)
    private val applicationScope = CoroutineScope(Dispatchers.Unconfined)

    private fun account(id: Long, currency: Currency) = Account(
        id = id,
        name = "acc-$id",
        type = AccountType.PREPAID_CARD,
        currency = currency,
        initialBalance = BigDecimal.ZERO,
    )

    private val subscriptionsCategory = Category(
        id = 10L,
        name = "Abbonamenti",
        type = CategoryType.EXPENSE,
        color = 0x8D6E63,
        icon = "subscriptions",
    )

    private val salaryCategory = Category(
        id = 20L,
        name = "Stipendio",
        type = CategoryType.INCOME,
        color = 0x66BB6A,
        icon = "payments",
    )

    private val bothCategory = Category(
        id = 30L,
        name = "Varie",
        type = CategoryType.BOTH,
        color = 0x26A69A,
        icon = "category",
    )

    private fun viewModel(
        route: RecurringRuleEditorRoute = RecurringRuleEditorRoute(),
        accounts: List<Account> = listOf(account(1L, eur), account(2L, jpy)),
        categories: List<Category> = listOf(subscriptionsCategory),
    ): RecurringRuleEditorViewModel {
        every { accountRepository.observeAccountsWithBalance() } returns
            flowOf(accounts.map { AccountWithBalance(it, BigDecimal.ZERO) })
        every { categoryRepository.observeCategories() } returns flowOf(categories)
        return RecurringRuleEditorViewModel(
            route,
            recurringRuleRepository,
            accountRepository,
            categoryRepository,
            generateRecurringMovements,
            applicationScope,
            clock,
        )
    }

    @Test
    fun `a new subscription defaults to monthly, today, the first account and the subscriptions category`() = runTest {
        val viewModel = viewModel()

        with(viewModel.uiState.value) {
            assertTrue(isNew)
            assertEquals(RecurrenceFrequency.MONTHLY, frequency)
            assertEquals(today, startDate)
            assertEquals(1L, accountId)
            assertEquals(10L, categoryId)
            assertEquals("subscriptions", icon)
        }
    }

    @Test
    fun `saving a new subscription builds an expense rule with the day of reference and no back-fill`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        val viewModel = viewModel()

        viewModel.onNameChanged("  Netflix  ")
        viewModel.onAmountChanged("12,99")
        viewModel.onStartDateSelected(LocalDate.of(2026, 5, 7))
        viewModel.save()
        // A second tap while the editor is closing.
        viewModel.save()
        coVerify(exactly = 1) { recurringRuleRepository.upsert(any()) }

        viewModel.events.test {
            assertEquals(RecurringRuleEditorEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        with(saved.captured) {
            assertEquals(0L, id)
            assertEquals("Netflix", name)
            assertEquals(TransactionType.EXPENSE, type)
            assertEquals(eur, currency)
            assertEquals(1L, accountId)
            assertEquals(BigDecimal("12.99"), amount)
            assertEquals(RecurrenceFrequency.MONTHLY, frequency)
            assertEquals(LocalDate.of(2026, 5, 7), startDate)
            assertEquals(7, dayOfReference)
            assertEquals(10L, categoryId)
            // Started in the past: seed lastGeneratedDate so history is not back-filled.
            assertEquals(LocalDate.of(2026, 7, 7), lastGeneratedDate)
        }
    }

    /** A series on the 31st, found in February: its next date is the 28th, its day is not. */
    @Test
    fun `the day of the month survives a start date that cannot say it`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        val february = LocalDate.of(2027, 2, 28)
        val route = RecurringRuleEditorRoute(
            initialName = "Rent",
            initialAmountInput = "700.00",
            initialStartDateEpochDay = february.toEpochDay(),
            initialDayOfReference = 31,
        )
        viewModel(route).save()
        assertEquals(31, saved.captured.dayOfReference)

        // Opened again and saved as it is.
        coEvery { recurringRuleRepository.getRule(5L) } returns saved.captured.copy(id = 5L)
        viewModel(RecurringRuleEditorRoute(ruleId = 5L)).save()
        assertEquals(31, saved.captured.dayOfReference)

        // Another date is another day.
        val moved = viewModel(route)
        moved.onStartDateSelected(LocalDate.of(2027, 3, 10))
        moved.save()
        assertEquals(10, saved.captured.dayOfReference)
    }

    @Test
    fun `a new editor takes up the draft of the one that died`() = runTest {
        val died = viewModel()
        died.onNameChanged("Gym")
        died.onAmountChanged("39,90")
        died.onFrequencySelected(RecurrenceFrequency.QUARTERLY)
        died.onStartDateSelected(LocalDate.of(2026, 9, 1))
        died.onEndDateSelected(LocalDate.of(2027, 9, 1))
        val written = died.uiState.value

        val editor = viewModel()
        editor.draft.restore(checkNotNull(died.draft.save()))
        assertEquals(written, editor.uiState.value)
    }

    @Test
    fun `a subscription starting today is not pre-charged`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        val viewModel = viewModel()

        viewModel.onNameChanged("Spotify")
        viewModel.onAmountChanged("9,99")
        viewModel.save()

        assertNull(saved.captured.lastGeneratedDate)
    }

    @Test
    fun `a new income rule filters categories by type and defaults to the salary category`() = runTest {
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(initialTypeName = TransactionType.INCOME.name),
            categories = listOf(subscriptionsCategory, salaryCategory, bothCategory),
        )

        with(viewModel.uiState.value) {
            assertEquals(TransactionType.INCOME, type)
            assertEquals(listOf(20L, 30L), categories.map { it.id })
            assertEquals(20L, categoryId)
            assertEquals("payments", icon)
        }
    }

    @Test
    fun `saving a new income rule builds an income-typed rule`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(initialTypeName = TransactionType.INCOME.name),
            categories = listOf(subscriptionsCategory, salaryCategory),
        )

        viewModel.onNameChanged("Stipendio")
        viewModel.onAmountChanged("2000")
        viewModel.save()

        with(saved.captured) {
            assertEquals(TransactionType.INCOME, type)
            assertEquals(BigDecimal("2000"), amount)
            assertEquals(20L, categoryId)
        }
    }

    @Test
    fun `editing an income rule keeps its type and filters categories accordingly`() = runTest {
        val existing = RecurringRule(
            id = 9L,
            name = "Stipendio",
            type = TransactionType.INCOME,
            currency = eur,
            accountId = 1L,
            frequency = RecurrenceFrequency.MONTHLY,
            startDate = LocalDate.of(2026, 1, 27),
            amount = BigDecimal("2000.00"),
            categoryId = 20L,
            dayOfReference = 27,
            lastGeneratedDate = LocalDate.of(2026, 6, 27),
        )
        coEvery { recurringRuleRepository.getRule(9L) } returns existing
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 9L

        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(ruleId = 9L),
            categories = listOf(subscriptionsCategory, salaryCategory, bothCategory),
        )
        with(viewModel.uiState.value) {
            assertEquals(TransactionType.INCOME, type)
            assertEquals(listOf(20L, 30L), categories.map { it.id })
        }

        viewModel.onAmountChanged("2100")
        viewModel.save()

        assertEquals(TransactionType.INCOME, saved.captured.type)
        assertEquals(BigDecimal("2100"), saved.captured.amount)
    }

    @Test
    fun `an editor-invalid or missing initial type falls back to expense`() = runTest {
        // ADJUSTMENT is a real movement type but not one the recurrence editor offers.
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(initialTypeName = "ADJUSTMENT"),
            categories = listOf(subscriptionsCategory, salaryCategory),
        )

        with(viewModel.uiState.value) {
            assertEquals(TransactionType.EXPENSE, type)
            assertEquals(listOf(10L), categories.map { it.id })
        }
    }

    @Test
    fun `a new transfer seeds a distinct destination and offers no categories`() = runTest {
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(initialTypeName = TransactionType.TRANSFER.name),
            accounts = listOf(account(1L, eur), account(2L, eur)),
            categories = listOf(subscriptionsCategory, salaryCategory, bothCategory),
        )

        with(viewModel.uiState.value) {
            assertEquals(TransactionType.TRANSFER, type)
            assertEquals(1L, accountId)
            assertEquals(2L, transferAccountId)
            assertTrue(categories.isEmpty())
            assertNull(categoryId)
            assertFalse(isCrossCurrency)
            assertEquals("currency_exchange", icon)
        }
    }

    @Test
    fun `saving a same-currency transfer mirrors the amount on both legs`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(initialTypeName = TransactionType.TRANSFER.name),
            accounts = listOf(account(1L, eur), account(2L, eur)),
            categories = emptyList(),
        )

        viewModel.onNameChanged("Risparmio")
        viewModel.onAmountChanged("150")
        viewModel.save()

        with(saved.captured) {
            assertEquals(TransactionType.TRANSFER, type)
            assertEquals(1L, accountId)
            assertEquals(2L, transferAccountId)
            assertEquals(BigDecimal("150"), amount)
            assertEquals(0, transferAmount!!.compareTo(BigDecimal("150")))
            assertEquals(eur, transferCurrency)
            assertNull(categoryId)
            assertEquals(RecurrenceMode.AUTOMATIC, mode)
        }
    }

    @Test
    fun `a cross-currency transfer forces confirm mode and a null destination amount`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(initialTypeName = TransactionType.TRANSFER.name),
            accounts = listOf(account(1L, eur), account(2L, jpy)),
            categories = emptyList(),
        )

        // Source EUR, destination JPY -> cross-currency.
        assertTrue(viewModel.uiState.value.isCrossCurrency)

        viewModel.onNameChanged("Conto JPY")
        viewModel.onAmountChanged("100")
        viewModel.save()

        with(saved.captured) {
            assertEquals(jpy, transferCurrency)
            assertNull(transferAmount)
            assertEquals(RecurrenceMode.CONFIRM, mode)
        }
    }

    @Test
    fun `a transfer to the same account fails validation`() = runTest {
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(initialTypeName = TransactionType.TRANSFER.name),
            accounts = listOf(account(1L, eur), account(2L, eur)),
            categories = emptyList(),
        )

        viewModel.onNameChanged("Loop")
        viewModel.onAmountChanged("50")
        viewModel.onTransferAccountSelected(1L) // same as source
        viewModel.save()

        assertTrue(viewModel.uiState.value.showValidation)
        coVerify(exactly = 0) { recurringRuleRepository.upsert(any()) }
    }

    @Test
    fun `saving without a name or amount surfaces validation and persists nothing`() = runTest {
        val viewModel = viewModel()

        viewModel.onNameChanged("Netflix")
        viewModel.save() // no amount yet

        assertTrue(viewModel.uiState.value.showValidation)
        coVerify(exactly = 0) { recurringRuleRepository.upsert(any()) }
    }

    @Test
    fun `enabling variable amount forces confirm mode and drops the amount requirement`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        val viewModel = viewModel()

        viewModel.onNameChanged("Bolletta luce")
        viewModel.onVariableAmountToggled(true)

        with(viewModel.uiState.value) {
            assertTrue(isVariableAmount)
            assertEquals(RecurrenceMode.CONFIRM, mode)
        }

        viewModel.save() // no amount typed, but variable rules do not need one
        with(saved.captured) {
            assertNull(amount)
            assertTrue(isVariableAmount)
            assertEquals(RecurrenceMode.CONFIRM, mode)
        }
    }

    @Test
    fun `a fixed rule can be set to confirm mode`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        val viewModel = viewModel()

        viewModel.onNameChanged("Netflix")
        viewModel.onAmountChanged("12,99")
        viewModel.onModeChanged(RecurrenceMode.CONFIRM)
        viewModel.save()

        with(saved.captured) {
            assertEquals(BigDecimal("12.99"), amount)
            assertFalse(isVariableAmount)
            assertEquals(RecurrenceMode.CONFIRM, mode)
        }
    }

    @Test
    fun `switching to a zero-decimal currency account drops typed decimals`() = runTest {
        val viewModel = viewModel()

        viewModel.onAmountChanged("12,34")
        viewModel.onAccountSelected(2L) // JPY account

        assertEquals("12", viewModel.uiState.value.amountInput)
    }

    @Test
    fun `editing loads the rule and preserves its progress and identity`() = runTest {
        val existing = RecurringRule(
            id = 7L,
            name = "Disney+",
            type = TransactionType.EXPENSE,
            currency = eur,
            accountId = 1L,
            frequency = RecurrenceFrequency.MONTHLY,
            startDate = LocalDate.of(2026, 1, 18),
            amount = BigDecimal("8.99"),
            categoryId = 10L,
            dayOfReference = 18,
            lastGeneratedDate = LocalDate.of(2026, 6, 18),
            color = 0x42A5F5,
            icon = "movie",
        )
        coEvery { recurringRuleRepository.getRule(7L) } returns existing
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 7L

        val viewModel = viewModel(route = RecurringRuleEditorRoute(ruleId = 7L))
        with(viewModel.uiState.value) {
            assertEquals("Disney+", name)
            assertEquals("8.99", amountInput)
            assertEquals("movie", icon)
        }

        viewModel.onNameChanged("Disney Plus")
        viewModel.save()

        with(saved.captured) {
            assertEquals(7L, id)
            assertEquals("Disney Plus", name)
            // Untouched: generation progress is preserved so movements are not re-created.
            assertEquals(LocalDate.of(2026, 6, 18), lastGeneratedDate)
        }
    }

    @Test
    fun `pausing from the editor persists the flag and keeps the watermark`() = runTest {
        val existing = RecurringRule(
            id = 7L,
            name = "Disney+",
            type = TransactionType.EXPENSE,
            currency = eur,
            accountId = 1L,
            frequency = RecurrenceFrequency.MONTHLY,
            startDate = LocalDate.of(2026, 1, 18),
            amount = BigDecimal("8.99"),
            dayOfReference = 18,
            lastGeneratedDate = LocalDate.of(2026, 6, 18),
        )
        coEvery { recurringRuleRepository.getRule(7L) } returns existing
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 7L

        val viewModel = viewModel(route = RecurringRuleEditorRoute(ruleId = 7L))
        assertFalse(viewModel.uiState.value.isPaused)
        viewModel.hasUnsavedChanges.test {
            assertFalse(awaitItem())
            viewModel.onPausedToggled(true)
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.save()

        assertTrue(saved.captured.isPaused)
        assertEquals(LocalDate.of(2026, 6, 18), saved.captured.lastGeneratedDate)
    }

    @Test
    fun `resuming from the editor moves the watermark to yesterday instead of back-filling`() = runTest {
        val existing = RecurringRule(
            id = 7L,
            name = "Disney+",
            type = TransactionType.EXPENSE,
            currency = eur,
            accountId = 1L,
            frequency = RecurrenceFrequency.MONTHLY,
            startDate = LocalDate.of(2026, 1, 18),
            amount = BigDecimal("8.99"),
            dayOfReference = 18,
            lastGeneratedDate = LocalDate.of(2026, 3, 18),
            isPaused = true,
        )
        coEvery { recurringRuleRepository.getRule(7L) } returns existing
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 7L

        val viewModel = viewModel(route = RecurringRuleEditorRoute(ruleId = 7L))
        assertTrue(viewModel.uiState.value.isPaused)
        viewModel.onPausedToggled(false)
        viewModel.save()

        assertFalse(saved.captured.isPaused)
        // April, May and June stay unrecorded: the pause meant "skip", not "later".
        assertEquals(today.minusDays(1), saved.captured.lastGeneratedDate)
    }

    @Test
    fun `editing preserves the reminder watermark so an edit does not re-notify`() = runTest {
        val existing = RecurringRule(
            id = 7L,
            name = "Disney+",
            type = TransactionType.EXPENSE,
            currency = eur,
            accountId = 1L,
            frequency = RecurrenceFrequency.MONTHLY,
            startDate = LocalDate.of(2026, 1, 18),
            amount = BigDecimal("8.99"),
            categoryId = 10L,
            dayOfReference = 18,
            lastGeneratedDate = LocalDate.of(2026, 6, 18),
            lastReminderDate = LocalDate.of(2026, 7, 18),
        )
        coEvery { recurringRuleRepository.getRule(7L) } returns existing
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 7L

        val viewModel = viewModel(route = RecurringRuleEditorRoute(ruleId = 7L))
        viewModel.onNameChanged("Disney Plus")
        viewModel.save()

        assertEquals(LocalDate.of(2026, 7, 18), saved.captured.lastReminderDate)
    }

    @Test
    fun `editing a rule tied to an archived account keeps that account resolvable and saves`() = runTest {
        val archived = account(3L, eur).copy(isArchived = true)
        val existing = RecurringRule(
            id = 8L,
            name = "Gym",
            type = TransactionType.EXPENSE,
            currency = eur,
            accountId = 3L,
            frequency = RecurrenceFrequency.MONTHLY,
            startDate = LocalDate.of(2026, 1, 10),
            amount = BigDecimal("30.00"),
            categoryId = 10L,
            dayOfReference = 10,
            lastGeneratedDate = LocalDate.of(2026, 7, 10),
        )
        coEvery { recurringRuleRepository.getRule(8L) } returns existing
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 8L

        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(ruleId = 8L),
            accounts = listOf(account(1L, eur), archived),
        )

        // The archived account the rule points to is still in the pickable list.
        assertEquals(3L, viewModel.uiState.value.accountId)
        assertEquals(listOf(1L, 3L), viewModel.uiState.value.accounts.map { it.id })

        viewModel.onAmountChanged("35,00")
        viewModel.save()

        viewModel.events.test {
            assertEquals(RecurringRuleEditorEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(3L, saved.captured.accountId)
        assertEquals(BigDecimal("35.00"), saved.captured.amount)
    }

    @Test
    fun `a suggestion prefill seeds every field and saving never back-fills history`() = runTest {
        val saved = slot<RecurringRule>()
        coEvery { recurringRuleRepository.upsert(capture(saved)) } returns 1L
        // The suggestion's next expected occurrence is in the future (ADR 43).
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(
                initialTypeName = "EXPENSE",
                initialName = "Netflix",
                initialAmountInput = "12.99",
                initialFrequencyName = "MONTHLY",
                initialStartDateEpochDay = LocalDate.of(2026, 8, 15).toEpochDay(),
                initialAccountId = 2L,
                initialCategoryId = 10L,
            ),
        )

        with(viewModel.uiState.value) {
            assertTrue(isNew)
            assertEquals("Netflix", name)
            // Rescaled to the prefilled account's currency: JPY has no decimals.
            assertEquals("13", amountInput)
            assertEquals(RecurrenceFrequency.MONTHLY, frequency)
            assertEquals(LocalDate.of(2026, 8, 15), startDate)
            assertEquals(2L, accountId)
            assertEquals(10L, categoryId)
        }
        // A prefill is a starting point, not an edit: backing out loses nothing.
        assertFalse(viewModel.hasUnsavedChanges.value)

        viewModel.save()

        assertEquals(LocalDate.of(2026, 8, 15), saved.captured.startDate)
        assertEquals(15, saved.captured.dayOfReference)
        // The start date is after today, so there is no past occurrence to
        // back-fill: the seeded watermark is empty and the history untouched.
        assertNull(saved.captured.lastGeneratedDate)
    }

    @Test
    fun `a prefill pointing at deleted ids falls back to the create defaults`() = runTest {
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(
                initialTypeName = "EXPENSE",
                initialAccountId = 99L,
                initialCategoryId = 88L,
            ),
        )

        with(viewModel.uiState.value) {
            // The dropped ids resolve to the plain defaults: first account,
            // seeded subscriptions category.
            assertEquals(1L, accountId)
            assertEquals(10L, categoryId)
        }
    }

    @Test
    fun `a variable-amount prefill forces confirm mode like the toggle does`() = runTest {
        val viewModel = viewModel(
            route = RecurringRuleEditorRoute(
                initialTypeName = "EXPENSE",
                initialName = "Bolletta luce",
                initialAmountInput = "45.30",
                initialVariableAmount = true,
                initialFrequencyName = "MONTHLY",
            ),
        )

        with(viewModel.uiState.value) {
            assertTrue(isVariableAmount)
            assertEquals(RecurrenceMode.CONFIRM, mode)
        }
    }
}
