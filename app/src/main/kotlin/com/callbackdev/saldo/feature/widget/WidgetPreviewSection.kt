package com.callbackdev.saldo.feature.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.callbackdev.saldo.R

/** The sizes a card is tried at in its settings: every form it has, at least once. */
internal val PreviewSizes: List<PreviewSize> = PreviewSize.entries

/** Where a widget lands when it is first placed: its provider's `targetCell*`. */
internal fun defaultPreviewSize(kind: SaldoWidgetKind): PreviewSize = when (kind) {
    SaldoWidgetKind.GLANCE -> PreviewSize.FOUR_BY_ONE
    SaldoWidgetKind.BUDGET -> PreviewSize.TWO_BY_TWO
    SaldoWidgetKind.WORDS -> PreviewSize.FOUR_BY_TWO
}

/**
 * The size this widget really has on the home screen, in portrait (the
 * launcher's `minWidth × maxHeight`, the pair a portrait grid grants), or null
 * when the host has not said yet.
 */
internal fun placedWidgetSize(context: Context, appWidgetId: Int): DpSize? {
    val options = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
    }.getOrNull() ?: return null
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return if (width > 0 && height > 0) DpSize(width.dp, height.dp) else null
}

/**
 * One sentence under the preview saying what the card carries at [size], read off the functions
 * the renderer lays itself out with, so the sentence and the drawing can never describe two
 * different forms.
 */
internal fun formNote(kind: SaldoWidgetKind, size: DpSize, config: WidgetConfig, data: WidgetData): Int {
    val width = size.width.value
    val height = size.height.value
    val row = height < RingFit.TallMinHeight
    if (kind == SaldoWidgetKind.WORDS) {
        return when (WordsFit.form(width, height, if (config.showCharges) data.charges.size else 0)) {
            WordsForm.LINE -> R.string.widget_form_words_line
            WordsForm.ROW -> R.string.widget_form_words_row
            WordsForm.STACK -> R.string.widget_form_words_stack
            WordsForm.TABLE -> R.string.widget_form_words_table
        }
    }
    val glance = kind == SaldoWidgetKind.GLANCE
    val others = config.showOthers && data.budgets.size > 1 && RingFit.holdsOthers(width, height)
    return when {
        width < RingFit.CellMaxWidth -> R.string.widget_form_ring_cell
        row -> if (glance) R.string.widget_form_glance_row else R.string.widget_form_budget_row
        glance && config.showDays && width >= RingFit.DaysMinWidth -> R.string.widget_form_glance_days
        glance -> R.string.widget_form_glance_tall
        others -> R.string.widget_form_budget_others
        else -> R.string.widget_form_budget_tall
    }
}

/**
 * The widget as it will look, on a ground that stands in for a wallpaper, with
 * the sizes it can be seen at underneath and one line saying what that size
 * carries ([note]). It opens on the size the widget really has on the home
 * screen when the launcher has said it, so the first thing the reader sees is
 * their own; the other chips are the forms it turns into when resized, which
 * the home screen only ever shows one at a time. [render] is the widget's own
 * renderer at a size.
 */
@Composable
internal fun WidgetPreviewSection(
    kind: SaldoWidgetKind,
    placed: DpSize?,
    note: (DpSize) -> Int,
    render: (Context, WidgetSize) -> RemoteViews,
) {
    var size by remember { mutableStateOf(placed ?: defaultPreviewSize(kind).size) }
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(WallpaperCorner))
            .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.tertiaryContainer)))
            .padding(horizontal = 16.dp, vertical = 24.dp),
    ) {
        WidgetPreview(size = size, render = render)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        placed?.let { here ->
            FilterChip(
                selected = size == here,
                onClick = { size = here },
                label = { Text(stringResource(R.string.widget_config_size_placed)) },
            )
        }
        PreviewSizes.forEach { option ->
            FilterChip(
                selected = size == option.size && size != placed,
                onClick = { size = option.size },
                label = { Text(option.label) },
            )
        }
    }
    Text(
        text = stringResource(note(size)),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
    )
    Text(
        text = stringResource(R.string.widget_config_resize_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
    )
}

/**
 * The widget itself, not a lookalike: the same renderer the launcher
 * receives from, its `RemoteViews` applied to a view in this process at the size
 * the reader picked and scaled down to the width there is. Taps are swallowed:
 * the real widget's intents are bound on these views, and a preview that
 * opened the app would throw the reader out of their settings.
 * It is one picture to a screen reader, named as the preview it is.
 */
@Composable
private fun WidgetPreview(
    size: DpSize,
    render: (Context, WidgetSize) -> RemoteViews,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val description = stringResource(R.string.widget_config_preview_a11y)
    BoxWithConstraints(modifier = modifier.fillMaxWidth().semantics { contentDescription = description }) {
        val scale = minOf(1f, maxWidth / size.width)
        Box(
            modifier = Modifier.fillMaxWidth().height(size.height * scale),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(size.width, size.height)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                AndroidView(
                    factory = { FrameLayout(it) },
                    update = { host ->
                        val views = render(context, WidgetSize(size.width.value, size.height.value))
                        host.removeAllViews()
                        host.addView(views.apply(context, host))
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                // Above the widget, so the hit test ends here and no bound
                // intent fires.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        },
                )
            }
        }
    }
}

private val WallpaperCorner = 28.dp
