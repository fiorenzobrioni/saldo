package com.callbackdev.saldo.feature.transactions

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.callbackdev.saldo.core.designsystem.theme.SaldoTheme
import com.callbackdev.saldo.core.domain.model.Transaction
import com.callbackdev.saldo.core.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency

/** Swiping a movement away touches that movement alone: not the ones under it, not when the list comes back. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class SwipeableTransactionRowsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val day = LocalDate.of(2026, 12, 23)
    private var items by mutableStateOf(listOf(item(1, "Bakery"), item(2, "Pharmacy"), item(3, "Cinema")))
    private var isShown by mutableStateOf(true)
    private var isDeleting = true
    private val deleted = mutableListOf<Long>()

    private fun item(id: Long, name: String) = TransactionListItem(
        transaction = Transaction(
            type = TransactionType.EXPENSE,
            amount = BigDecimal("-1.00"),
            currency = Currency.getInstance("EUR"),
            accountId = 1,
            timestamp = Instant.parse("2026-12-23T10:00:00Z"),
            zoneOffset = ZoneOffset.UTC,
            id = id,
            description = name,
        ),
        account = null,
        toAccount = null,
        category = null,
    )

    /** The list inside a saveable holder, as a tab or a screen under another one is. */
    private fun show() {
        compose.setContent {
            SaldoTheme(darkTheme = false) {
                val holder = rememberSaveableStateHolder()
                if (isShown) {
                    holder.SaveableStateProvider("list") {
                        TransactionsList(
                            days = listOf(TransactionDayGroup(day, emptyList(), items)),
                            today = day,
                            onItemClick = {},
                            onItemDelete = { gone ->
                                deleted += gone.id
                                if (isDeleting) items = items.filterNot { it.id == gone.id }
                            },
                            onItemDuplicate = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun swipeAway(name: String) {
        compose.onNodeWithText(name, substring = true).performTouchInput { swipeLeft() }
        compose.waitForIdle()
    }

    private fun leaveAndReturn() {
        isShown = false
        compose.waitForIdle()
        isShown = true
        compose.waitForIdle()
    }

    private fun assertInPlace(name: String) {
        val left = compose.onNodeWithText(name, substring = true).getUnclippedBoundsInRoot().left.value
        assertTrue("$name is drawn at $left dp", left >= 0f)
    }

    @Test
    fun `the rows under a deleted one stay in place`() {
        show()
        swipeAway("Bakery")
        assertEquals(listOf(1L), deleted)
        assertInPlace("Pharmacy")
        assertInPlace("Cinema")
    }

    @Test
    fun `coming back to the list deletes nothing`() {
        show()
        swipeAway("Bakery")
        leaveAndReturn()
        leaveAndReturn()
        assertEquals(listOf(1L), deleted)
        assertInPlace("Pharmacy")
    }

    @Test
    fun `an undone delete is back in place`() {
        show()
        swipeAway("Bakery")
        items = listOf(item(4, "Bakery")) + items
        compose.waitForIdle()
        assertInPlace("Bakery")
        assertEquals(listOf(1L), deleted)
    }

    @Test
    fun `a delete that failed is not tried again by itself`() {
        isDeleting = false
        show()
        swipeAway("Bakery")
        leaveAndReturn()
        assertEquals(listOf(1L), deleted)
        assertInPlace("Bakery")
    }
}
