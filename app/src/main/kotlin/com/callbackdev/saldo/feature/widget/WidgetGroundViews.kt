package com.callbackdev.saldo.feature.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.view.View
import android.widget.RemoteViews
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.theme.WidgetGround
import kotlin.math.roundToInt

/**
 * The card's ground, on every layout of both widgets (ADR 52, ADR 58).
 *
 * A flat card is the shape `widget_bg` tinted with its day/night pair and given the reader's
 * opacity as image alpha, as it always was. A finished one is painted ([GroundPainter]) once per
 * branch, at the size this layout is drawn at, and handed to the launcher as a day/night pair of
 * images (`setIcon`, which the launcher resolves on its own, like the colours); the image is
 * clipped to the launcher's corner, which the shape used to draw, and keeps the same image alpha.
 * The glass's thread is two views of its own, at the top and at the foot, shown only where a
 * branch draws one: painted at full size, where the ground is a quarter of it.
 */
internal fun RemoteViews.paintCardGround(context: Context, palette: WidgetPalette, size: WidgetSize) {
    val finished = palette.finished
    if (finished == null) {
        setColorInt(R.id.widget_background, "setColorFilter", palette.background.light, palette.background.dark)
        setInt(R.id.widget_background, "setImageAlpha", palette.backgroundAlpha)
        setViewVisibility(R.id.widget_edge_top, View.GONE)
        setViewVisibility(R.id.widget_edge_bottom, View.GONE)
        return
    }
    val density = context.resources.displayMetrics.density
    val width = (size.width * density).roundToInt().coerceAtLeast(1)
    val height = (size.height * density).roundToInt().coerceAtLeast(1)
    val day = GroundPainter.paintGround(finished.day, width, height, 1f)
    val night = if (finished.night == finished.day) {
        day
    } else {
        GroundPainter.paintGround(finished.night, width, height, 1f)
    }
    setIcon(R.id.widget_background, "setImageIcon", Icon.createWithBitmap(day), Icon.createWithBitmap(night))
    setInt(R.id.widget_background, "setImageAlpha", palette.backgroundAlpha)
    setViewOutlinePreferredRadiusDimen(R.id.widget_background, android.R.dimen.system_app_widget_background_radius)
    setBoolean(R.id.widget_background, "setClipToOutline", true)
    val radius = context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
    val stroke = EdgeStrokeDp * density
    paintEdge(R.id.widget_edge_top, finished, top = true, width, radius, stroke, palette.backgroundAlpha)
    paintEdge(R.id.widget_edge_bottom, finished, top = false, width, radius, stroke, palette.backgroundAlpha)
}

private fun RemoteViews.paintEdge(
    viewId: Int,
    finished: FinishedGrounds,
    top: Boolean,
    width: Int,
    radius: Float,
    stroke: Float,
    alpha: Int,
) {
    val day = finished.day.edge?.takeIf { it.top == top }
    val night = finished.night.edge?.takeIf { it.top == top }
    if (day == null && night == null) {
        setViewVisibility(viewId, View.GONE)
        return
    }
    fun strip(edge: WidgetGround.Edge?): Bitmap =
        edge?.let { GroundPainter.paintEdge(it, width, radius, stroke, 1f) } ?: NoEdge
    setViewVisibility(viewId, View.VISIBLE)
    setIcon(viewId, "setImageIcon", Icon.createWithBitmap(strip(day)), Icon.createWithBitmap(strip(night)))
    setInt(viewId, "setImageAlpha", alpha)
}

/** The glass's thread: one dp, the finest line a launcher draws the same on every density. */
private const val EdgeStrokeDp = 1f

/** A branch with no thread on this edge: one transparent pixel, which takes no room. */
private val NoEdge: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
