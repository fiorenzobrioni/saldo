package com.callbackdev.saldo.core.designsystem.component

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The edits of a form cross the death of the process, and nothing else. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class FormDraftTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** A form as a view model holds it: [typed] over [loaded]. */
    private class Form(loaded: String) {
        var typed = loaded
        val draft = FormDraft(write = { typed.takeIf { it != loaded } }, read = { typed = it })
    }

    @Test
    fun `a form built anew takes the edits, loaded before or after the screen`() {
        listOf(true, false).forEach { isLoadedFirst ->
            val old = Form("12").apply { draft.onFormReady(); typed = "125" }
            val text = checkNotNull(old.draft.save())
            val new = Form("12")
            if (isLoadedFirst) new.draft.onFormReady()
            new.draft.restore(text)
            if (!isLoadedFirst) new.draft.onFormReady()
            assertEquals("125", new.typed)
        }
    }

    @Test
    fun `a form that never went away keeps what it holds`() {
        val form = Form("12").apply { draft.onFormReady(); typed = "125" }
        val text = checkNotNull(form.draft.save())
        form.typed = "1250"
        form.draft.restore(text)
        assertEquals("1250", form.typed)
    }

    @Test
    fun `an untouched form saves nothing, one still loading hands on what it was given`() {
        assertEquals(null, Form("12").apply { draft.onFormReady() }.draft.save())
        assertEquals("125", Form("12").apply { draft.restore("125") }.draft.save())
    }

    @Test
    fun `the screen's saved state carries the draft to the new form`() {
        var form = Form("12").apply { draft.onFormReady(); typed = "125" }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { KeepDraft(form.draft) }
        compose.runOnIdle { }

        val old = form
        form = Form("12").apply { draft.onFormReady() }
        // The tester saves through the composition of the old form, then composes the new one.
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle { }

        assertEquals("125", old.typed)
        assertEquals("125", form.typed)
    }
}
