package com.callbackdev.saldo.feature.transactions

import app.cash.turbine.test
import com.callbackdev.saldo.core.common.prefs.RenewalReminderPreferences
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.usecase.ObserveConversionStateUseCase
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.Tag
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import com.callbackdev.saldo.core.domain.repository.TagRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.undo.UndoDeleteCoordinator
import com.callbackdev.saldo.core.domain.undo.UndoableDelete
import com.callbackdev.saldo.navigation.TransactionEditorRoute
import com.callbackdev.saldo.testing.CountingTransactionRunner
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.IOException
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Currency

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class TransactionEditorViewModelTest {

    private val eur = Currency.getInstance("EUR")
    private val usd = Currency.getInstance("USD")
    private val jpy = Currency.getInstance("JPY")

    // Fixed at 2026-07-08 12:15 in Rome (UTC+2 in July).
    private val clock = Clock.fixed(
        Instant.parse("2026-07-08T10:15:00Z"),
        ZoneId.of("Europe/Rome"),
    )

    private val transactionRunner = CountingTransactionRunner()
    private val transactionRepository = mockk<TransactionRepository>(relaxUnitFun = true)
    private val accountRepository = mockk<AccountRepository>()
    private val categoryRepository = mockk<CategoryRepository>()
    private val tagRepository = mockk<TagRepository>(relaxUnitFun = true)
    private val recurringRuleRepository = mockk<RecurringRuleRepository>(relaxUnitFun = true)
    private val userPreferences = mockk<UserPreferencesRepository>(relaxUnitFun = true)
    private val undoCoordinator = UndoDeleteCoordinator()
    private val observeConversionState = mockk<ObserveConversionStateUseCase>()

    private fun account(
        id: Long,
        currency: Currency = eur,
        archived: Boolean = false,
    ) = Account(
        id = id,
        name = "Account $id",
        type = AccountType.CHECKING,
        currency = currency,
        initialBalance = BigDecimal.ZERO,
        isArchived = archived,
    )

    private val checking = account(id = 1L)
    private val cash = account(id = 2L)
    private val dollars = account(id = 3L, currency = usd)
    private val yen = account(id = 4L, currency = jpy)

    private val groceries = Category(
        id = 10L,
        name = "Groceries",
        type = CategoryType.EXPENSE,
        color = 0x66BB6A,
        icon = "shopping_cart",
    )
    private val salary = Category(
        id = 20L,
        name = "Salary",
        type = CategoryType.INCOME,
        color = 0x43A047,
        icon = "payments",
    )

    private fun viewModel(
        route: TransactionEditorRoute = TransactionEditorRoute(),
        accounts: List<Account> = listOf(checking, cash, dollars, yen),
        categories: List<Category> = listOf(groceries, salary),
        tags: List<Tag> = emptyList(),
        lastUsedAccountId: Long? = null,
        defaultAccountId: Long? = null,
        counterpartyNames: List<String> = emptyList(),
        remindersEnabled: Boolean = true,
        clock: Clock = this.clock,
    ): TransactionEditorViewModel {
        every { accountRepository.observeAccountsWithBalance() } returns
            flowOf(accounts.map { AccountWithBalance(it, BigDecimal.ZERO) })
        every { categoryRepository.observeCategories() } returns flowOf(categories)
        every { tagRepository.observeTags() } returns flowOf(tags)
        every { userPreferences.lastUsedAccountId } returns flowOf(lastUsedAccountId)
        every { userPreferences.defaultAccountId } returns flowOf(defaultAccountId)
        every { transactionRepository.observeCounterpartyNames() } returns flowOf(counterpartyNames)
        every { userPreferences.renewalReminderPreferences } returns flowOf(
            RenewalReminderPreferences(enabled = remindersEnabled, leadDays = 3),
        )
        coEvery { transactionRepository.upsert(any()) } returns SAVED_ID
        coEvery { tagRepository.upsert(any()) } returns NEW_TAG_ID
        every { userPreferences.primaryCurrencyOverride } returns flowOf(null)
        every { observeConversionState() } returns flowOf(ConversionState.INACTIVE)
        return TransactionEditorViewModel(
            route = route,
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            categoryRepository = categoryRepository,
            tagRepository = tagRepository,
            recurringRuleRepository = recurringRuleRepository,
            userPreferences = userPreferences,
            undoCoordinator = undoCoordinator,
            transactionRunner = transactionRunner,
            observeConversionState = observeConversionState,
            clock = clock,
        )
    }

    /** The app was closed by Android with a movement half written. */
    @Test
    fun `a new editor takes up the draft of the one that died, still unsaved`() = runTest {
        val died = viewModel(lastUsedAccountId = 1L)
        collectState(died)
        died.onTypeChanged(TransactionType.INCOME)
        died.onAmountChanged("12.5")
        died.onAccountSelected(cash)
        died.onDescriptionChanged("Half a sentence")
        died.onDateSelected(LocalDate.of(2026, 7, 1))
        val draft = checkNotNull(died.draft.save())

        val editor = viewModel(lastUsedAccountId = 1L)
        collectState(editor)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { editor.hasUnsavedChanges.collect {} }
        editor.draft.restore(draft)

        with(editor.uiState.value) {
            assertEquals(TransactionType.INCOME, type)
            assertEquals("12.5", amountInput)
            assertEquals(cash, account)
            assertEquals("Half a sentence", description)
            assertEquals(LocalDate.of(2026, 7, 1), date)
        }
        assertTrue(editor.hasUnsavedChanges.value)
    }

    @Test
    fun `an untouched editor leaves no draft, and an unreadable one is ignored`() = runTest {
        val editor = viewModel(lastUsedAccountId = 1L)
        collectState(editor)
        editor.draft.restore("{")
        assertEquals("", editor.uiState.value.amountInput)
        assertNull(editor.draft.save())
    }

    /** The movement is written: a preference that fails must not ask to save it again. */
    @Test
    fun `a failed preference write does not fail the save`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(any()) } returns SAVED_ID
        coEvery { userPreferences.setLastUsedAccountId(any()) } throws IOException("disk full")

        viewModel.onAmountChanged("12.5")
        viewModel.onCategorySelected(groceries.id)
        viewModel.save()

        viewModel.events.test {
            assertEquals(TransactionEditorEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, transactionRunner.runs)
    }

    /** Keeps [TransactionEditorViewModel.uiState] hot for the whole test. */
    private fun TestScope.collectState(viewModel: TransactionEditorViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
    }

    @Test
    fun `new movement defaults to an expense today on the last used account`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 2L)
        collectState(viewModel)

        val state = viewModel.uiState.value
        assertEquals(TransactionType.EXPENSE, state.type)
        assertEquals(LocalDate.of(2026, 7, 8), state.date)
        assertEquals(cash, state.account)
        assertEquals(listOf(groceries), state.categories)
    }

    @Test
    fun `without a last used account the first active account is preselected`() = runTest {
        val viewModel = viewModel(
            accounts = listOf(account(id = 9L, archived = true), checking, cash),
            lastUsedAccountId = null,
        )
        collectState(viewModel)

        assertEquals(checking, viewModel.uiState.value.account)
        // Archived accounts never appear among the pickable ones.
        assertEquals(
            listOf(checking.id, cash.id),
            viewModel.uiState.value.accounts.map { it.account.id },
        )
    }

    @Test
    fun `the explicit default account wins over the last used one`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 2L, defaultAccountId = 3L)
        collectState(viewModel)

        assertEquals(dollars, viewModel.uiState.value.account)
    }

    @Test
    fun `an archived default account falls back to the last used one`() = runTest {
        val archived = account(id = 9L, archived = true)
        val viewModel = viewModel(
            accounts = listOf(archived, checking, cash),
            lastUsedAccountId = 2L,
            defaultAccountId = 9L,
        )
        collectState(viewModel)

        assertEquals(cash, viewModel.uiState.value.account)
    }

    @Test
    fun `preselecting the default account is not counted as an unsaved change`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.hasUnsavedChanges.test {
            // The asynchronously preselected account is part of the baseline,
            // so an untouched new movement has nothing to lose.
            assertFalse(awaitItem())
            viewModel.onAmountChanged("12.50")
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `clearing the amount back to empty clears the unsaved-changes flag`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.hasUnsavedChanges.test {
            assertFalse(awaitItem())
            viewModel.onAmountChanged("12.50")
            assertTrue(awaitItem())
            viewModel.onAmountChanged("")
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `amount input is sanitized to the currency rules`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        // Beyond EUR's two decimals: extra digits are dropped.
        viewModel.onAmountChanged("12.509")
        assertEquals("12.50", viewModel.uiState.value.amountInput)

        viewModel.onAmountChanged("12.5")
        assertEquals("12.5", viewModel.uiState.value.amountInput)
    }

    @Test
    fun `saving an expense records a negative amount with tags and default account`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(tags = listOf(Tag("work", id = 5L)), lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onAmountChanged("12.5")
        viewModel.onCategorySelected(groceries.id)
        viewModel.onDescriptionChanged("  Weekly shop  ")
        viewModel.onTagToggled(Tag("work", id = 5L))
        viewModel.save()
        // A second tap while the editor is closing.
        viewModel.save()
        coVerify(exactly = 1) { transactionRepository.upsert(any()) }

        val transaction = saved.captured
        assertEquals(TransactionType.EXPENSE, transaction.type)
        assertEquals(BigDecimal("-12.50"), transaction.amount)
        assertEquals(eur, transaction.currency)
        assertEquals(checking.id, transaction.accountId)
        assertEquals(groceries.id, transaction.categoryId)
        assertEquals("Weekly shop", transaction.description)
        assertEquals(Instant.parse("2026-07-08T10:15:00Z"), transaction.timestamp)
        assertEquals(ZoneOffset.ofHours(2), transaction.zoneOffset)
        coVerify { tagRepository.setTagsForTransaction(SAVED_ID, listOf(5L)) }
        coVerify { userPreferences.setLastUsedAccountId(checking.id) }
        viewModel.events.test {
            assertEquals(TransactionEditorEvent.Saved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saving an income records a positive amount on the picked date`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onTypeChanged(TransactionType.INCOME)
        viewModel.onAmountChanged("900")
        viewModel.onCategorySelected(salary.id)
        viewModel.onDateSelected(LocalDate.of(2026, 7, 5))
        viewModel.save()

        val transaction = saved.captured
        assertEquals(TransactionType.INCOME, transaction.type)
        assertEquals(BigDecimal("900.00"), transaction.amount)
        // Same wall-clock time (12:15) moved to the picked day, still UTC+2.
        assertEquals(Instant.parse("2026-07-05T10:15:00Z"), transaction.timestamp)
    }

    @Test
    fun `picking a time saves the combined date and time with the zone offset`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onAmountChanged("5")
        viewModel.onCategorySelected(groceries.id)
        viewModel.onDateSelected(LocalDate.of(2026, 7, 5))
        viewModel.onTimeSelected(LocalTime.of(8, 45))
        viewModel.save()

        // 08:45 in Rome on 5 July (UTC+2) = 06:45 UTC.
        assertEquals(Instant.parse("2026-07-05T06:45:00Z"), saved.captured.timestamp)
        assertEquals(ZoneOffset.ofHours(2), saved.captured.zoneOffset)
    }

    @Test
    fun `editing exposes the stored local time of the movement`() = runTest {
        val existing = Transaction(
            id = 7L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-12.00"),
            currency = eur,
            accountId = checking.id,
            timestamp = Instant.parse("2026-07-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
        )
        coEvery { transactionRepository.getTransaction(7L) } returns existing
        every { tagRepository.observeTagsForTransaction(7L) } returns flowOf(emptyList())
        val viewModel = viewModel(route = TransactionEditorRoute(7L))
        collectState(viewModel)

        // 10:00 UTC at the stored +2 offset is 12:00 local.
        assertEquals(LocalTime.of(12, 0), viewModel.uiState.value.time)
    }

    @Test
    fun `a new movement in the hour the clocks repeat keeps the instant it was written`() = runTest {
        // Rome, 25 October 2026: 03:00 CEST becomes 02:00 CET, so 02:15 happens twice.
        // 01:15 UTC is the second 02:15, at +01:00.
        val secondPass = Clock.fixed(Instant.parse("2026-10-25T01:15:00Z"), ZoneId.of("Europe/Rome"))
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L, clock = secondPass)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onAmountChanged("5")
        viewModel.onCategorySelected(groceries.id)
        viewModel.save()

        assertEquals(Instant.parse("2026-10-25T01:15:00Z"), saved.captured.timestamp)
        assertEquals(ZoneOffset.ofHours(1), saved.captured.zoneOffset)
    }

    @Test
    fun `editing a movement written in the repeated hour keeps its instant`() = runTest {
        val existing = Transaction(
            id = 7L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-12.00"),
            currency = eur,
            accountId = checking.id,
            // The second 02:15 of 25 October 2026 in Rome.
            timestamp = Instant.parse("2026-10-25T01:15:00Z"),
            zoneOffset = ZoneOffset.ofHours(1),
            categoryId = groceries.id,
        )
        coEvery { transactionRepository.getTransaction(7L) } returns existing
        every { tagRepository.observeTagsForTransaction(7L) } returns flowOf(emptyList())
        val saved = slot<Transaction>()
        val viewModel = viewModel(route = TransactionEditorRoute(7L))
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns 7L

        viewModel.onAmountChanged("13")
        viewModel.save()

        assertEquals(existing.timestamp, saved.captured.timestamp)
        assertEquals(existing.zoneOffset, saved.captured.zoneOffset)
    }

    @Test
    fun `editing a movement written in another zone keeps its instant and its offset`() = runTest {
        val existing = Transaction(
            id = 7L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-12.00"),
            currency = eur,
            accountId = checking.id,
            // 20:00 in New York on 1 July (UTC-4), edited back in Rome (UTC+2).
            timestamp = Instant.parse("2026-07-02T00:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(-4),
            categoryId = groceries.id,
        )
        coEvery { transactionRepository.getTransaction(7L) } returns existing
        every { tagRepository.observeTagsForTransaction(7L) } returns flowOf(emptyList())
        val saved = slot<Transaction>()
        val viewModel = viewModel(route = TransactionEditorRoute(7L))
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns 7L

        viewModel.onAmountChanged("13")
        viewModel.save()

        assertEquals(existing.timestamp, saved.captured.timestamp)
        assertEquals(existing.zoneOffset, saved.captured.zoneOffset)
    }

    @Test
    fun `a time picked in the repeated hour is read in the offset the editor opened in`() = runTest {
        // Opened at 02:40 CET, the second pass: 02:20 picked now is the second 02:20.
        val secondPass = Clock.fixed(Instant.parse("2026-10-25T01:40:00Z"), ZoneId.of("Europe/Rome"))
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L, clock = secondPass)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onAmountChanged("5")
        viewModel.onCategorySelected(groceries.id)
        viewModel.onTimeSelected(LocalTime.of(2, 20))
        viewModel.save()

        assertEquals(Instant.parse("2026-10-25T01:20:00Z"), saved.captured.timestamp)
        assertEquals(ZoneOffset.ofHours(1), saved.captured.zoneOffset)
    }

    @Test
    fun `a transfer is a single record with both legs`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onCategorySelected(groceries.id) // must not leak into the transfer
        viewModel.onTypeChanged(TransactionType.TRANSFER)
        viewModel.onToAccountSelected(cash)
        viewModel.onAmountChanged("50")
        viewModel.save()

        val transaction = saved.captured
        assertEquals(TransactionType.TRANSFER, transaction.type)
        assertEquals(BigDecimal("-50.00"), transaction.amount)
        assertEquals(checking.id, transaction.accountId)
        assertEquals(cash.id, transaction.transferAccountId)
        assertEquals(BigDecimal("50.00"), transaction.transferAmount)
        assertEquals(eur, transaction.transferCurrency)
        assertNull(transaction.categoryId)
    }

    @Test
    fun `a cross-currency transfer requires the received amount`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onTypeChanged(TransactionType.TRANSFER)
        viewModel.onToAccountSelected(dollars)
        viewModel.onAmountChanged("50")
        viewModel.save()

        assertTrue(viewModel.uiState.value.showValidation)
        coVerify(exactly = 0) { transactionRepository.upsert(any()) }

        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID
        viewModel.onToAmountChanged("54.2")
        viewModel.save()

        assertEquals(BigDecimal("-50.00"), saved.captured.amount)
        assertEquals(BigDecimal("54.20"), saved.captured.transferAmount)
        assertEquals(usd, saved.captured.transferCurrency)
    }

    @Test
    fun `swapping a same-currency transfer keeps the amount on both legs`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onTypeChanged(TransactionType.TRANSFER)
        viewModel.onToAccountSelected(cash)
        viewModel.onAmountChanged("50")
        viewModel.onSwapAccounts()

        val state = viewModel.uiState.value
        assertEquals(cash, state.account)
        assertEquals(checking, state.toAccount)
        assertEquals("50", state.amountInput)
    }

    @Test
    fun `swapping a cross-currency transfer moves each amount with its account`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onTypeChanged(TransactionType.TRANSFER)
        viewModel.onToAccountSelected(dollars)
        viewModel.onAmountChanged("50")
        viewModel.onToAmountChanged("54.2")
        viewModel.onSwapAccounts()

        val state = viewModel.uiState.value
        assertEquals(dollars, state.account)
        assertEquals(checking, state.toAccount)
        assertEquals("54.2", state.amountInput)
        assertEquals("50", state.toAmountInput)
    }

    @Test
    fun `swapping is ignored outside a transfer`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onAmountChanged("12.5")
        viewModel.onSwapAccounts()

        val state = viewModel.uiState.value
        assertEquals(checking, state.account)
        assertEquals("12.5", state.amountInput)
    }

    @Test
    fun `an expense without category is not saved`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onAmountChanged("5")
        viewModel.save()

        assertTrue(viewModel.uiState.value.showValidation)
        assertFalse(viewModel.uiState.value.isCategoryValid)
        coVerify(exactly = 0) { transactionRepository.upsert(any()) }
    }

    @Test
    fun `a refund income uses expense categories and persists the flag`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onTypeChanged(TransactionType.INCOME)
        assertEquals(listOf(salary), viewModel.uiState.value.categories)
        viewModel.onRefundChanged(true)
        assertEquals(listOf(groceries), viewModel.uiState.value.categories)

        viewModel.onAmountChanged("8")
        viewModel.onCategorySelected(groceries.id)
        viewModel.save()

        assertTrue(saved.captured.isRefund)
        assertEquals(BigDecimal("8.00"), saved.captured.amount)
        assertEquals(groceries.id, saved.captured.categoryId)
    }

    @Test
    fun `switching account rescales the typed amount to the new currency`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onAmountChanged("12.5")
        viewModel.onAccountSelected(yen)

        assertEquals("13", viewModel.uiState.value.amountInput)
        assertEquals(jpy, viewModel.uiState.value.currency)
    }

    @Test
    fun `editing loads the movement and locks the type of a transfer`() = runTest {
        val existing = Transaction(
            id = 7L,
            type = TransactionType.TRANSFER,
            amount = BigDecimal("-50.00"),
            currency = eur,
            accountId = checking.id,
            timestamp = Instant.parse("2026-07-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            transferAccountId = cash.id,
            transferAmount = BigDecimal("50.00"),
            transferCurrency = eur,
            description = "Top up",
        )
        coEvery { transactionRepository.getTransaction(7L) } returns existing
        every { tagRepository.observeTagsForTransaction(7L) } returns
            flowOf(listOf(Tag("work", id = 5L)))
        val viewModel = viewModel(
            route = TransactionEditorRoute(7L),
            tags = listOf(Tag("work", id = 5L)),
        )
        collectState(viewModel)

        val state = viewModel.uiState.value
        assertFalse(state.isNew)
        assertTrue(state.isTypeLocked)
        assertEquals(TransactionType.TRANSFER, state.type)
        assertEquals("50", state.amountInput)
        assertEquals(checking, state.account)
        assertEquals(cash, state.toAccount)
        assertEquals(LocalDate.of(2026, 7, 1), state.date)
        assertEquals("Top up", state.description)
        assertEquals(listOf(5L), state.selectedTags.map { it.id })
    }

    @Test
    fun `duplicating copies what the user chose, dates the copy now and starts clean`() = runTest {
        val source = Transaction(
            id = 7L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-12.50"),
            currency = eur,
            accountId = cash.id,
            timestamp = Instant.parse("2026-06-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
            description = "Pizza",
            note = "with friends",
            isExcludedFromStats = true,
            counterparty = "Luca",
            recurringRuleId = 3L,
            recurringOccurrenceDate = LocalDate.of(2026, 6, 1),
            hasReminder = true,
            lastReminderDate = LocalDate.of(2026, 5, 30),
        )
        coEvery { transactionRepository.getTransaction(7L) } returns source
        every { tagRepository.observeTagsForTransaction(7L) } returns flowOf(listOf(Tag("work", id = 5L)))
        val viewModel = viewModel(
            route = TransactionEditorRoute(duplicateOfId = 7L),
            tags = listOf(Tag("work", id = 5L)),
        )
        collectState(viewModel)

        val state = viewModel.uiState.value
        assertTrue(state.isNew)
        assertEquals(TransactionType.EXPENSE, state.type)
        assertEquals("12.5", state.amountInput)
        assertEquals(cash, state.account)
        assertEquals(groceries.id, state.categoryId)
        assertEquals("Pizza", state.description)
        assertEquals("with friends", state.note)
        assertEquals(listOf(5L), state.selectedTags.map { it.id })
        assertTrue(state.isCounterparty)
        assertEquals("Luca", state.counterparty)
        assertTrue(state.isExcludedFromStats)
        // Dated now, not on the original's day; nothing of the original's own.
        assertEquals(LocalDate.of(2026, 7, 8), state.date)
        assertEquals(LocalTime.of(12, 15), state.time)
        assertFalse(state.isRecurring)
        assertFalse(state.hasReminder)
        assertFalse(state.duplicateAccountReplaced)
        // The prefill is the baseline: leaving untouched asks nothing.
        assertFalse(viewModel.hasUnsavedChanges.value)

        val slot = slot<Transaction>()
        coEvery { transactionRepository.upsert(capture(slot)) } returns SAVED_ID
        viewModel.save()

        val saved = slot.captured
        assertEquals(0L, saved.id)
        assertEquals(BigDecimal("-12.50"), saved.amount)
        assertEquals(cash.id, saved.accountId)
        assertNull(saved.recurringRuleId)
        assertNull(saved.recurringOccurrenceDate)
        assertFalse(saved.isPending)
        assertFalse(saved.hasReminder)
        assertNull(saved.lastReminderDate)
        assertEquals("Luca", saved.counterparty)
    }

    @Test
    fun `duplicating from an archived account falls back to the default and says so`() = runTest {
        val archived = account(id = 9L, archived = true)
        val source = Transaction(
            id = 7L,
            type = TransactionType.TRANSFER,
            amount = BigDecimal("-50.00"),
            currency = eur,
            accountId = archived.id,
            timestamp = Instant.parse("2026-06-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            transferAccountId = cash.id,
            transferAmount = BigDecimal("50.00"),
            transferCurrency = eur,
        )
        coEvery { transactionRepository.getTransaction(7L) } returns source
        every { tagRepository.observeTagsForTransaction(7L) } returns flowOf(emptyList())
        val viewModel = viewModel(
            route = TransactionEditorRoute(duplicateOfId = 7L),
            accounts = listOf(checking, cash, archived),
            defaultAccountId = checking.id,
        )
        collectState(viewModel)

        val state = viewModel.uiState.value
        assertEquals(checking, state.account)
        assertEquals(cash, state.toAccount)
        assertEquals("50", state.amountInput)
        assertTrue(state.duplicateAccountReplaced)
    }

    @Test
    fun `editing a generated movement surfaces the recurring flag and rule name`() = runTest {
        val existing = Transaction(
            id = 7L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-12.99"),
            currency = eur,
            accountId = checking.id,
            timestamp = Instant.parse("2026-07-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
            recurringRuleId = 3L,
        )
        coEvery { transactionRepository.getTransaction(7L) } returns existing
        every { tagRepository.observeTagsForTransaction(7L) } returns flowOf(emptyList())
        coEvery { recurringRuleRepository.getRule(3L) } returns RecurringRule(
            id = 3L,
            name = "Netflix",
            type = TransactionType.EXPENSE,
            currency = eur,
            accountId = checking.id,
            frequency = RecurrenceFrequency.MONTHLY,
            startDate = LocalDate.of(2026, 1, 7),
        )
        val viewModel = viewModel(route = TransactionEditorRoute(7L))
        collectState(viewModel)

        val state = viewModel.uiState.value
        assertTrue(state.isRecurring)
        assertEquals("Netflix", state.recurringRuleName)
    }

    @Test
    fun `a manual movement is not flagged as recurring`() = runTest {
        val existing = Transaction(
            id = 8L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-5.00"),
            currency = eur,
            accountId = checking.id,
            timestamp = Instant.parse("2026-07-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
        )
        coEvery { transactionRepository.getTransaction(8L) } returns existing
        every { tagRepository.observeTagsForTransaction(8L) } returns flowOf(emptyList())
        val viewModel = viewModel(route = TransactionEditorRoute(8L))
        collectState(viewModel)

        assertFalse(viewModel.uiState.value.isRecurring)
        assertNull(viewModel.uiState.value.recurringRuleName)
    }

    @Test
    fun `saving an edit keeps the id and the fields the form does not touch`() = runTest {
        val existing = Transaction(
            id = 7L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-12.00"),
            currency = eur,
            accountId = checking.id,
            timestamp = Instant.parse("2026-07-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
            note = "keep me",
            recurringRuleId = 3L,
        )
        coEvery { transactionRepository.getTransaction(7L) } returns existing
        every { tagRepository.observeTagsForTransaction(7L) } returns flowOf(emptyList())
        coEvery { recurringRuleRepository.getRule(3L) } returns null
        val saved = slot<Transaction>()
        val viewModel = viewModel(route = TransactionEditorRoute(7L))
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns 7L

        viewModel.onAmountChanged("125") // was 12
        viewModel.save()

        assertEquals(7L, saved.captured.id)
        assertEquals(BigDecimal("-125.00"), saved.captured.amount)
        // The note is an editable field now, so it round-trips through the form
        // rather than being carried over: untouched, it comes back unchanged.
        assertEquals("keep me", saved.captured.note)
        assertEquals(3L, saved.captured.recurringRuleId)
    }

    @Test
    fun `a typed note is saved and a blank one persists as no note`() = runTest {
        // An editor each: one that has saved is closing and saves no more.
        fun savedNote(typed: String): String? {
            val saved = slot<Transaction>()
            val viewModel = viewModel(lastUsedAccountId = 1L)
            collectState(viewModel)
            // After viewModel(): its own upsert stub would otherwise replace this one.
            coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID
            viewModel.onAmountChanged("10")
            viewModel.onCategorySelected(groceries.id)
            viewModel.onNoteChanged(typed)
            viewModel.save()
            return saved.captured.note
        }

        assertEquals("Diviso con Luca, mi deve 5", savedNote("  Diviso con Luca, mi deve 5  "))
        // Whitespace only is not a note: it must not persist as an empty string,
        // or the ledger search would carry a row with a blank note forever.
        assertNull(savedNote("   "))
    }

    @Test
    fun `editing loads the stored note and clearing it marks the form dirty`() = runTest {
        val existing = Transaction(
            id = 8L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-12.00"),
            currency = eur,
            accountId = checking.id,
            timestamp = Instant.parse("2026-07-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
            note = "scontrino nel cassetto",
        )
        coEvery { transactionRepository.getTransaction(8L) } returns existing
        every { tagRepository.observeTagsForTransaction(8L) } returns flowOf(emptyList())
        val viewModel = viewModel(route = TransactionEditorRoute(8L))
        collectState(viewModel)

        assertEquals("scontrino nel cassetto", viewModel.uiState.value.note)

        viewModel.hasUnsavedChanges.test {
            assertFalse(awaitItem())
            viewModel.onNoteChanged("")
            assertTrue(awaitItem())
            // Back to the stored text: the form is clean again.
            viewModel.onNoteChanged("scontrino nel cassetto")
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting an edited movement removes it and hands it to the undo coordinator`() = runTest {
        val existing = Transaction(
            id = 7L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-12.00"),
            currency = eur,
            accountId = checking.id,
            timestamp = Instant.parse("2026-07-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
        )
        coEvery { transactionRepository.getTransaction(7L) } returns existing
        every { tagRepository.observeTagsForTransaction(7L) } returns
            flowOf(listOf(Tag("work", id = 5L)))
        val viewModel = viewModel(route = TransactionEditorRoute(7L))
        collectState(viewModel)

        viewModel.delete()
        viewModel.delete()

        coVerify(exactly = 1) { transactionRepository.delete(existing) }
        undoCoordinator.events.test {
            val event = awaitItem() as UndoableDelete.Movement
            assertEquals(existing, event.transaction)
            assertEquals(listOf(5L), event.tagIds)
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.events.test {
            assertEquals(TransactionEditorEvent.Deleted, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `marking a movement as a loan forces the exclusion and saves the counterparty`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onAmountChanged("50")
        viewModel.onCategorySelected(groceries.id)
        viewModel.onCounterpartyToggled(true)
        viewModel.onCounterpartyChanged("  Marta  ")

        assertTrue(viewModel.uiState.value.isExcludedFromStats)
        viewModel.save()

        assertEquals("Marta", saved.captured.counterparty)
        assertTrue(saved.captured.isExcludedFromStats)
        assertEquals(BigDecimal("-50.00"), saved.captured.amount)
    }

    @Test
    fun `the exclusion switch is inert while the loan mark is on`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onCounterpartyToggled(true)
        viewModel.onExcludedFromStatsChanged(false)

        assertTrue(viewModel.uiState.value.isExcludedFromStats)
    }

    @Test
    fun `removing the loan mark gives the exclusion flag back with the chosen value`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        // The user had excluded the movement by hand before marking it a loan.
        viewModel.onExcludedFromStatsChanged(true)
        viewModel.onCounterpartyToggled(true)
        viewModel.onCounterpartyToggled(false)
        assertTrue(viewModel.uiState.value.isExcludedFromStats)

        // Starting from an unchecked flag, removing the mark leaves it unchecked.
        viewModel.onExcludedFromStatsChanged(false)
        viewModel.onCounterpartyToggled(true)
        viewModel.onCounterpartyToggled(false)
        assertFalse(viewModel.uiState.value.isExcludedFromStats)

        viewModel.onAmountChanged("10")
        viewModel.onCategorySelected(groceries.id)
        viewModel.save()
        // The name typed before the mark was removed does not travel with the save.
        assertNull(saved.captured.counterparty)
        assertFalse(saved.captured.isExcludedFromStats)
    }

    @Test
    fun `a loan without a name is not saved`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onAmountChanged("50")
        viewModel.onCategorySelected(groceries.id)
        viewModel.onCounterpartyToggled(true)
        viewModel.onCounterpartyChanged("   ")
        viewModel.save()

        assertTrue(viewModel.uiState.value.showValidation)
        assertFalse(viewModel.uiState.value.isCounterpartyValid)
        coVerify(exactly = 0) { transactionRepository.upsert(any()) }
    }

    @Test
    fun `a transfer drops the loan section and its counterparty`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onCounterpartyToggled(true)
        viewModel.onCounterpartyChanged("Marta")
        viewModel.onTypeChanged(TransactionType.TRANSFER)
        viewModel.onToAccountSelected(cash)
        viewModel.onAmountChanged("50")
        viewModel.save()

        assertNull(saved.captured.counterparty)
        assertFalse(saved.captured.isExcludedFromStats)
    }

    @Test
    fun `editing a loan loads its counterparty and marks the form dirty when renamed`() = runTest {
        val existing = Transaction(
            id = 9L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-30.00"),
            currency = eur,
            accountId = checking.id,
            timestamp = Instant.parse("2026-07-01T10:00:00Z"),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
            isExcludedFromStats = true,
            counterparty = "Marta",
        )
        coEvery { transactionRepository.getTransaction(9L) } returns existing
        every { tagRepository.observeTagsForTransaction(9L) } returns flowOf(emptyList())
        val viewModel = viewModel(route = TransactionEditorRoute(9L))
        collectState(viewModel)

        assertTrue(viewModel.uiState.value.isCounterparty)
        assertEquals("Marta", viewModel.uiState.value.counterparty)

        viewModel.hasUnsavedChanges.test {
            assertFalse(awaitItem())
            viewModel.onCounterpartyChanged("Marta R.")
            assertTrue(awaitItem())
            viewModel.onCounterpartyChanged("Marta")
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a prefilled repayment opens ready to save and asks nothing on the way out`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(
            route = TransactionEditorRoute(
                initialTypeName = TransactionType.INCOME.name,
                initialCounterparty = "Marta",
                initialAmountInput = "70.00",
            ),
            lastUsedAccountId = 1L,
        )
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        val state = viewModel.uiState.value
        assertEquals(TransactionType.INCOME, state.type)
        assertEquals("70.00", state.amountInput)
        assertEquals("Marta", state.counterparty)
        assertTrue(state.isCounterparty)
        assertTrue(state.isExcludedFromStats)
        // The prefill is the baseline: leaving without touching anything is not a loss.
        assertFalse(viewModel.hasUnsavedChanges.value)

        viewModel.onCategorySelected(salary.id)
        viewModel.save()

        assertEquals(BigDecimal("70.00"), saved.captured.amount)
        assertEquals("Marta", saved.captured.counterparty)
        assertTrue(saved.captured.isExcludedFromStats)
    }

    @Test
    fun `counterparty suggestions offer each known person once, minus the exact match`() = runTest {
        val viewModel = viewModel(
            lastUsedAccountId = 1L,
            counterpartyNames = listOf("marta", "Marta", "Luca", "Sara"),
        )
        collectState(viewModel)

        // Nothing suggested until the movement is marked as a loan.
        assertEquals(emptyList<String>(), viewModel.uiState.value.counterpartySuggestions)

        viewModel.onCounterpartyToggled(true)
        assertEquals(
            listOf("marta", "Luca", "Sara"),
            viewModel.uiState.value.counterpartySuggestions,
        )

        viewModel.onCounterpartyChanged("mar")
        assertEquals(listOf("marta"), viewModel.uiState.value.counterpartySuggestions)

        // Once it matches a known name exactly, repeating it would be noise.
        viewModel.onCounterpartyChanged("MARTA")
        assertEquals(emptyList<String>(), viewModel.uiState.value.counterpartySuggestions)
    }

    @Test
    fun `creating a tag reuses an existing name case-insensitively`() = runTest {
        val viewModel = viewModel(tags = listOf(Tag("Work", id = 5L)), lastUsedAccountId = 1L)
        collectState(viewModel)

        viewModel.onCreateTag("  work ")

        coVerify(exactly = 0) { tagRepository.upsert(any()) }
        assertEquals(listOf(5L), viewModel.uiState.value.selectedTags.map { it.id })
    }

    private companion object {
        const val SAVED_ID = 42L
        const val NEW_TAG_ID = 77L
    }

    // --- Reminder for a future-dated movement (Phase 13, ADR 36) ---

    @Test
    fun `the reminder section appears only once the date is in the future`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)

        // Today: nothing to remind about.
        assertFalse(viewModel.uiState.value.hasReminderSection)

        viewModel.onDateSelected(LocalDate.of(2026, 8, 20))

        assertTrue(viewModel.uiState.value.hasReminderSection)
    }

    @Test
    fun `a reminder on a future movement is saved with the movement`() = runTest {
        val saved = slot<Transaction>()
        val viewModel = viewModel(lastUsedAccountId = 1L)
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onAmountChanged("212")
        viewModel.onCategorySelected(groceries.id)
        viewModel.onDateSelected(LocalDate.of(2026, 8, 20))
        viewModel.onReminderChanged(true)
        viewModel.save()

        assertTrue(saved.captured.hasReminder)
        // Nothing has been announced yet, so there is no watermark to carry.
        assertNull(saved.captured.lastReminderDate)
    }

    @Test
    fun `editing a movement keeps its reminder watermark when the date does not move`() = runTest {
        val stored = Transaction(
            id = SAVED_ID,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-212.00"),
            currency = eur,
            accountId = 1L,
            timestamp = LocalDate.of(2026, 8, 20).atTime(12, 0)
                .atZone(ZoneId.of("Europe/Rome")).toInstant(),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
            description = "Bollo auto",
            hasReminder = true,
            lastReminderDate = LocalDate.of(2026, 8, 18),
        )
        val saved = slot<Transaction>()
        coEvery { transactionRepository.getTransaction(SAVED_ID) } returns stored
        every { tagRepository.observeTagsForTransaction(SAVED_ID) } returns flowOf(emptyList())
        val viewModel = viewModel(route = TransactionEditorRoute(transactionId = SAVED_ID))
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        assertTrue(viewModel.uiState.value.hasReminder)
        viewModel.onDescriptionChanged("Bollo auto 2026")
        viewModel.save()

        assertEquals(LocalDate.of(2026, 8, 18), saved.captured.lastReminderDate)
    }

    @Test
    fun `moving the date re-arms the reminder by dropping the watermark`() = runTest {
        val stored = Transaction(
            id = SAVED_ID,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-212.00"),
            currency = eur,
            accountId = 1L,
            timestamp = LocalDate.of(2026, 8, 20).atTime(12, 0)
                .atZone(ZoneId.of("Europe/Rome")).toInstant(),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
            hasReminder = true,
            lastReminderDate = LocalDate.of(2026, 8, 18),
        )
        val saved = slot<Transaction>()
        coEvery { transactionRepository.getTransaction(SAVED_ID) } returns stored
        every { tagRepository.observeTagsForTransaction(SAVED_ID) } returns flowOf(emptyList())
        val viewModel = viewModel(route = TransactionEditorRoute(transactionId = SAVED_ID))
        collectState(viewModel)
        coEvery { transactionRepository.upsert(capture(saved)) } returns SAVED_ID

        viewModel.onDateSelected(LocalDate.of(2026, 9, 15))
        viewModel.save()

        assertTrue(saved.captured.hasReminder)
        assertNull(saved.captured.lastReminderDate)
    }

    @Test
    fun `toggling the reminder marks the form dirty`() = runTest {
        val stored = Transaction(
            id = SAVED_ID,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-212.00"),
            currency = eur,
            accountId = 1L,
            timestamp = LocalDate.of(2026, 8, 20).atTime(12, 0)
                .atZone(ZoneId.of("Europe/Rome")).toInstant(),
            zoneOffset = ZoneOffset.ofHours(2),
            categoryId = groceries.id,
        )
        coEvery { transactionRepository.getTransaction(SAVED_ID) } returns stored
        every { tagRepository.observeTagsForTransaction(SAVED_ID) } returns flowOf(emptyList())
        val viewModel = viewModel(route = TransactionEditorRoute(transactionId = SAVED_ID))
        collectState(viewModel)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.hasUnsavedChanges.collect {}
        }

        assertFalse(viewModel.hasUnsavedChanges.value)
        viewModel.onReminderChanged(true)

        assertTrue(viewModel.hasUnsavedChanges.value)
    }

    @Test
    fun `the editor reports reminders turned off in Settings`() = runTest {
        val viewModel = viewModel(lastUsedAccountId = 1L, remindersEnabled = false)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.remindersEnabled.collect {}
        }

        assertFalse(viewModel.remindersEnabled.value)
    }

    @Test
    fun `a prefilled amount opens on an account in its own currency`() = runTest {
        val route = TransactionEditorRoute(
            initialTypeName = TransactionType.INCOME.name,
            initialCounterparty = "Marta",
            initialAmountInput = "10.00",
            initialCurrencyCode = "USD",
        )
        val viewModel = viewModel(route = route, defaultAccountId = 1L)
        collectState(viewModel)

        assertEquals(dollars, viewModel.uiState.value.account)
        assertEquals("10.00", viewModel.uiState.value.amountInput)
    }

    @Test
    fun `with no account in the amount's currency the amount is left to type`() = runTest {
        val viewModel = viewModel(
            route = TransactionEditorRoute(initialAmountInput = "10.00", initialCurrencyCode = "USD"),
            accounts = listOf(checking, cash),
            defaultAccountId = 2L,
        )
        collectState(viewModel)

        assertEquals(cash, viewModel.uiState.value.account)
        assertEquals("", viewModel.uiState.value.amountInput)
    }
}
