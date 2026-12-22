package com.callbackdev.saldo.feature.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** A card's size in dp, as a launcher grants it. */
data class WidgetSize(val width: Float, val height: Float)

/**
 * A launcher grant, named by its cells: the reference sizes a phone's launcher gives a widget of
 * that many cells, so what a settings chip shows is what a reader can have on their home screen.
 */
internal enum class PreviewSize(val label: String, val size: DpSize) {
    ONE_BY_ONE("1×1", DpSize(85.dp, 85.dp)),
    TWO_BY_ONE("2×1", DpSize(159.dp, 85.dp)),
    THREE_BY_ONE("3×1", DpSize(250.dp, 85.dp)),
    FOUR_BY_ONE("4×1", DpSize(340.dp, 85.dp)),
    TWO_BY_TWO("2×2", DpSize(159.dp, 189.dp)),
    THREE_BY_TWO("3×2", DpSize(250.dp, 189.dp)),
    FOUR_BY_TWO("4×2", DpSize(340.dp, 189.dp)),
    FOUR_BY_THREE("4×3", DpSize(340.dp, 293.dp)),
    ;

    val widgetSize: WidgetSize get() = WidgetSize(size.width.value, size.height.value)
}

/**
 * The sizes a launcher says it shows this widget at: usually two, the phone upright and on its
 * side. The upright one first, the one whose ground is painted finest ([GroundBudget]). A launcher
 * that lists none still gives the two extremes of each side, which make the same pair; one that
 * says nothing yet (a widget being placed) gets the size its provider asks for.
 */
internal fun cardSizes(context: Context, appWidgetId: Int, kind: SaldoWidgetKind): List<WidgetSize> {
    val options = runCatching { AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId) }.getOrNull()
    return options?.let(::grantedSizes).orEmpty().ifEmpty { listOf(defaultPreviewSize(kind).widgetSize) }
}

internal fun grantedSizes(options: Bundle): List<WidgetSize> {
    val listed = options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        .orEmpty()
        .map { WidgetSize(it.width, it.height) }
    val sizes = listed.ifEmpty {
        fun dp(key: String) = options.getInt(key).toFloat()
        listOf(
            WidgetSize(
                dp(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                dp(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
            ),
            WidgetSize(
                dp(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
                dp(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
            ),
        )
    }
    return sizes
        .filter { it.width > 0f && it.height > 0f }
        .distinct()
        // Upright, a cell is narrower and taller than on its side.
        .sortedBy { it.width / it.height }
        .take(MaxSizes)
}

/** Far under the sixteen a `RemoteViews` takes; a foldable's two screens each way are four. */
private const val MaxSizes = 4
