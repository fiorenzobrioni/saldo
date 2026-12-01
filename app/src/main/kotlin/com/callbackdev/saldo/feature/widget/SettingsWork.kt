package com.callbackdev.saldo.feature.widget

import android.content.Context
import android.widget.Toast
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a widget's settings screen asks for, carried out by the process and not
 * by the screen (PLANNING, Fase 49; owner, 1 Dec 2026: a widget "not always at
 * once, often many seconds or the wake from standby").
 *
 * The screen's own scope ends with the screen. A started write already
 * finished there, but the next one waited for it in the screen's scope: a
 * choice made while the one before was still being written and drawn, with
 * "Done" right after, was never written. [scope] is the process's, so nothing
 * a screen does to itself reaches the work.
 *
 * The saves are done one at a time, in the order asked: a coroutine starts in
 * the caller's own thread and takes its turn before it first suspends, so the
 * order of the calls is the order of the saves on any dispatcher. A repaint
 * follows its own save and holds up nothing: a save never waits for the
 * repaint of the choice before it. A repaint carries no choice of its own, it
 * draws what is saved when it runs, so repaints may overlap; what must hold is
 * that the last one, as the screen closes, comes after every save.
 */
internal class SettingsWork(private val scope: CoroutineScope) {
    private val saves = Mutex()

    /** [save], in its turn, and then [repaint]. */
    fun apply(save: suspend () -> Unit, repaint: suspend () -> Unit): Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            saves.withLock { save() }
            repaint()
        }

    /** [repaint] once every save asked before this is done. */
    fun settle(repaint: suspend () -> Unit): Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            saves.withLock { }
            repaint()
        }
}

/**
 * The settings screens' door to [SettingsWork]: a choice written and its
 * widget repainted, and the widget once more as the screen closes.
 */
@Singleton
class WidgetSettingsWork @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope scope: CoroutineScope,
    private val widgetUpdater: WidgetUpdater,
) {
    private val work = SettingsWork(scope)

    /** [write] the choice, then repaint the one widget it belongs to. */
    fun apply(appWidgetId: Int, kind: SaldoWidgetKind, write: suspend () -> Unit) {
        work.apply(
            save = { reporting { write() } },
            // The snapshot cache is keyed by configuration, so the write
            // already misses it; only the render has to be asked for.
            repaint = { reporting { widgetUpdater.update(intArrayOf(appWidgetId), kind) } },
        )
    }

    /**
     * The widget repainted once more as its settings close, after every choice
     * still on its way: each choice repaints by itself, and this is what is
     * left to count on if one of those did not get through. Nothing is said if
     * this one fails: no choice is lost with it.
     */
    fun settle(appWidgetId: Int, kind: SaldoWidgetKind) {
        work.settle { runCatching { widgetUpdater.update(intArrayOf(appWidgetId), kind) } }
    }

    // The one thing worse than a failed save is a silent one: the user just
    // chose this and would find it undone.
    private suspend fun reporting(step: suspend () -> Unit) {
        runCatching { step() }.onFailure {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, R.string.widget_config_save_error, Toast.LENGTH_LONG).show()
            }
        }
    }
}
