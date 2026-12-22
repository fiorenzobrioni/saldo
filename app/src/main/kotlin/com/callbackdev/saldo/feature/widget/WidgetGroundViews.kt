package com.callbackdev.saldo.feature.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Icon
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.theme.WidgetGround
import kotlin.math.roundToInt

/**
 * The card's ground, on every layout of the widgets (ADR 52, ADR 58).
 *
 * A flat card is the shape `widget_bg` tinted with its day/night pair and given the reader's
 * opacity as image alpha, as it always was. A finished one is painted ([GroundPainter]) once per
 * branch, at the size this layout is drawn at, and handed to the launcher as a day/night pair of
 * images (`setIcon`, which the launcher resolves on its own, like the colours); the image is
 * clipped to the launcher's corner, which the shape used to draw, and keeps the same image alpha.
 * How finely it is painted is the [budget]'s, which one update's sizes share.
 * The glass's thread is two rows of its own, at the top and at the foot, shown only where a
 * branch draws one: painted at full size whatever the ground's scale, and carried as its
 * two ends and a sliver of the run between them, which the row stretches ([GroundPainter.paintThread]).
 *
 * A launcher repaints a card it already holds onto the same views, so each way of painting
 * undoes what the other left: a finished ground takes the flat card's tint off, which would
 * cover it whole, and a flat card takes its shape back.
 */
internal fun RemoteViews.paintCardGround(
    context: Context,
    palette: WidgetPalette,
    size: WidgetSize,
    budget: GroundBudget,
) {
    val finished = palette.finished
    if (finished == null) {
        setImageViewResource(R.id.widget_background, R.drawable.widget_bg)
        setColorInt(R.id.widget_background, "setColorFilter", palette.background.light, palette.background.dark)
        setInt(R.id.widget_background, "setImageAlpha", palette.backgroundAlpha)
        setViewVisibility(R.id.widget_edge_top, View.GONE)
        setViewVisibility(R.id.widget_edge_bottom, View.GONE)
        return
    }
    val density = context.resources.displayMetrics.density
    val width = (size.width * density).roundToInt().coerceAtLeast(1)
    val height = (size.height * density).roundToInt().coerceAtLeast(1)
    val twoFaced = finished.night != finished.day
    val scale = budget.scaleFor(width, height, images = if (twoFaced) 2 else 1)
    val day = GroundPainter.paintGround(finished.day, width, height, scale)
    val night = if (twoFaced) GroundPainter.paintGround(finished.night, width, height, scale) else day
    setImage(R.id.widget_background, day, night)
    // A transparent tint: `SRC_ATOP` with nothing to lay on, the one way a `RemoteViews` clears one.
    setInt(R.id.widget_background, "setColorFilter", Color.TRANSPARENT)
    setInt(R.id.widget_background, "setImageAlpha", palette.backgroundAlpha)
    setViewOutlinePreferredRadiusDimen(R.id.widget_background, android.R.dimen.system_app_widget_background_radius)
    setBoolean(R.id.widget_background, "setClipToOutline", true)
    val radius = context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
    val stroke = EdgeStrokeDp * density
    val measure = ThreadMeasure(width, radius, stroke, palette.backgroundAlpha)
    paintThread(TopThread, finished, measure)
    paintThread(BottomThread, finished, measure)
}

/**
 * A picture that is not the same by day and by night is handed over as the two of them, and the
 * launcher picks (as it does the colours). One that is, or with no [night] of its own, goes as one
 * bitmap: a pair of icons is sent whole twice, whatever is in it.
 */
internal fun RemoteViews.setImage(viewId: Int, day: Bitmap, night: Bitmap? = null) {
    if (night == null || night === day) {
        setImageViewBitmap(viewId, day)
    } else {
        setIcon(viewId, "setImageIcon", Icon.createWithBitmap(day), Icon.createWithBitmap(night))
    }
}

/** One edge's row and its three views, from the card's left to its right. */
private class ThreadViews(val top: Boolean, val row: Int, val start: Int, val run: Int, val end: Int)

private val TopThread = ThreadViews(
    top = true,
    row = R.id.widget_edge_top,
    start = R.id.widget_edge_top_start,
    run = R.id.widget_edge_top_run,
    end = R.id.widget_edge_top_end,
)

private val BottomThread = ThreadViews(
    top = false,
    row = R.id.widget_edge_bottom,
    start = R.id.widget_edge_bottom_start,
    run = R.id.widget_edge_bottom_run,
    end = R.id.widget_edge_bottom_end,
)

/** What a thread is painted to: the card's width and corner, its stroke, and the card's image alpha. */
private class ThreadMeasure(val width: Int, val radius: Float, val stroke: Float, val alpha: Int)

private fun RemoteViews.paintThread(views: ThreadViews, finished: FinishedGrounds, measure: ThreadMeasure) {
    val day = finished.day.edge?.takeIf { it.top == views.top }
    val night = finished.night.edge?.takeIf { it.top == views.top }
    if (day == null && night == null) {
        setViewVisibility(views.row, View.GONE)
        return
    }
    fun pieces(edge: WidgetGround.Edge?): GroundPainter.EdgeThread? =
        edge?.let { GroundPainter.paintThread(it, measure.width, measure.radius, measure.stroke, 1f) }
    val lit = pieces(day)
    // A colour's thread is the same by day and by night: painted once, as its ground is.
    val dark = if (night == day) lit else pieces(night)
    setViewVisibility(views.row, View.VISIBLE)
    listOf<Pair<Int, (GroundPainter.EdgeThread) -> Bitmap>>(
        views.start to { it.start },
        views.run to { it.run },
        views.end to { it.end },
    ).forEach { (viewId, piece) ->
        setImage(viewId, lit?.let(piece) ?: NoEdge, if (dark === lit) null else dark?.let(piece) ?: NoEdge)
        setInt(viewId, "setImageAlpha", measure.alpha)
    }
}

/** The glass's thread: one dp, the finest line a launcher draws the same on every density. */
private const val EdgeStrokeDp = 1f

/** A branch with no thread on this edge: one transparent pixel, which takes no room. */
private val NoEdge: Bitmap by lazy { createBitmap(1, 1) }
