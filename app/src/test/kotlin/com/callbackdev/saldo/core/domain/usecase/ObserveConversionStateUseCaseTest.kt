package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.rates.ExchangeRate
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.ExchangeRateRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

class ObserveConversionStateUseCaseTest {

    private val userPreferences = mockk<UserPreferencesRepository>()
    private val exchangeRateRepository = mockk<ExchangeRateRepository>()
    private val useCase = ObserveConversionStateUseCase(userPreferences, exchangeRateRepository)

    @Test
    fun `the primary currency chosen by hand reaches the rate table`() = runTest {
        val usd = Currency.getInstance("USD")
        val table = RateTable.of(listOf(ExchangeRate("USD", LocalDate.of(2026, 7, 7), BigDecimal("1.1"))))
        every { userPreferences.currencyConversionEnabled } returns flowOf(true)
        every { userPreferences.primaryCurrencyOverride } returns flowOf(usd)
        every { exchangeRateRepository.observeRateTable(usd) } returns flowOf(table)

        assertEquals(ConversionState(enabled = true, rates = table), useCase().first())
    }

    @Test
    fun `with conversion off the rates are never read`() = runTest {
        every { userPreferences.currencyConversionEnabled } returns flowOf(false)

        assertEquals(ConversionState.INACTIVE, useCase().first())
        verify(exactly = 0) { exchangeRateRepository.observeRateTable(any()) }
    }
}
