package com.callbackdev.saldo.feature.widget

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * What a widget's settings ask for is the process's work, not the screen's
 * ([SettingsWork]): a choice made as the reader leaves went with the screen's
 * own scope, and the widget kept the old one (owner, 1 Dec 2026).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsWorkTest {
    private fun TestScope.process(onFailure: (Throwable) -> Unit = { throw it }) = CoroutineScope(
        SupervisorJob() + StandardTestDispatcher(testScheduler) +
            CoroutineExceptionHandler { _, e -> onFailure(e) },
    )

    @Test
    fun `a choice made as the screen closes is still carried out`() = runTest {
        val process = process()
        val work = SettingsWork(process)
        val screen = CoroutineScope(Job() + StandardTestDispatcher(testScheduler))
        val done = mutableListOf<String>()

        // As the screen did: the choice saved and repainted from a coroutine of its own.
        var cutShort = true
        screen.launch {
            delay(50)
            cutShort = false
        }
        // As it does now: handed to the process.
        screen.launch {
            work.apply(
                save = {
                    delay(50)
                    done += "saved"
                },
                repaint = { done += "repainted" },
            )
        }
        runCurrent()
        screen.cancel()
        advanceUntilIdle()

        assertTrue(cutShort)
        assertEquals(listOf("saved", "repainted"), done)
        process.cancel()
    }

    @Test
    fun `the saves are done in the order asked, and none waits for a repaint`() = runTest {
        val process = process()
        val work = SettingsWork(process)
        val done = mutableListOf<String>()

        // A first choice whose repaint is slow, and a second one made at once.
        work.apply(
            save = { done += "blue saved" },
            repaint = {
                delay(1_000)
                done += "blue repainted"
            },
        )
        work.apply(save = { done += "green saved" }, repaint = { done += "green repainted" })
        advanceUntilIdle()

        assertEquals(
            listOf("blue saved", "green saved", "green repainted", "blue repainted"),
            done,
        )
        process.cancel()
    }

    @Test
    fun `a slow save keeps its turn before the one asked after it`() = runTest {
        val process = process()
        val work = SettingsWork(process)
        val saved = mutableListOf<String>()

        work.apply(
            save = {
                delay(100)
                saved += "blue"
            },
            repaint = {},
        )
        work.apply(save = { saved += "green" }, repaint = {})
        advanceUntilIdle()

        // The last choice asked is the last one written.
        assertEquals(listOf("blue", "green"), saved)
        process.cancel()
    }

    @Test
    fun `the order of the calls is the order of the saves, before anything is dispatched`() = runTest {
        val process = process()
        val work = SettingsWork(process)
        val started = mutableListOf<String>()

        // Nothing has run on the dispatcher yet: each call took its turn as it was made.
        work.apply(save = { started += "blue" }, repaint = {})
        work.apply(save = { started += "green" }, repaint = {})

        assertEquals(listOf("blue", "green"), started)
        advanceUntilIdle()
        process.cancel()
    }

    @Test
    fun `the repaint as the screen closes comes after every save asked before it`() = runTest {
        val process = process()
        val work = SettingsWork(process)
        val done = mutableListOf<String>()

        work.apply(
            save = {
                delay(200)
                done += "saved"
            },
            repaint = { done += "repainted" },
        )
        // The reader leaves while the choice is still being written.
        work.settle { done += "settled" }
        advanceUntilIdle()

        assertEquals(listOf("saved", "repainted", "settled"), done)
        process.cancel()
    }

    @Test
    fun `a save that fails does not hold up what was asked after it`() = runTest {
        val failures = mutableListOf<Throwable>()
        val process = process { failures += it }
        val work = SettingsWork(process)
        val done = mutableListOf<String>()

        work.apply(save = { error("the choice could not be written") }, repaint = { done += "never" })
        work.apply(save = { done += "saved" }, repaint = { done += "repainted" })
        work.settle { done += "settled" }
        advanceUntilIdle()

        assertEquals(listOf("the choice could not be written"), failures.map { it.message })
        assertEquals(listOf("saved", "repainted", "settled"), done)
        process.cancel()
    }
}
