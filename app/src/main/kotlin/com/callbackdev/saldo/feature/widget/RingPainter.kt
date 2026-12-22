package com.callbackdev.saldo.feature.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.graphics.createBitmap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What a ring or a bar is filled with; the renderer turns it into the card's inks. */
internal enum class FillInk { ACCENT, ATTENTION, OVER }

/** What a ring says: how much of it is filled ([share], 1 when past it), where today is, what is in its middle. */
internal data class RingArt(
    val share: Float,
    /** Where the filling would be by today; null for no mark. */
    val mark: Float?,
    val ink: FillInk,
    val centre: Centre,
) {
    sealed interface Centre {
        data class Words(val text: String, val over: Boolean = false) : Centre
        data class Icon(val vector: ImageVector) : Centre

        /** A day over its month, as on a calendar's leaf: the number alone would read as a quantity. */
        data class Date(val day: String, val month: String) : Centre
    }
}

/** One branch of the inks a drawing needs. */
internal data class ArtInks(val fill: Int, val track: Int, val ink: Int, val over: Int)

/**
 * The cards' drawings, each a bitmap of the size it is shown at: a ring is an arc with round caps
 * with a mark at any day, which a `RemoteViews` cannot build out of views in the card's own inks.
 *
 * Kept small on purpose: one ring is `side² × 4` bytes and [MaxSidePx] caps the side, so the largest
 * a card can ask for is 0.7 MB and a one-row ring about 50 KB.
 */
internal class RingPainter(private val measure: CardMeasure) {
    private val density = measure.density

