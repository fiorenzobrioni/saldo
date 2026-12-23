package com.callbackdev.saldo.feature.budgets

import app.cash.turbine.test
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.BudgetRepository
import com.callbackdev.saldo.core.domain.usecase.ObserveBudgetProgressUseCase
import com.callbackdev.saldo.core.domain.usecase.ObserveConversionStateUseCase
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.every
import io.mockk.mockk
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
import java.time.ZoneId
import java.util.Currency

/** The one overall budget there can be, when the main currency is no longer its own. */
@ExtendWith(MainDispatcherExtension::class)
class BudgetsViewModelTest {

    private val eur = Currency.getInstance("EUR")
    private val overall = Budget(id = 3L, categoryId = null, amount = BigDecimal("900.00"), currency = eur)

    private suspend fun stateIn(primary: Currency, budgets: List<Budget>): BudgetsUiState {
        var loaded = BudgetsUiState()
        BudgetsViewModel(
            accountRepository = mockk<AccountRepository> { every { observeAccountsWithBalance() } returns flowOf(emptyList()) },
            userPreferences = mockk<UserPreferencesRepository> { every { primaryCurrencyOverride } returns flowOf(primary) },
            budgetRepository = mockk<BudgetRepository> { every { observeBudgets() } returns flowOf(budgets) },
            // With conversion off a budget in another currency is not listed.
            observeBudgetProgress = mockk<ObserveBudgetProgressUseCase> {
                every { this@mockk.invoke(any(), any()) } returns flowOf(emptyList())
            },
            observeConversionState = mockk<ObserveConversionStateUseCase> {
                every { this@mockk.invoke() } returns flowOf(ConversionState.INACTIVE)
            },
            clock = Clock.fixed(Instant.parse("2026-07-12T10:00:00Z"), ZoneId.of("Europe/Rome")),
        ).uiState.test {
            var state = awaitItem()
            while (state.isLoading) state = awaitItem()
            loaded = state
            cancelAndIgnoreRemainingEvents()
        }
        return loaded
    }

    @Test
    fun `an overall budget in another currency is offered instead of a second one`() = runTest {
        val state = stateIn(Currency.getInstance("USD"), listOf(overall))
        assertEquals(overall, state.foreignOverall)
        assertFalse(state.isEmpty)
    }

    @Test
    fun `in its own currency, or with none, there is nothing to say`() = runTest {
        assertNull(stateIn(eur, listOf(overall)).foreignOverall)
        assertTrue(stateIn(eur, emptyList()).isEmpty)
    }
}
