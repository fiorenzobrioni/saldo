package com.callbackdev.saldo.feature.widget

import kotlin.math.floor

/*
 * The arithmetic of the ring cards, «At a glance» and «Budget» (ADR 61): given the size the
 * launcher really granted, in dp, the reader's text size and what [CardMeasure] measured, which
 * form a card takes and what it holds. Pure, so a test pins every form at the reference grants:
 * one row is about 85 dp tall, two 189, three 293; one cell 85 dp wide, two 159, three 250, four 340.
 *
 * The circle is **the family's circle** ([cellCircle], [rowCircle], [tallCircle]): every card of the
 * developer's apps that draws one draws it at the size these three give for the card's size,
 * whatever its words say, so two cards of one size side by side show one circle. A change to them
 * or to their constants is the family's, decided with the committente, never this app's alone.
 */

/** The forms of a ring card. */
internal enum class RingForm {
    /** One cell wide: the ring, and its figure under it where the height holds one. */
    CELL,

    /** One row: the ring at the leading edge, two lines beside it, a third thing at the far edge. */
    ROW,

    /** Two rows and up: the ring in the top trailing corner, the words from the bottom leading one. */
    TALL,

    /** Two rows and up, four cells wide, with the days: the row on top, the month's bars under it. */
    DAYS,

    /** Two rows and up with the other budgets in a row at its foot. */
    OTHERS,
}

/** Where the words of a [RingForm.OTHERS] card stand: under the ring, or in a column beside it. */
internal enum class OthersWords { UNDER, BESIDE }

/**
 * What a ring card is asked to hold, measured in the launcher's face.
 *
 * @property heroEm the figure on one line, in ems of the bold face.
 * @property rowFigureEm the row's first line, in ems of the face it is set in.
 * @property rowFigureSizes the sizes that line may take at ease, largest first.
 * @property cellFigureEm the figure under a one-cell ring, in ems of the medium face.
 * @property rowLineEms the row's second line, fullest first, in ems of the regular face.
 * @property nameEms the card's name in ems of the medium face, over one line, two and three.
 * @property farEms what stands at a row's far edge, fullest first, on one line, in ems; empty for none.
 * @property farTwoLineEms the same over two lines: the wider of the two.
 * @property noteLines the lines each form of the sentence takes across the inner width at
 *   [WidgetType.BODY], fullest first; empty where there is none.
 * @property detailLines the lines each form of the last words takes across the inner width, fullest
 *   first; [Int.MAX_VALUE] for a form that cannot take the lines it is meant to.
 * @property lastEm the last fact on one line, in ems: a third line beside the ring of a tall [RingForm.DAYS].
 * @property days the month's days are asked for.
 * @property others how many other budgets the foot is asked to hold.
 * @property besideDetailLines, besideNoteLines [detailLines] and [noteLines] across [besideWidth].
 */
internal data class RingSpec(
    val width: Float,
    val height: Float,
    val fontScale: Float,
    val heroEm: Float,
    val rowFigureEm: Float,
    val rowFigureSizes: List<Float> = RingFit.WordFigureSizes,
    val cellFigureEm: Float = 0f,
    val rowLineEms: List<Float> = emptyList(),
    val nameEms: List<Float> = emptyList(),
    val farEms: List<Float> = emptyList(),
    val farTwoLineEms: List<Float> = farEms,
    val noteLines: List<Int> = emptyList(),
    val detailLines: List<Int> = emptyList(),
    val lastEm: Float = 0f,
    val days: Boolean = false,
    val others: Int = 0,
    val besideDetailLines: List<Int> = emptyList(),
    val besideNoteLines: List<Int> = emptyList(),
)

/**
 * The card's plan: the circle's side in dp, and by form which of the caller's lines are drawn (an
 * index into the list it was chosen from, -1 for none), at which size and over how many lines.
 */
