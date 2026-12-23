package com.callbackdev.saldo.feature.widget

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class QuickEntryVocabularyProviderTest {
    private val before = Locale.getDefault()

    @After
    fun tearDown() = Locale.setDefault(before)

    @Test
    fun `the words follow the phone's language while the app is alive`() {
        val provider = QuickEntryVocabularyProvider()
        Locale.setDefault(Locale.ITALY)
        assertTrue("ieri" in provider.vocabulary.yesterdayWords)
        assertEquals('.', provider.vocabulary.groupingSeparator)
        assertSame(provider.vocabulary, provider.vocabulary)

        Locale.setDefault(Locale.US)
        assertTrue("yesterday" in provider.vocabulary.yesterdayWords)
        assertEquals(',', provider.vocabulary.groupingSeparator)
    }
}
