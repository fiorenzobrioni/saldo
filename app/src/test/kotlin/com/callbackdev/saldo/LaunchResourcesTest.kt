package com.callbackdev.saldo

import android.app.Application
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** How the app is opened from outside. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LaunchResourcesTest {

    /** A shortcut's test movement must not land in the real ledger, installed next to it. */
    @Test
    fun `the debug build's shortcuts are the release ones, opening the debug build`() {
        fun shortcuts(source: String) = File("src/$source/res/xml/shortcuts.xml").readText()
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "").filterNot { it.isWhitespace() }
        val main = shortcuts("main")
        assertEquals(
            main.replace("targetPackage=\"com.callbackdev.saldo\"", "targetPackage=\"com.callbackdev.saldo.debug\""),
            shortcuts("debug"),
        )
        assertTrue(main.contains("targetPackage=\"com.callbackdev.saldo\""))
    }

    @Test
    fun `a request coming back from the recents is told apart from a new one`() {
        val request = Intent(MainActivity.ACTION_ADD_EXPENSE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        assertFalse(request.isFromRecents)
        assertTrue(Intent(request).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY).isFromRecents)
    }
}