internal data class RingPlan(
    val form: RingForm,
    val circle: Float,
    val cellFigure: Boolean = false,
    val figureSp: Float = 0f,
    val line: Int = -1,
    val lineSp: Float = WidgetType.BODY,
    val far: Int = -1,
    val farLines: Int = 0,
    val farWidth: Float = 0f,
    val lastUnderLine: Boolean = false,
    val heroSp: Float = WidgetType.HERO,
    val nameBeside: Boolean = true,
    val nameSp: Float = WidgetType.BODY,
    val nameLines: Int = 0,
    val note: Int = -1,
    val noteLines: Int = 0,
    val detail: Int = -1,
    val detailLines: Int = 0,
    val barsHeight: Float = 0f,
    val headerHeight: Float = 0f,
    val words: OthersWords = OthersWords.UNDER,
    val zone: Float = 0f,
    val besideHeight: Float = 0f,
    val slots: SlotsPlan? = null,
)

/**
 * The row of other budgets: [slots] of one width across the card, of which [shown] are budgets and
 * the last says [more] when they do not all fit; each with its name where [names]; [height] tall.
 */
internal data class SlotsPlan(val slots: Int, val shown: Int, val more: Int, val names: Boolean, val height: Float)

@Suppress("TooManyFunctions") // One card's arithmetic, a function per form.
internal object RingFit {
    // --- The family's card ----------------------------------------------------------------------

    /** The words' inset, the snug one above and below a one-row card, and a one-cell card's sides. */
    const val Padding = 14f
    const val PaddingSnug = 6f
    const val CellPadding = 8f

    /** Two rows, on every grid measured; and under this a card is one cell wide. */
    const val TallMinHeight = 150f
    const val CellMaxWidth = 120f

    // --- The family's circle --------------------------------------------------------------------

    /** One cell wide: the cell's shorter side, less its inset. */
    fun cellCircle(width: Float, height: Float): Float =
        (minOf(width, height) - CellCircleInset * 2).coerceIn(CellCircleMin, CircleCeiling)

    /** One row: the height inside the snug insets, never so wide that the words lose [RowCircleWords]. */
    fun rowCircle(width: Float, height: Float): Float = minOf(
        height - PaddingSnug * 2,
        width - Padding * 2 - CircleGap - RowCircleWords,
    ).coerceIn(RowCircleMin, RowCircleMax)

    /**
     * Two rows and up: the height left over a budgeted band of words, never measured (a figure and
     * three lines of text under three cells wide, a figure and two from three, where a sentence that
     * takes two lines on two cells takes one), between [RowCircleMin] and a ceiling that grows with
     * the card.
     */
    fun tallCircle(width: Float, height: Float, fontScale: Float): Float {
        val inner = height - Padding * 2
        val innerWidth = width - Padding * 2
        val lines = if (width < WideMin) 3 else 2
        val band = WidgetType.HERO + lines * WidgetType.BODY
        val ceiling = maxOf(CircleCeiling, CircleShare * minOf(inner, innerWidth))
        return quarterPoint(
            // A card under 72 dp has less than the smallest circle inside its insets. It is one cell
            // wide and takes [cellCircle], but it is asked here too: an answer, never an empty range.
            (inner - band * LineBoxEm * fontScale)
                .coerceIn(RowCircleMin, maxOf(RowCircleMin, minOf(ceiling, innerWidth))),
        )
    }

    const val CellCircleMin = 36f
    const val CellCircleInset = 8f
    const val RowCircleMin = 44f
    const val RowCircleMax = 56f
    const val CircleCeiling = 104f
    const val CircleShare = 0.45f

    /** The air between a circle and the words beside it, and the words a row's circle leaves room for. */
    const val CircleGap = 12f
    const val RowCircleWords = 84f

    /** Three cells. */
    const val WideMin = 230f

    // --- The forms ------------------------------------------------------------------------------

    fun plan(spec: RingSpec): RingPlan = when {
        spec.width < CellMaxWidth -> cell(spec)
        spec.height < TallMinHeight -> row(spec)
        spec.days -> days(spec) ?: tall(spec)
        spec.others > 0 -> others(spec) ?: tall(spec)
        else -> tall(spec)
    }

