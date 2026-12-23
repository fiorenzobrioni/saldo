package com.callbackdev.saldo.core.designsystem.component

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a drag shows is what is saved, also when the system takes the finger away. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class ReorderCancelTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `an interrupted drag saves the order it left on screen`() {
        val rows = mutableStateListOf("One", "Two", "Three")
        val saved = mutableListOf<List<String>>()
        compose.setContent {
            val list = rememberLazyListState()
            val state = rememberReorderableListState(
                listState = list,
                onMove = { from, to -> rows.add(to, rows.removeAt(from)) },
                onSettle = { saved += rows.toList() },
            )
            LazyColumn(state = list) {
                itemsIndexed(rows, key = { _, row -> row }) { index, row ->
                    Text(row, Modifier.fillMaxWidth().height(80.dp).reorderableHandle(state, row) { index })
                }
            }
        }
        compose.onNodeWithText("One").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, height / 9f)) }
            cancel()
        }
        compose.waitForIdle()

        assertEquals(listOf("Two", "One", "Three"), rows.toList())
        assertEquals(listOf(rows.toList()), saved)
    }
}
