package com.callbackdev.saldo.feature.applock

import android.app.Application
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Back on the PIN is the gate's, above whatever the covered screens registered. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class InterceptBackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `back is taken above the content for as long as the gate is up`() {
        val dispatcher = mockk<OnBackInvokedDispatcher>(relaxed = true)
        val callback = slot<OnBackInvokedCallback>()
        var isUp by mutableStateOf(true)
        var backs = 0
        compose.setContent { if (isUp) InterceptBack(dispatcher) { backs++ } }
        compose.waitForIdle()

        verify {
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, capture(callback))
        }
        callback.captured.onBackInvoked()
        assertEquals(1, backs)

        isUp = false
        compose.waitForIdle()
        verify { dispatcher.unregisterOnBackInvokedCallback(callback.captured) }
    }
}