    /** One cell: the figure under the circle only where the height holds both; the circle never yields. */
    private fun cell(spec: RingSpec): RingPlan {
        val inner = spec.height - (if (spec.height < TallMinHeight) PaddingSnug else Padding) * 2
        val circle = cellCircle(spec.width, spec.height)
        val fits = inner - circle >= lineHeight(WidgetType.LABEL, spec.fontScale) + CellGap &&
            spec.cellFigureEm > 0f &&
            widthOf(spec.cellFigureEm, WidgetType.LABEL, spec.fontScale) <= spec.width - CellPadding * 2
        return RingPlan(form = RingForm.CELL, circle = circle, cellFigure = fits, figureSp = WidgetType.LABEL)
    }

    /**
     * One row: the circle where the words beside it keep [RowWordsMin]; the figure over the fullest
     * second line that stays whole, both a size smaller on a narrow row; at the far edge what the
     * words leave room for, over two lines when one would be wider than [FarOneLine].
     */
    private fun row(spec: RingSpec): RingPlan {
        val scale = spec.fontScale
        val inner = spec.height - PaddingSnug * 2
        val width = spec.width - Padding * 2
        val hasCircle = width - CircleGap - RowCircleMin >= RowWordsMin
        val circle = if (hasCircle) rowCircle(spec.width, spec.height) else 0f
        val words = width - if (hasCircle) circle + CircleGap else 0f
        val narrow = words < RowWordsComfort
        val figureSizes = if (narrow) NarrowFigureSizes else spec.rowFigureSizes
        val lineSizes = if (narrow) NarrowLineSizes else LineSizes
        fun figureFor(lineSp: Float) = figureSizes.firstOrNull {
            widthOf(spec.rowFigureEm, it, scale) <= words &&
                lineHeight(it, scale) + lineHeight(lineSp, scale) <= inner
        } ?: minOf(figureSizes.last(), quarterPoint(spThatFits(words, spec.rowFigureEm, scale)))
        val (line, startSp) = lineBesideFar(spec, lineSizes, words, inner, ::figureFor)
        var lineSp = startSp
        var figureSp = figureFor(lineSp)
        while (lineHeight(figureSp, scale) + lineHeight(lineSp, scale) > inner && lineSp > LineMin) lineSp -= 1f
        if (lineHeight(figureSp, scale) + lineHeight(lineSp, scale) > inner) {
            figureSp = minOf(figureSp, quarterPoint(sizeForLine(inner - lineHeight(lineSp, scale), scale)))
        }
        val need = maxOf(
            widthOf(spec.rowFigureEm, figureSp, scale),
            spec.rowLineEms.getOrNull(line)?.let { widthOf(it, lineSp, scale) } ?: 0f,
        )
        val far = far(spec, room = words - need - FarGap, height = inner)
        return RingPlan(
            form = RingForm.ROW,
            circle = circle,
            figureSp = figureSp,
            line = line,
            lineSp = lineSp,
            far = far?.index ?: -1,
            farLines = far?.lines ?: 0,
            farWidth = far?.width ?: 0f,
        )
    }

    /** The fullest of [ems] that fits [width] whole at one of [sizes]; else the last, as large as it can be read. */
    private fun fullest(ems: List<Float>, sizes: List<Float>, width: Float, scale: Float): Pair<Int, Float> {
        ems.forEachIndexed { index, em ->
            sizes.firstOrNull { widthOf(em, it, scale) <= width }?.let { return index to it }
        }
        val last = ems.lastOrNull() ?: return -1 to sizes.last()
        return ems.lastIndex to quarterPoint(spThatFits(width, last, scale)).coerceIn(SmallestSp, sizes.last())
    }