    fun ring(sideDp: Float, art: RingArt, inks: ArtInks): Bitmap {
        val side = (sideDp * density).roundToInt().coerceIn(1, MaxSidePx)
        val px = side / sideDp.coerceAtLeast(1f)
        val bitmap = createBitmap(side, side)
        val canvas = Canvas(bitmap)
        val stroke = max(sideDp * StrokeShare, MinStrokeDp) * px
        val inset = stroke / 2f
        val oval = RectF(inset, inset, side - inset, side - inset)
        val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = inks.track
        }
        canvas.drawArc(oval, 0f, FullTurn, false, arc)
        val share = art.share.coerceIn(0f, 1f)
        if (share > 0f) {
            arc.color = inks.fill
            arc.strokeCap = if (share >= 1f) Paint.Cap.BUTT else Paint.Cap.ROUND
            canvas.drawArc(oval, -FullTurn / 4, FullTurn * share, false, arc)
        }
        art.mark?.takeIf { it > 0f && it < 1f }?.let { mark(canvas, side.toFloat(), stroke, it, px, inks.ink) }
        when (val centre = art.centre) {
            is RingArt.Centre.Icon -> icon(canvas, side, px, centre.vector, inks.ink)
            is RingArt.Centre.Words -> words(canvas, side, stroke, px, centre, inks)
            is RingArt.Centre.Date -> date(canvas, side, stroke, px, centre, inks.ink)
        }
        return bitmap
    }

    /**
     * The mark for today, over a gap cut through the arc, which the card's own ground shows through:
     * a flat colour or a finish alike, where a gap painted in one colour would be a patch.
     */
    private fun mark(canvas: Canvas, side: Float, stroke: Float, at: Float, px: Float, ink: Int) {
        val angle = (at * 2 - 0.5f) * PI.toFloat()
        val centre = side / 2f
        val radius = (side - stroke) / 2f
        val inner = radius - stroke / 2f - MarkOverhangDp * px
        val outer = radius + stroke / 2f
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = MarkGapDp * px
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        fun draw() = canvas.drawLine(
            centre + inner * cos(angle), centre + inner * sin(angle),
            centre + outer * cos(angle), centre + outer * sin(angle), line,
        )
        draw()
        line.xfermode = null
        line.color = ink
        line.strokeWidth = MarkWidthDp * px
        draw()
    }

    private fun icon(canvas: Canvas, side: Int, px: Float, vector: ImageVector, ink: Int) {
        val size = min(side * IconShare, MaxIconDp * px).roundToInt().coerceAtLeast(1)
        val at = (side - size) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = ink }
        canvas.drawBitmap(CategoryIconBitmaps.glyph(vector, size), at, at, paint)
    }

    /** The words in the hole, as large as it holds; a hole too small to read one in keeps none. */
    private fun words(canvas: Canvas, side: Int, stroke: Float, px: Float, words: RingArt.Centre.Words, inks: ArtInks) {
        val room = (side - stroke * 2) * WordsShare
        val em = measure.em(words.text, TextWeight.MEDIUM)
        val size = min(room / em, MaxWordsSp * px)
        if (size < MinWordsSp * px) return
        val paint = measure.paint(TextWeight.MEDIUM, size).apply {
            color = if (words.over) inks.over else inks.ink
            textAlign = Paint.Align.CENTER
        }
        val metrics = paint.fontMetrics
        // On the figures' own middle, not the line's: a line box keeps room for descents none has.
        val baseline = side / 2f - metrics.ascent * CapShare / 2f
        canvas.drawText(words.text, side / 2f, baseline, paint)
    }

    /** The day over the smaller month, the two centred as one; the smallest ring of a card holds both. */
    private fun date(canvas: Canvas, side: Int, stroke: Float, px: Float, date: RingArt.Centre.Date, ink: Int) {
        val daySize = min((side - stroke * 2) * DayShare, MaxDaySp * px)
        val monthSize = max(daySize * MonthOfDay, MinWordsSp * px)
        val day = measure.paint(TextWeight.MEDIUM, daySize)
        val month = measure.paint(TextWeight.MEDIUM, monthSize)
        listOf(day, month).forEach {
            it.color = ink
            it.textAlign = Paint.Align.CENTER
        }
        val dayHeight = -day.fontMetrics.ascent * CapShare
        val monthHeight = -month.fontMetrics.ascent * CapShare
        val gap = daySize * DateGap
        val top = (side - dayHeight - gap - monthHeight) / 2f
        canvas.drawText(date.day, side / 2f, top + dayHeight, day)
        canvas.drawText(date.month, side / 2f, top + dayHeight + gap + monthHeight, month)
    }

    /**
     * A budget's slim bar, [widthDp] wide, with the mark for today overhanging it over a sliver of
     * the card's own ground.
     */
    fun bar(widthDp: Float, share: Float, mark: Float?, inks: ArtInks): Bitmap {
        val width = (widthDp * density).roundToInt().coerceAtLeast(1)
        val overhang = RingFit.MarkOverhang * density
        val bar = RingFit.BarHeight * density
        val height = (bar + overhang * 2).roundToInt().coerceAtLeast(1)
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inks.track }
        val round = bar / 2f
        canvas.drawRoundRect(0f, overhang, width.toFloat(), overhang + bar, round, round, paint)
        val filled = width * share.coerceIn(0f, 1f)
        if (filled >= 1f) {
            paint.color = inks.fill
            canvas.drawRoundRect(0f, overhang, max(filled, bar), overhang + bar, round, round, paint)
        }
        if (mark != null && mark > 0f && mark < 1f) {
            val half = MarkWidthDp * density / 2f
            val at = (width * mark).coerceIn(half * 2, width - half * 2)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            canvas.drawRect(at - half * 2, 0f, at + half * 2, height.toFloat(), paint)
            paint.xfermode = null
            paint.color = inks.ink
            canvas.drawRect(at - half, 0f, at + half, height.toFloat(), paint)
        }
        return bitmap
    }

    /**
     * The month day by day: a bar for each of its [length] days against [RingFit.daysScale], the
     * days gone in the ink at half strength, today whole, the days to come a line; and the days that
     * begin a week of the month under them. A day with nothing spent keeps a line too, so the month
     * reads as a row of days and not as a few loose bars. A day past the scale fills the height, with
     * a cut near its top that says it goes on.
     */
    fun days(widthDp: Float, barsDp: Float, spends: List<Float>, length: Int, inks: ArtInks): Bitmap {
        val labels = RingFit.barsLabelHeight(measure.fontScale)
        val width = (widthDp * density).roundToInt().coerceAtLeast(1)
        val bars = barsDp * density
        val bitmap = createBitmap(width, (bars + labels * density).roundToInt().coerceAtLeast(1))
        val canvas = Canvas(bitmap)
        val step = width / length.toFloat()
        val gap = DayGapDp * density
        val floor = DayFloorDp * density
        val most = RingFit.daysScale(spends)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cut = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        for (day in 0 until length) {
            val spent = spends.getOrNull(day)
            paint.color = when {
                spent == null -> inks.track
                day == spends.lastIndex -> inks.fill
                else -> inks.fill.withAlpha(DayGoneAlpha)
            }
            val past = spent != null && spent > most
            val height = if (past) bars else max(floor, (spent ?: 0f) / most * bars)
            val left = day * step + gap / 2
            val right = (day + 1) * step - gap / 2
            canvas.drawRect(left, bars - height, right, bars, paint)
            if (past) canvas.drawRect(left, CutTopDp * density, right, (CutTopDp + CutDp) * density, cut)
        }
        val text = measure.paint(TextWeight.REGULAR, WidgetType.CAPTION * measure.fontScale * density).apply {
            color = inks.ink.withAlpha(LabelAlpha)
        }
        val baseline = bars + LabelGapDp * density - text.fontMetrics.ascent
        for (day in 1..length step DaysInWeek) {
            val label = day.toString()
            val at = (day - 1) * step + gap / 2
            canvas.drawText(label, min(at, width - text.measureText(label)), baseline, text)
        }
        return bitmap
    }

    private fun Int.withAlpha(alpha: Int): Int = (this and 0x00FFFFFF) or (alpha shl 24)

    private companion object {
        /** A 104 dp ring on a 4.0 density screen. */
        const val MaxSidePx = 416
        const val FullTurn = 360f

        /** The stroke as a share of the side: a card is read from further away than a screen. */
        const val StrokeShare = 0.11f
        const val MinStrokeDp = 3f
        const val IconShare = 0.42f
        const val MaxIconDp = 48f
        const val MarkWidthDp = 2f
        const val MarkGapDp = 5f
        const val MarkOverhangDp = 3f

        /** The words' share of the hole, and their bounds. */
        const val WordsShare = 0.72f
        const val MaxWordsSp = 18f
        const val MinWordsSp = 9f

        /** The day's size as a share of the hole and its bound, the month's of the day's, and the air between. */
        const val DayShare = 0.36f
        const val MaxDaySp = 22f
        const val MonthOfDay = 0.62f
        const val DateGap = 0.24f

        /** A figure's height as a share of the ascent. */
        const val CapShare = 0.77f

        const val DayGapDp = 3f
        const val DayFloorDp = 2f
        const val CutTopDp = 5f
        const val CutDp = 2.5f
        const val DayGoneAlpha = 0x8C
        const val LabelAlpha = 0xBF
        const val LabelGapDp = 1f
        const val DaysInWeek = 7
    }
}
