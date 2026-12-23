package com.callbackdev.saldo.core.common.recurrencescan

import com.callbackdev.saldo.core.domain.model.RecurrenceFrequency
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.recurrence.RecurrenceScanResult
import com.callbackdev.saldo.core.domain.recurrence.RecurrenceSuggestion
import com.callbackdev.saldo.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.Currency

/** What the user dismissed stays dismissed for as long as the series may still be there (ADR 43). */
class RecurrenceScanStoreTest {

    private val day = LocalDate.of(2026, 7, 8)
    private val store = RecurrenceScanStore(InMemoryPreferencesDataStore())

    private fun series(key: String) = RecurrenceSuggestion(
        key = key,
        type = TransactionType.EXPENSE,
        name = key,
        amountMinor = 1000L,
        isVariableAmount = false,
        currency = Currency.getInstance("EUR"),
        frequency = RecurrenceFrequency.MONTHLY,
        accountId = 1L,
        categoryId = null,
        occurrenceCount = 4,
        lastOccurrence = day,
        nextOccurrence = day.plusMonths(1),
        dayOfReference = 8,
    )

    @Test
    fun `a dismissal goes only when a whole scan no longer finds its series`() = runTest {
        store.dismiss("gym")
        store.dismiss("rent")

        store.saveResult(RecurrenceScanResult(listOf(series("other")), truncated = true), day)
        assertEquals(setOf("gym", "rent"), store.dismissedKeys.first())

        store.saveResult(RecurrenceScanResult(listOf(series("rent")), truncated = false), day)
        assertEquals(setOf("rent"), store.dismissedKeys.first())
    }
}