    /**
     * The second line, giving a size or a word before the far edge goes without its own: the fullest
     * form, at the largest size, that stays whole and leaves it room; else the fullest that stays
     * whole. The last form, the shortest there is, is never taken for that: it says the least.
     */
    private fun lineBesideFar(
        spec: RingSpec,
        sizes: List<Float>,
        words: Float,
        height: Float,
        figureFor: (Float) -> Float,
    ): Pair<Int, Float> {
        val giving = spec.rowLineEms.size.let { if (it > 2) it - 1 else it }
        for (index in 0 until giving) {
            for (sp in sizes) {
                val lineWidth = widthOf(spec.rowLineEms[index], sp, spec.fontScale)
                val need = maxOf(lineWidth, widthOf(spec.rowFigureEm, figureFor(sp), spec.fontScale))
                if (lineWidth <= words && far(spec, words - need - FarGap, height) != null) return index to sp
            }
        }
        return fullest(spec.rowLineEms, sizes, words, spec.fontScale)
    }

    private class Far(val index: Int, val lines: Int, val width: Float)

    /** The fullest thing the far edge holds whole in [room] by [height], or null. */
    private fun far(spec: RingSpec, room: Float, height: Float): Far? {
        if (room < FarMin) return null
        val scale = spec.fontScale
        spec.farEms.indices.forEach { i ->
            val one = widthOf(spec.farEms[i], WidgetType.BODY, scale)
            if (one <= minOf(room, FarOneLine) && lineHeight(WidgetType.BODY, scale) <= height) return Far(i, 1, one)
            val two = widthOf(spec.farTwoLineEms[i], WidgetType.BODY, scale)
            if (two <= room && linesHeight(WidgetType.BODY, 2, scale) <= height) return Far(i, 2, two)
        }
        return null
    }

    /** The width of the column beside a tall circle. */
    fun beside(width: Float, height: Float, fontScale: Float): Float =
        width - Padding * 2 - tallCircle(width, height, fontScale) - CircleGap

    /**
     * Whether a tall card's name stands beside its circle. The caller asks it before measuring the
     * last words, which carry the name where it does not.
     */
    fun nameBeside(width: Float, height: Float, fontScale: Float): Boolean =
        beside(width, height, fontScale) >= NameBesideMin

    /** The name's size and lines: the largest at which it stands whole within the circle's height. */
    private fun name(spec: RingSpec, circle: Float): Pair<Float, Int> {
        val room = spec.width - Padding * 2 - circle - CircleGap
        for (sp in NameSizes) {
            spec.nameEms.forEachIndexed { index, em ->
                val lines = index + 1
                val fits = widthOf(em, sp, spec.fontScale) <= room && linesHeight(sp, lines, spec.fontScale) <= circle
                if (fits) return sp to lines
            }
        }
        val sp = NameSizes.last()
        return sp to spec.nameEms.indices.map { it + 1 }.lastOrNull { linesHeight(sp, it, spec.fontScale) <= circle }
            .let { it ?: 1 }
    }

    /** The sentence whole or not at all, up to two lines under three cells wide, one from them. */
    private fun note(spec: RingSpec, lines: List<Int>, left: Float): Int {
        val most = if (spec.width < WideMin) 2 else 1
        return lines.indexOfFirst { it in 1..most && bandLine(WidgetType.BODY, spec.fontScale) * it <= left }
    }

