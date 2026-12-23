package com.callbackdev.saldo.feature.counterparties

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.callbackdev.saldo.core.designsystem.theme.SaldoTheme
import com.callbackdev.saldo.core.domain.model.CounterpartyAmount
import com.callbackdev.saldo.core.domain.model.CounterpartyBalance
import com.callbackdev.saldo.core.domain.model.CounterpartyLedger
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** A name is whatever the user typed, the keys of the list's own rows included. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class CounterpartiesListTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val eur = Currency.getInstance("EUR")

    private fun person(name: String) = CounterpartyBalance(
        name = name,
        amounts = listOf(CounterpartyAmount(eur, BigDecimal("-50.00"))),
        movementCount = 1,
        lastActivity = LocalDate.of(2026, 12, 23),
    )

    /** Two rows with one key close the screen: the totals' card is one of them. */
    @Test
    fun `a person called as the totals' row is listed like any other`() {
        val ledger = CounterpartyLedger(
            entries = listOf(person("summary"), person("Luca")),
            currency = eur,
            owedToYou = BigDecimal("100.00"),
        )
        compose.setContent {
            SaldoTheme(darkTheme = false) { CounterpartiesContent(ledger = ledger, onOpen = {}, onSettle = {}) }
        }
        compose.onNodeWithText("summary").assertIsDisplayed()
        compose.onNodeWithText("Luca").assertIsDisplayed()
    }
}
