package com.callbackdev.saldo.feature.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.callbackdev.saldo.core.designsystem.theme.WidgetGround
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A finished card's ground ([WidgetGround]), painted into bitmaps a `RemoteViews` can carry
 * (PLANNING.md, ADR 58, 30 Nov 2026). A `RemoteViews` takes no gradient drawable built at
 * run time, and the finish is computed from the reader's colour, so it is painted here, as the
 * ring is.
 *
 * Two bitmaps, each as small as it can be. The ground is all gradients, and a gradient enlarged
 * by the launcher's bilinear filtering stays smooth, so it is painted at a quarter of the card's
 * pixels ([GROUND_SCALE]): about 110 KB for a four-by-two card, where the full size would be
 * 1.8 MB sent at every repaint. The glass's thread is one pixel sharp, so it is painted at full
 * size, in a strip as tall as the corner ([paintEdge]), of which a card carries only the two
 * ends and a sliver of the run between them ([paintThread]).
 */
internal object GroundPainter {
    /** The ground is painted at 1/4 of the card's pixels on each side. */
    const val GROUND_SCALE: Int = 4

    /**
     * The ground for a card [widthPx] by [heightPx], at [alpha] (the reader's opacity): the whole
     * ground thins as one, the way a flat card's colour does, rather than layer by layer.
     */
    fun paintGround(ground: WidgetGround, widthPx: Int, heightPx: Int, alpha: Float): Bitmap {
        val w = ceil(widthPx.coerceAtLeast(1) / GROUND_SCALE.toFloat()).toInt().coerceAtLeast(MIN_SIDE)
        val h = ceil(heightPx.coerceAtLeast(1) / GROUND_SCALE.toFloat()).toInt().coerceAtLeast(MIN_SIDE)
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)
        val all = RectF(0f, 0f, w.toFloat(), h.toFloat())
        canvas.saveLayerAlpha(all, (alpha.coerceIn(0f, 1f) * 255).roundToInt())
        canvas.drawColor(ground.base.toArgb())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        ground.linear?.let { linear ->
            paint.shader = linearShader(linear, w.toFloat(), h.toFloat())
            canvas.drawRect(all, paint)
        }
        ground.washes.forEach { wash ->
            paint.shader = washShader(wash, w.toFloat(), h.toFloat())
            canvas.drawRect(all, paint)
        }
        canvas.restore()
        return bitmap
    }

    /**
     * The glass's thread along one edge of a card [widthPx] wide whose corner is [radiusPx], at
     * [alpha]: the card's own outline, stroked [strokePx] thick and fading out down the curve of
     * the corners, in a strip [edgeStripHeight] tall that sits on that edge.
     */
    fun paintEdge(edge: WidgetGround.Edge, widthPx: Int, radiusPx: Float, strokePx: Float, alpha: Float): Bitmap {
        val w = widthPx.coerceAtLeast(MIN_SIDE)
        val h = edgeStripHeight(radiusPx, strokePx)
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)
        val half = strokePx / 2f
        // The outline runs on past the strip, so only its edge and the start of the corners show.
        val outline = if (edge.top) {
            RectF(half, half, w - half, h + 2 * radiusPx)
        } else {
            RectF(half, -2 * radiusPx, w - half, h - half)
        }
        val ink = edge.color.copy(alpha = edge.color.alpha * alpha.coerceIn(0f, 1f))
        val fade = ink.copy(alpha = 0f)
        val near = if (edge.top) 0f else h.toFloat()
        val far = if (edge.top) radiusPx else h - radiusPx
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            shader = LinearGradient(0f, near, 0f, far, ink.toArgb(), fade.toArgb(), Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(outline, radiusPx, radiusPx, paint)
        return bitmap
    }

    /** The strip [paintEdge] paints: the corner's height and the stroke. */
    fun edgeStripHeight(radiusPx: Float, strokePx: Float): Int =
        ceil(radiusPx + strokePx).toInt().coerceAtLeast(MIN_SIDE)

    /**
     * The glass's thread as a card carries it: the two ends of [paintEdge]'s strip, where it turns
     * down the corners, and between them a sliver of its straight run for the launcher to stretch.
     * Along the run every column of the strip is the same, so three small bitmaps draw what the
     * whole strip would, at about a sixth of its weight on a four-cell card: the whole strip
     * weighs more than the ground it lies on, and a card's bitmaps are sent at every repaint.
     */
    fun paintThread(
        edge: WidgetGround.Edge,
        widthPx: Int,
        radiusPx: Float,
        strokePx: Float,
        alpha: Float,
    ): EdgeThread {
        val corner = edgeStripHeight(radiusPx, strokePx).coerceAtMost((widthPx / 2).coerceAtLeast(1))
        val strip = paintEdge(edge, 2 * corner + MIN_SIDE, radiusPx, strokePx, alpha)
        return EdgeThread(
            start = Bitmap.createBitmap(strip, 0, 0, corner, strip.height),
            run = Bitmap.createBitmap(strip, corner, 0, MIN_SIDE, strip.height),
            end = Bitmap.createBitmap(strip, corner + MIN_SIDE, 0, corner, strip.height),
        )
    }

    /** [paintThread]'s three pieces, from the card's left to its right, each as tall as the strip. */
    class EdgeThread(val start: Bitmap, val run: Bitmap, val end: Bitmap)

    /**
     * A gradient at [WidgetGround.Linear.angleDegrees] read as a page reads one: the line runs
     * through the centre, long enough that its ends touch the far corners.
     */
    private fun linearShader(linear: WidgetGround.Linear, w: Float, h: Float): Shader {
        val angle = linear.angleDegrees * PI / 180
        val dx = sin(angle).toFloat()
        val dy = -cos(angle).toFloat()
        val half = (abs(w * dx) + abs(h * dy)) / 2f
        val cx = w / 2f
        val cy = h / 2f
        return LinearGradient(
            cx - dx * half,
            cy - dy * half,
            cx + dx * half,
            cy + dy * half,
            linear.stops.map { it.second.toArgb() }.toIntArray(),
            linear.stops.map { it.first }.toFloatArray(),
            Shader.TileMode.CLAMP,
        )
    }

    /**
     * A colour washed in from a corner: a radial gradient centred on it, stretched into an ellipse
     * [WidgetGround.Wash.width] by [WidgetGround.Wash.height] times the card, its alpha at each stop.
     */
    private fun washShader(wash: WidgetGround.Wash, w: Float, h: Float): Shader {
        val x = if (wash.corner == WidgetGround.Corner.TOP_START) 0f else w
        val y = if (wash.corner == WidgetGround.Corner.TOP_START) 0f else h
        val rx = wash.width * w
        val ry = wash.height * h
        return RadialGradient(
            x,
            y,
            rx,
            wash.alphas.map { (_, alpha) -> wash.color.copy(alpha = wash.color.alpha * alpha).toArgb() }.toIntArray(),
            wash.alphas.map { (at, _) -> at }.toFloatArray(),
            Shader.TileMode.CLAMP,
        ).apply {
            setLocalMatrix(Matrix().apply { setScale(1f, ry / rx, x, y) })
        }
    }

    private const val MIN_SIDE = 2
}