    /**
     * Two rows and up: the circle in the top trailing corner with the name beside it; from the
     * bottom, the hero, the sentence, the last words in the fullest form the card has the lines for.
     * The circle yields only where the hero and one line would not fit under it (a large text size),
     * never under [RowCircleMin]; the last words come before the sentence; what is left is air.
     */
    private fun tall(spec: RingSpec): RingPlan {
        val scale = spec.fontScale
        val inner = spec.height - Padding * 2
        val body = bandLine(WidgetType.BODY, scale)
        val heroSp = quarterPoint(minOf(WidgetType.HERO, spThatFits(spec.width - Padding * 2, spec.heroEm, scale)))
        val room = inner - bandLine(heroSp, scale)
        val most = tallCircle(spec.width, spec.height, scale)
        val hasDetail = spec.detailLines.isNotEmpty() && room - body >= RowCircleMin
        val under = if (hasDetail) room - body else room
        val circle = when {
            under >= most - Rounding -> most
            under >= RowCircleMin -> quarterPoint(under)
            else -> 0f
        }
        val beside = circle > 0f && nameBeside(spec.width, spec.height, scale)
        val (nameSp, nameLines) = name(spec, circle)
        var left = room - circle
        // Counted with a hair to spare: the band is in floats, and it fits the circle exactly.
        val allowed = if (hasDetail) floor((left + Rounding) / body).toInt().coerceIn(1, DetailMaxLines) else 0
        val detail = if (allowed == 0) {
            -1
        } else {
            spec.detailLines.indexOfFirst { it <= allowed }.takeIf { it >= 0 } ?: spec.detailLines.lastIndex
        }
        val detailLines = if (detail >= 0) minOf(spec.detailLines[detail], allowed) else 0
        left -= body * detailLines
        val note = note(spec, spec.noteLines, left + Rounding)
        return RingPlan(
            form = RingForm.TALL,
            circle = circle,
            heroSp = heroSp,
            nameBeside = beside,
            nameSp = nameSp,
            nameLines = if (beside) nameLines else 0,
            note = note,
            noteLines = spec.noteLines.getOrElse(note) { 0 },
            detail = detail,
            detailLines = detailLines,
        )
    }

    /**
     * Four cells and two rows: the one-row composition on top, as tall as the circle, and under it
     * the month day by day. Null where the bars would be too short to read as days.
     */
    private fun days(spec: RingSpec): RingPlan? {
        if (spec.width < DaysMinWidth) return null
        val scale = spec.fontScale
        val circle = tallCircle(spec.width, spec.height, scale)
        val words = spec.width - Padding * 2 - circle - CircleGap
        // The figure gives a size before the far edge goes without its sentence, and then no more.
        fun figureIn(room: Float) = DaysFigureSizes.firstOrNull { widthOf(spec.heroEm, it, scale) <= room }
            ?: minOf(DaysFigureSizes.last(), quarterPoint(spThatFits(words, spec.heroEm, scale)))
        val farWidth = spec.farTwoLineEms.minOfOrNull { widthOf(it, WidgetType.BODY, scale) + FarGap } ?: 0f
        val figureSp = figureIn(words - farWidth)
        val (line, lineSp) = lineBesideFar(spec.copy(rowFigureEm = spec.heroEm), LineSizes, words, circle) { figureSp }
        val lineWidth = spec.rowLineEms.getOrNull(line)?.let { widthOf(it, lineSp, scale) } ?: 0f
        val need = maxOf(widthOf(spec.heroEm, figureSp, scale), lineWidth)
        val lines = lineHeight(figureSp, scale) + lineHeight(lineSp, scale)
        val header = maxOf(circle, lines)
        val far = far(spec, words - need - FarGap, header)
        // On a card taller still the last fact is a third line under the figure's.
        val last = spec.lastEm > 0f && lines + lineHeight(WidgetType.BODY, scale) <= header &&
            widthOf(spec.lastEm, WidgetType.BODY, scale) <= words - (far?.let { it.width + FarGap } ?: 0f)
        val bars = spec.height - Padding * 2 - header - BarsGap - barsLabelHeight(scale)
        if (bars < BarsMinHeight) return null
        return RingPlan(
            form = RingForm.DAYS,
            circle = circle,
            figureSp = figureSp,
            line = line,
            lineSp = lineSp,
            far = far?.index ?: -1,
            farLines = far?.lines ?: 0,
            farWidth = far?.width ?: 0f,
            lastUnderLine = last,
            headerHeight = header,
            barsHeight = minOf(bars, BarsMaxHeight),
        )
    }

