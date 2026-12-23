package com.callbackdev.saldo.feature.widget

import app.cash.turbine.test
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.AccountWithBalance
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.quickentry.DescriptionUsage
import com.callbackdev.saldo.core.domain.quickentry.QuickEntryVocabulary
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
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
import java.time.ZoneOffset
import java.util.Currency

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class QuickEntryViewModelTest {

    private val eur = Currency.getInstance("EUR")

    // Fixed at 2026-07-08 12:15 in Rome (UTC+2 in July).
    private val clock = Clock.fixed(Instant.parse("2026-07-08T10:15:00Z"), ZoneId.of("Europe/Rome"))

    private val transactionRepository = mockk<TransactionRepository>(relaxUnitFun = true)
    private val accountRepository = mockk<AccountRepository>()
    private val categoryRepository = mockk<CategoryRepository>()
    private val userPreferences = mockk<UserPreferencesRepository>(relaxUnitFun = true)

    private val vocabularyProvider = mockk<QuickEntryVocabularyProvider> {
        every { vocabulary } returns QuickEntryVocabulary(
            groupingSeparator = '.',
            yesterdayWords = setOf("ieri"),
            todayWords = setOf("oggi"),
            tomorrowWords = setOf("domani"),
            weekdayWords = emptyMap(),
            dayBeforeMonth = true,
        )
        every { currencyMarkers(any()) } returns setOf("€", "eur")
    }

    private fun account(id: Long, archived: Boolean = false) = Account(
        id = id,
        name = "Account $id",
        type = AccountType.CHECKING,
        currency = eur,
        initialBalance = BigDecimal.ZERO,
        isArchived = archived,
    )

    private val checking = account(1L)
    private val cash = account(2L)

    private val groceries = Category(
        id = 10L,
        name = "Groceries",
        type = CategoryType.EXPENSE,
        color = 0x66BB6A,
        icon = "shopping_cart",
    )
    private val transport = Category(
        id = 11L,
        name = "Transport",
        type = CategoryType.EXPENSE,
        color = 0x42A5F5,
        icon = "commute",
    )

    private fun viewModel(
        route: QuickEntryRoute = QuickEntryRoute(TransactionType.EXPENSE, groceries.id),
        accounts: List<Account> = listOf(checking, cash),
        categories: List<Category> = listOf(groceries),
        defaultAccountId: Long? = null,
        lastUsedAccountId: Long? = null,
        mostUsed: List<Long> = emptyList(),
        clock: Clock = this.clock,
    ): QuickEntryViewModel {
        every { accountRepository.observeAccountsWithBalance() } returns
            flowOf(accounts.map { AccountWithBalance(it, BigDecimal.ZERO) })
        every { categoryRepository.observeCategories(any<CategoryType>()) } returns flowOf(categories)
        every { userPreferences.defaultAccountId } returns flowOf(defaultAccountId)
        every { userPreferences.lastUsedAccountId } returns flowOf(lastUsedAccountId)
        coEvery { transactionRepository.upsert(any()) } returns SAVED_ID
        coEvery { transactionRepository.mostUsedCategoryIds(any(), any(), any()) } returns mostUsed
        coEvery {
            transactionRepository.descriptionUsage(any(), any(), any(), any(), any())
        } returns emptyList()
        return QuickEntryViewModel(
            route = route,
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            categoryRepository = categoryRepository,
            userPreferences = userPreferences,
            vocabularyProvider = vocabularyProvider,
            clock = clock,
        )
    }

    @Test
    fun `the widget's category and account arrive preselected`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(groceries, state.category)
            assertEquals(checking.id, state.account?.account?.id)
        }
    }

    @Test
    fun `saving writes the movement with the right sign and remembers the account`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test { expectMostRecentItem() }
        viewModel.onAmountChanged("12,50")
        viewModel.save()

        val saved = slot<Transaction>()
        coVerify { transactionRepository.upsert(capture(saved)) }
        assertEquals(BigDecimal("-12.50"), saved.captured.amount)
        assertEquals(checking.id, saved.captured.accountId)
        assertEquals(groceries.id, saved.captured.categoryId)
        coVerify { userPreferences.setLastUsedAccountId(checking.id) }
    }

    @Test
    fun `an empty or zero amount cannot be saved`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            assertFalse(expectMostRecentItem().canSave)
            viewModel.onAmountChanged("0")
            assertFalse(expectMostRecentItem().canSave)
            viewModel.onAmountChanged("1")
            assertTrue(expectMostRecentItem().canSave)
        }
    }

    @Test
    fun `a second tap during the confirmation does not write the movement twice`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test { expectMostRecentItem() }
        viewModel.onAmountChanged("5")
        viewModel.save()
        viewModel.save()
        coVerify(exactly = 1) { transactionRepository.upsert(any()) }
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun `a failed write reports it instead of pretending to have saved`() = runTest {
        val viewModel = viewModel()
        coEvery { transactionRepository.upsert(any()) } throws IllegalStateException("disk full")
        viewModel.uiState.test { expectMostRecentItem() }
        viewModel.events.test {
            viewModel.onAmountChanged("5")
            viewModel.save()
            assertEquals(QuickEntryEvent.WriteFailed, awaitItem())
        }
        assertFalse(viewModel.uiState.value.isSaved)
    }

    @Test
    fun `an account the widget no longer has falls back to the app default`() = runTest {
        val viewModel = viewModel(
            route = QuickEntryRoute(TransactionType.EXPENSE, groceries.id),
            defaultAccountId = cash.id,
        )
        viewModel.uiState.test {
            assertEquals(cash.id, expectMostRecentItem().account?.account?.id)
        }
    }

    @Test
    fun `the confirmation carries the saved amount formatted`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test { expectMostRecentItem() }
        viewModel.onAmountChanged("12,50")
        viewModel.save()
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertTrue(state.isSaved)
            // Locale-dependent formatting, so assert the digits are there
            // rather than pinning a separator the test machine chooses.
            assertTrue(state.savedAmount.orEmpty().contains("12"))
        }
    }

    /**
     * Only a card about one category's budget names a category. From any other
     * door the sheet would land on a form that cannot save, so the most used
     * category is preselected - visibly, at the top of
     * the sheet, one tap from being changed.
     */
    @Test
    fun `with no category from the widget the most used one is preselected`() = runTest {
        val viewModel = viewModel(
            route = QuickEntryRoute(TransactionType.EXPENSE, categoryId = null),
            categories = listOf(groceries, transport),
            mostUsed = listOf(transport.id),
        )
        viewModel.uiState.test {
            assertEquals(transport, expectMostRecentItem().category)
        }
    }

    @Test
    fun `with no history at all it falls back to the first category rather than none`() = runTest {
        val viewModel = viewModel(
            route = QuickEntryRoute(TransactionType.EXPENSE, categoryId = null),
            categories = listOf(groceries, transport),
            mostUsed = emptyList(),
        )
        viewModel.uiState.test {
            assertEquals(groceries, expectMostRecentItem().category)
        }
    }

    /**
     * The Quick Settings tile sends no extras at all (ADR 41): the sheet must
     * resolve the account from the app's default chain and guess the category.
     */
    @Test
    fun `the tile's empty route resolves the default account and the most used category`() = runTest {
        val viewModel = viewModel(
            route = QuickEntryRoute(TransactionType.EXPENSE, categoryId = null),
            categories = listOf(groceries, transport),
            defaultAccountId = cash.id,
            mostUsed = listOf(transport.id),
        )
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(cash.id, state.account?.account?.id)
            assertEquals(transport, state.category)
            assertFalse(state.needsSetup)
        }
    }

    /**
     * The widget never opens the sheet on an empty app (its NotReady face is
     * the gate), but the tile has no gate: with no account the sheet must offer
     * the way into the app instead of a form that cannot save.
     */
    @Test
    fun `with no accounts at all the sheet asks for setup instead of showing a dead form`() = runTest {
        val viewModel = viewModel(
            route = QuickEntryRoute(TransactionType.EXPENSE, categoryId = null),
            accounts = emptyList(),
        )
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertTrue(state.needsSetup)
            assertFalse(state.canSave)
        }
    }

    @Test
    fun `a category the widget did send is never overridden by the guess`() = runTest {
        val viewModel = viewModel(
            route = QuickEntryRoute(TransactionType.EXPENSE, groceries.id),
            categories = listOf(groceries, transport),
            mostUsed = listOf(transport.id),
        )
        viewModel.uiState.test {
            assertEquals(groceries, expectMostRecentItem().category)
        }
    }

    @Test
    fun `the quick text line fills amount, description and date`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onQuickTextChanged("12,50 pizza ieri")
            val state = expectMostRecentItem()
            assertEquals("12.50", state.amountInput)
            assertEquals("pizza", state.description)
            // The clock is fixed at 2026-07-08 in Rome.
            assertEquals(LocalDate.of(2026, 7, 7), state.parsedDate)
            assertTrue(state.canSave)
        }
    }

    @Test
    fun `a word that is a category name suggests it and drops the redundant description`() = runTest {
        val viewModel = viewModel(categories = listOf(groceries, transport))
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onQuickTextChanged("12 transport")
            val state = expectMostRecentItem()
            assertEquals(transport, state.category)
            assertTrue(state.isCategorySuggested)
            assertEquals("", state.description)
        }
    }

    @Test
    fun `a category picked by hand is never overridden by the text`() = runTest {
        val viewModel = viewModel(categories = listOf(groceries, transport))
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onCategorySelected(groceries.id)
            viewModel.onQuickTextChanged("12 transport")
            val state = expectMostRecentItem()
            assertEquals(groceries, state.category)
            assertFalse(state.isCategorySuggested)
        }
    }

    @Test
    fun `the history stage suggests the habitual category after the debounce`() = runTest {
        val viewModel = viewModel(categories = listOf(groceries, transport))
        coEvery {
            transactionRepository.descriptionUsage(any(), any(), any(), any(), any())
        } returns List(3) { DescriptionUsage("pizza da mario", transport.id) }
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onQuickTextChanged("12,50 pizza")
            advanceUntilIdle()
            val state = expectMostRecentItem()
            assertEquals(transport, state.category)
            assertTrue(state.isCategorySuggested)
            // A history match never eats the word: the description keeps it.
            assertEquals("pizza", state.description)
        }
    }

    @Test
    fun `clearing the text restores the baseline category, date and description`() = runTest {
        val viewModel = viewModel(categories = listOf(groceries, transport))
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onQuickTextChanged("12 transport ieri")
            assertEquals(transport, expectMostRecentItem().category)
            viewModel.onQuickTextChanged("")
            advanceUntilIdle()
            val state = expectMostRecentItem()
            assertEquals(groceries, state.category)
            assertFalse(state.isCategorySuggested)
            assertNull(state.parsedDate)
            assertEquals("", state.description)
            assertEquals("", state.amountInput)
        }
    }

    @Test
    fun `a keypad edit wins over the parser until the text is cleared`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onQuickTextChanged("12,50 pizza")
            viewModel.onAmountChanged("20")
            viewModel.onQuickTextChanged("12,50 pizza sera")
            assertEquals("20", expectMostRecentItem().amountInput)
        }
    }

    @Test
    fun `an amount typed before the text is the amount, and numbers in the text are words`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onAmountChanged("12,50")
            viewModel.onQuickTextChanged("2 pizza")
            val state = expectMostRecentItem()
            assertEquals("12,50", state.amountInput)
            assertEquals("2 pizza", state.description)
            viewModel.onQuickTextChanged("")
            assertEquals("12,50", expectMostRecentItem().amountInput)
            // Emptied, it is the text's to propose again.
            viewModel.onAmountChanged("")
            viewModel.onQuickTextChanged("7 pizza")
            assertEquals("7", expectMostRecentItem().amountInput)
        }
    }

    @Test
    fun `another account's currency rescales the amount instead of saving another`() = runTest {
        val yen = checking.copy(id = 9L, name = "Yen", currency = Currency.getInstance("JPY"))
        val viewModel = viewModel(accounts = listOf(checking, yen))
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onAmountChanged("12,50")
            viewModel.onAccountSelected(yen.id)
            assertEquals("13", expectMostRecentItem().amountInput)
            viewModel.onAccountSelected(checking.id)
            viewModel.onAmountChanged("0,40")
            viewModel.onAccountSelected(yen.id)
            assertFalse(expectMostRecentItem().canSave)
        }
    }

    @Test
    fun `saving carries the parsed description and date`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test { expectMostRecentItem() }
        viewModel.onQuickTextChanged("12,50 pizza ieri")
        viewModel.save()

        val saved = slot<Transaction>()
        coVerify { transactionRepository.upsert(capture(saved)) }
        assertEquals("pizza", saved.captured.description)
        assertEquals(BigDecimal("-12.50"), saved.captured.amount)
        val savedDate = saved.captured.timestamp.atOffset(saved.captured.zoneOffset).toLocalDate()
        assertEquals(LocalDate.of(2026, 7, 7), savedDate)
    }

    @Test
    fun `a movement saved in the hour the clocks repeat keeps the instant it was written`() = runTest {
        // Rome, 25 October 2026: 01:15 UTC is the second 02:15, at +01:00.
        val secondPass = Clock.fixed(Instant.parse("2026-10-25T01:15:00Z"), ZoneId.of("Europe/Rome"))
        val viewModel = viewModel(clock = secondPass)
        viewModel.uiState.test { expectMostRecentItem() }
        viewModel.onQuickTextChanged("12,50 pizza")
        viewModel.save()

        val saved = slot<Transaction>()
        coVerify { transactionRepository.upsert(capture(saved)) }
        assertEquals(Instant.parse("2026-10-25T01:15:00Z"), saved.captured.timestamp)
        assertEquals(ZoneOffset.ofHours(1), saved.captured.zoneOffset)
    }

    private companion object {
        const val SAVED_ID = 42L
    }

    @Test
    fun `an account archived or deleted since the widget drew it falls back to the default`() = runTest {
        val route = QuickEntryRoute(TransactionType.EXPENSE, groceries.id)
        listOf(listOf(account(1L, archived = true), cash), listOf(cash)).forEach { accounts ->
            viewModel(route = route, accounts = accounts, defaultAccountId = 2L).uiState.test {
                val state = expectMostRecentItem()
                assertEquals(cash.id, state.account?.account?.id)
                assertEquals(listOf(cash.id), state.accounts.map { it.account.id })
            }
        }
    }
}
