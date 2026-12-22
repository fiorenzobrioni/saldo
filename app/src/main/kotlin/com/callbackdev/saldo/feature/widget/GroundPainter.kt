package com.callbackdev.saldo.feature.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.callbackdev.saldo.core.designsystem.theme.WidgetGround
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A finished card's ground ([WidgetGround]), painted into bitmaps a `RemoteViews` can carry
 * (ADR 58). A `RemoteViews` takes no gradient drawable built at run time, and the finish is
 * computed from the reader's colour, so it is painted here, as the ring is.
 *
 * **The grain is what keeps a dark gradient smooth.** A card's ground moves by some forty levels
 * of 255 over its height, so in eight bits it is forty flat strips a dozen pixels tall, unless each
 * pixel is rounded up or down by chance, as often as its true value asks ([paintGround]). Until
 * 22 Dec 2026 the ground was painted at a quarter of the card's pixels with the platform's ordered
 * dither, whose pattern, enlarged four times by the launcher, came out as rows (ADR 60). It is now
 * painted at the card's own pixels wherever [GroundBudget] allows, and with grain at any scale.
 *
 * The glass's thread is one pixel sharp, so it is painted at full size, in a strip as tall as the
 * corner ([paintEdge]), of which a card carries only the two ends and a sliver of the run between
 * them ([paintThread]).
 */
internal object GroundPainter {

    /**
     * The ground for a card [widthPx] by [heightPx], at one pixel for every [scale] of the card's
     * on each side; the launcher enlarges it. Opaque: the reader's opacity is the image's.
     */
    fun paintGround(ground: WidgetGround, widthPx: Int, heightPx: Int, scale: Int = 1): Bitmap {
        val w = ceil(widthPx.coerceAtLeast(1) / scale.toFloat()).toInt().coerceAtLeast(MIN_SIDE)
        val h = ceil(heightPx.coerceAtLeast(1) / scale.toFloat()).toInt().coerceAtLeast(MIN_SIDE)
        val field = GroundField(ground, w, h)
        val pixels = IntArray(w * h)
        val grain = Grain()
        val rgb = FloatArray(CHANNELS)
        var at = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                field.at(x + 0.5f, y + 0.5f, rgb)
                pixels[at++] = Opaque or
                    (grain.round(rgb[0]) shl 16) or
                    (grain.round(rgb[1]) shl 8) or
                    grain.round(rgb[2])
            }
        }
        return createBitmap(w, h).apply { setPixels(pixels, 0, w, 0, 0, w, h) }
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

    private const val MIN_SIDE = 2
    private const val CHANNELS = 3
    private const val Opaque = 0xFF shl 24
}

/**
 * The ground as a function of the place on the card: its base, the gradient over it, the washes
 * over both, each composed in sRGB as a canvas would, but in floats, so what is rounded is only the
 * final colour.
 */
private class GroundField(ground: WidgetGround, private val w: Int, private val h: Int) {
    private val base = ground.base.channels()

    private val line: Ramp? = ground.linear?.let { linear ->
        Ramp(linear.stops.map { it.first }, linear.stops.map { it.second.channels() })
    }

    // A gradient's angle read as a page reads one: its line runs through the centre, long enough
    // that its ends touch the far corners.
    private val angle = (ground.linear?.angleDegrees ?: 0f) * PI / 180
    private val dx = sin(angle).toFloat()
    private val dy = -cos(angle).toFloat()
    private val length = (abs(w * dx) + abs(h * dy)).coerceAtLeast(1f)

    private val washes = ground.washes.map { WashField(it) }

    /** A colour washed in from a corner: an ellipse centred on it, its strength by the distance. */
    private inner class WashField(wash: WidgetGround.Wash) {
        val color = wash.color.channels()
        val strength = Ramp(
            wash.alphas.map { it.first },
            wash.alphas.map { floatArrayOf(it.second * wash.color.alpha) },
        )
        private val x = if (wash.corner == WidgetGround.Corner.TOP_START) 0f else w.toFloat()
        private val y = if (wash.corner == WidgetGround.Corner.TOP_START) 0f else h.toFloat()
        private val rx = wash.width * w
        private val ry = wash.height * h

        fun distance(px: Float, py: Float): Float {
            val u = (px - x) / rx
            val v = (py - y) / ry
            return sqrt(u * u + v * v)
        }
    }