    /**
     * What the full height of the days' bars stands for: the dearest day, but for the few that dwarf
     * the rest. A rent on the 1st is ten times a day's shopping, and against it every other day of
     * every month would be a line: a day more than [OutlierTimes] the next one down is left out of
     * the scale, [OutliersMax] at most, and its bar is drawn cut ([RingPainter.days]).
     */
    fun daysScale(spends: List<Float>): Float {
        val dearest = spends.filter { it > 0f }.sortedDescending()
        var top = 0
        while (top < OutliersMax && top < dearest.lastIndex && dearest[top] > dearest[top + 1] * OutlierTimes) top++
        return dearest.getOrElse(top) { 1f }
    }

    fun barsLabelHeight(fontScale: Float): Float = lineHeight(WidgetType.CAPTION, fontScale)

    // --- The other budgets ----------------------------------------------------------------------

    /** As many slots as the inner width holds at [SlotMin] each. */
    fun slots(width: Float): Int =
        floor((width - Padding * 2 + SlotGap) / (SlotMin + SlotGap)).toInt().coerceIn(1, SlotsMax)

    /** A slot's icon and figure, its name where [names], its bar with the mark for today overhanging it. */
    fun slotHeight(names: Boolean, fontScale: Float): Float =
        maxOf(lineHeight(WidgetType.BODY, fontScale), SlotIcon) +
            (if (names) lineHeight(WidgetType.LABEL, fontScale) else 0f) + BarGap + BarHeight + MarkOverhang * 2

    /** Whether a card this size has room for the row at all: four cells, or three rows. */
    fun holdsOthers(width: Float, height: Float): Boolean =
        height >= TallMinHeight && width >= CellMaxWidth && (width >= DaysMinWidth || height >= OthersMinHeight)

    /**
     * The other budgets in a row at the foot, the circle the family's in the top trailing corner of
     * the room left over it, and the words in the fullest layout that room has: under the circle, or
     * in a column beside it where under is too low. The row gives its names before the card gives its
     * last words, and where none of it stands the card is its own budget's alone.
     */
    private fun others(spec: RingSpec): RingPlan? {
        val scale = spec.fontScale
        val circle = tallCircle(spec.width, spec.height, scale)
        val slots = slots(spec.width)
        val shown = if (spec.others > slots) slots - 1 else spec.others
        // A row that would only count them opens nothing a touch on the card does not.
        if (shown == 0) return null
        return listOf(true, false).firstNotNullOfOrNull { names ->
            val row = slotHeight(names, scale)
            val zone = spec.height - Padding * 2 - row - OthersGap
            val plan = if (zone < circle) null else othersUnder(spec, circle, zone) ?: othersBeside(spec, circle, zone)
            plan?.copy(zone = zone, slots = SlotsPlan(slots, shown, spec.others - shown, names, row))
        }
    }

    private fun othersUnder(spec: RingSpec, circle: Float, zone: Float): RingPlan? {
        val scale = spec.fontScale
        val body = bandLine(WidgetType.BODY, scale)
        val heroSp = quarterPoint(minOf(WidgetType.HERO, spThatFits(spec.width - Padding * 2, spec.heroEm, scale)))
        var left = zone - circle - bandLine(heroSp, scale)
        val beside = nameBeside(spec.width, spec.height, scale)
        val allowed = floor((left + Rounding) / body).toInt().coerceIn(0, DetailMaxLines)
        val detail = spec.detailLines.indexOfFirst { it <= allowed }
        if (allowed == 0 || detail < 0) return null
        left -= body * spec.detailLines[detail]
        val (nameSp, nameLines) = name(spec, circle)
        val note = note(spec, spec.noteLines, left + Rounding)
        return RingPlan(
            form = RingForm.OTHERS,
            circle = circle,
            heroSp = heroSp,
            nameBeside = beside,
            nameSp = nameSp,
            nameLines = if (beside) nameLines else 0,
            note = note,
            noteLines = spec.noteLines.getOrElse(note) { 0 },
            detail = detail,
            detailLines = spec.detailLines[detail],
            words = OthersWords.UNDER,
        )
    }

