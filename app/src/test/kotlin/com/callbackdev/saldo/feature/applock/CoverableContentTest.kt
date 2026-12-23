package com.callbackdev.saldo.feature.applock

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.callbackdev.saldo.core.designsystem.component.SaldoAlertDialog
import com.callbackdev.saldo.core.designsystem.component.SaldoBottomSheet
import com.callbackdev.saldo.core.designsystem.component.SaldoDropdownMenu
import com.callbackdev.saldo.core.designsystem.theme.SaldoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Nothing the content opens stands above the lock, and nothing of it is lost to the lock (ADR 39). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class CoverableContentTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var isCovered by mutableStateOf(false)
    private var isOpen by mutableStateOf(true)

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            SaldoTheme(darkTheme = false) {
                CoverableContent(covered = isCovered) { if (isOpen) content() }
            }
        }
        compose.waitForIdle()
    }

    private fun assertDownWhileCovered(text: String) {
        compose.onNodeWithText(text).assertIsDisplayed()
        isCovered = true
        compose.onNodeWithText(text).assertDoesNotExist()
        isCovered = false
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    @Test
    fun `an open dialog goes down with the lock and comes back after it`() {
        show { SaldoAlertDialog(onDismissRequest = {}, confirmButton = { TextButton({}) { Text("Restore") } }) }
        assertDownWhileCovered("Restore")
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun `an open sheet goes down with the lock and comes back after it`() {
        show { SaldoBottomSheet(onDismissRequest = {}) { Text("Delete 12 movements") } }
        assertDownWhileCovered("Delete 12 movements")
    }

    @Test
    fun `an open menu goes down with the lock and comes back after it`() {
        show {
            SaldoDropdownMenu(expanded = true, onDismissRequest = {}) {
                DropdownMenuItem(text = { Text("Archive") }, onClick = {})
            }
        }
        assertDownWhileCovered("Archive")
    }

    /** The backup's own case: the file is read after the picker, when the app has locked again. */
    @Test
    fun `a dialog asked for under the lock waits for the unlock`() {
        isCovered = true
        isOpen = false
        show { SaldoAlertDialog(onDismissRequest = {}, confirmButton = { Text("Restore") }) }
        isOpen = true
        compose.onNodeWithText("Restore").assertDoesNotExist()
        isCovered = false
        compose.onNodeWithText("Restore").assertIsDisplayed()
    }

    /** State the caller keeps beside the dialog, as every form of the app does with what is typed in it. */
    @Test
    fun `what was chosen in a dialog survives the lock`() {
        show {
            var count by remember { mutableStateOf(0) }
            SaldoAlertDialog(
                onDismissRequest = {},
                confirmButton = { TextButton(onClick = { count++ }) { Text("Chosen $count") } },
            )
        }
        compose.onNodeWithText("Chosen 0").performClick()
        assertDownWhileCovered("Chosen 1")
    }
}
