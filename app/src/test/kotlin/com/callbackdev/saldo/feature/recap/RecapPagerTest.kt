package com.callbackdev.saldo.feature.recap

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Text
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.callbackdev.saldo.core.designsystem.theme.SaldoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The recap's pages turn both ways it promises: by swipe and by tap. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class RecapPagerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val state = PagerState { 3 }

    private fun show() {
        compose.setContent { SaldoTheme(darkTheme = false) { RecapPager(state) { Text("Page $it") } } }
        compose.waitForIdle()
    }

    private fun assertPage(expected: Int) {
        compose.waitForIdle()
        assertEquals(expected, state.settledPage)
    }

    @Test
    fun `a swipe turns the page`() {
        show()
        compose.onRoot().performTouchInput { swipeLeft() }
        assertPage(1)
        compose.onRoot().performTouchInput { swipeRight() }
        assertPage(0)
    }

    @Test
    fun `a tap goes on, or back on the left third`() {
        show()
        compose.onRoot().performTouchInput { click(centerRight.copy(x = width * 0.9f)) }
        assertPage(1)
        compose.onRoot().performTouchInput { click(centerLeft.copy(x = width * 0.1f)) }
        assertPage(0)
        compose.onRoot().performTouchInput { click(centerLeft.copy(x = width * 0.1f)) }
        assertPage(0)
    }
}