    private fun othersBeside(spec: RingSpec, circle: Float, zone: Float): RingPlan? {
        val scale = spec.fontScale
        val body = bandLine(WidgetType.BODY, scale)
        val room = beside(spec.width, spec.height, scale)
        val heroSp = quarterPoint(
            minOf(WidgetType.HERO, spThatFits(room, spec.heroEm, scale), (zone - body) / (LineBoxEm * scale)),
        )
        if (heroSp < BesideHeroMin) return null
        var left = zone - bandLine(heroSp, scale)
        val allowed = floor((left + Rounding) / body).toInt().coerceIn(0, DetailMaxLines)
        val detail = spec.besideDetailLines.indexOfFirst { it <= allowed }
        if (allowed == 0 || detail < 0) return null
        val detailLines = spec.besideDetailLines[detail]
        left -= body * detailLines
        val note = note(spec, spec.besideNoteLines, left + Rounding)
        val noteLines = spec.besideNoteLines.getOrElse(note) { 0 }
        return RingPlan(
            form = RingForm.OTHERS,
            circle = circle,
            heroSp = heroSp,
            nameBeside = false,
            note = note,
            noteLines = noteLines,
            detail = detail,
            detailLines = detailLines,
            words = OthersWords.BESIDE,
            besideHeight = bandLine(heroSp, scale) + body * (detailLines + noteLines),
        )
    }

    /** A slot's figure beside its icon: at the body's size where it fits, else as large as fits. */
    fun slotFigureSp(slot: Float, em: Float, fontScale: Float): Float =
        minOf(WidgetType.BODY, quarterPoint(spThatFits(slot - SlotIcon - IconGap, em, fontScale)))

    /** Under this a row's figure is too small to be the thing read first: the card says less, larger. */
    const val NarrowFigureMin = 14f

    // --- The numbers ----------------------------------------------------------------------------

    const val CellGap = 4f

    /** A row whose figure is a number alone reads it as a hero; one that is words, a step quieter. */
    val NumberFigureSizes = listOf(WidgetType.DISPLAY, 26f, WidgetType.TITLE, 20f, 18f, WidgetType.BODY)
    val WordFigureSizes = listOf(20f, 18f, WidgetType.BODY)
    private val NarrowFigureSizes = listOf(WidgetType.BODY, 15f, 14f)
    private val DaysFigureSizes = listOf(WidgetType.HERO, WidgetType.DISPLAY, 26f)
    private val LineSizes = listOf(WidgetType.BODY, 14f)
    private val NarrowLineSizes = listOf(14f, WidgetType.LABEL, 12f)
    private const val LineMin = 11f
    private const val SmallestSp = 9f
    private const val RowWordsMin = 72f
    private const val RowWordsComfort = 150f

    const val FarGap = 8f
    private const val FarMin = 56f
    private const val FarOneLine = 100f

    private const val NameBesideMin = 56f
    private val NameSizes = listOf(WidgetType.BODY, 14f, WidgetType.LABEL, 12f, WidgetType.CAPTION)
    private const val DetailMaxLines = 2
    private const val Rounding = 0.01f

    /** Four cells on every grid measured (about 340 dp, 320 on a five-column one). */
    const val DaysMinWidth = 300f
    const val BarsGap = 12f
    private const val BarsMinHeight = 28f
    private const val BarsMaxHeight = 112f
    private const val OutlierTimes = 2f
    private const val OutliersMax = 3

    private const val OthersMinHeight = 250f
    const val OthersGap = 12f
    private const val BesideHeroMin = 20f
    private const val SlotsMax = 5
    private const val SlotMin = 60f
    const val SlotGap = 10f
    const val SlotIcon = 18f
    const val IconGap = 6f
    const val BarHeight = 6f
    const val BarGap = 6f
    const val MarkOverhang = 2f
}