    /** The colour at [px], [py], its three channels from 0 to 255, into [out]. */
    fun at(px: Float, py: Float, out: FloatArray) {
        if (line == null) {
            base.copyInto(out)
        } else {
            line.at(((px - w / 2f) * dx + (py - h / 2f) * dy) / length + 0.5f, out)
        }
        for (wash in washes) {
            val alpha = wash.strength.first(wash.distance(px, py))
            if (alpha <= 0f) continue
            for (i in out.indices) out[i] += (wash.color[i] - out[i]) * alpha
        }
    }
}

/** Values along a gradient, read from a table fine enough that no step of it is a level. */
private class Ramp(stops: List<Float>, values: List<FloatArray>) {
    private val size = values.first().size
    private val table = FloatArray((Steps + 1) * size).also { table ->
        var next = 1
        for (step in 0..Steps) {
            val t = step / Steps.toFloat()
            while (next < stops.lastIndex && t > stops[next]) next++
            val span = (stops[next] - stops[next - 1]).coerceAtLeast(MinSpan)
            val part = ((t - stops[next - 1]) / span).coerceIn(0f, 1f)
            for (i in 0 until size) {
                table[step * size + i] = values[next - 1][i] + (values[next][i] - values[next - 1][i]) * part
            }
        }
    }

    private fun value(t: Float, i: Int): Float {
        val at = t.coerceIn(0f, 1f) * Steps
        val low = at.toInt().coerceAtMost(Steps - 1)
        val from = table[low * size + i]
        return from + (table[(low + 1) * size + i] - from) * (at - low)
    }

    fun at(t: Float, out: FloatArray) {
        for (i in 0 until size) out[i] = value(t, i)
    }

    fun first(t: Float): Float = value(t, 0)

    private companion object {
        const val Steps = 1024
        const val MinSpan = 1e-6f
    }
}

/**
 * The chance a value is rounded by: a level up as often as its fraction says, so the average over
 * any few pixels is the true value. The sequence is always the same, so a card repainted with
 * nothing changed is the same picture.
 */
private class Grain {
    private var state = Seed

    fun round(value: Float): Int {
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        val chance = (state ushr 8) * Unit
        return (value + chance).toInt().coerceIn(0, 255)
    }

    private companion object {
        const val Seed = 0x2545F491
        const val Unit = 1f / (1 shl 24)
    }
}

private fun Color.channels(): FloatArray = floatArrayOf(red * 255f, green * 255f, blue * 255f)

/**
 * How finely the grounds of one update are painted. A launcher and the system both keep what an
 * update carries, and Android refuses one whose bitmaps weigh more than a screen and a half, which
 * crashes the app that sent it. So one update's grounds share [BYTES]: the first ones asked for,
 * the size the card has with the phone upright, at the card's own pixels where that fits, the rest
 * a half or a third of them, where the grain still hides the steps and only grows coarser.
 */
internal class GroundBudget(private var left: Int = BYTES) {

    /** The scale for [images] grounds of [widthPx] by [heightPx], taken out of what is left. */
    fun scaleFor(widthPx: Int, heightPx: Int, images: Int): Int {
        fun cost(scale: Int) = widthPx.toLong() / scale * (heightPx / scale) * BYTES_PER_PIXEL * images
        val scale = (1 until COARSEST).firstOrNull { cost(it) <= left } ?: COARSEST
        left = (left - cost(scale)).coerceAtLeast(0).toInt()
        return scale
    }

    companion object {
        /** A four-by-two card at its own pixels on a phone of density 3 is 2.5 MB. */
        const val BYTES = 3 * 1024 * 1024
        const val COARSEST = 4
        private const val BYTES_PER_PIXEL = 4
    }
}
