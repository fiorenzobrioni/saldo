package com.callbackdev.saldo.core.designsystem.component

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.theme.SaldoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What TalkBack finds in the fields the app draws itself. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class FieldSemanticsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `an amount field opens the keypad by touch and by TalkBack, once each`() {
        var opened = 0
        compose.setContent {
            SaldoTheme(darkTheme = false) {
                AmountTextField(
                    target = AmountTarget("", fractionDigits = 2, allowNegative = false, onValueChange = {}),
                    label = "Card limit",
                    onActivate = { opened++ },
                )
            }
        }
        compose.onNodeWithText("Card limit").performClick()
        compose.waitForIdle()
        assertEquals(1, opened)
        compose.onNodeWithText("Card limit").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(2, opened)
    }

    @Test
    fun `every colour has its name, chosen or not`() {
        compose.setContent {
            SaldoTheme(darkTheme = false) {
                ColorSwatchPicker(
                    colors = listOf(0x112233, 0x445566),
                    selected = 0x112233,
                    onColorSelected = {},
                    resolveColor = { Color(it) },
                    optionLabelRes = R.string.account_editor_color_option,
                )
            }
        }
        val name = { index: Int -> compose.activity.getString(R.string.account_editor_color_option, index) }
        compose.onNodeWithContentDescription(name(1)).assertIsSelected()
        compose.onNodeWithContentDescription(name(2)).assertIsNotSelected()
    }
}
