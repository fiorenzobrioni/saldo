package com.callbackdev.saldo.feature.widget

import kotlin.math.floor

/*
 * The arithmetic of «In words» (ADR 61): no drawing on the card, its hierarchy built out of type
 * in four ranks, each differing by weight and ink, and by size where the scale has a step:
 *
 * | rank | what | size | weight | ink |
 * |---|---|---|---|---|
 * | 1 | the figure | what the grant holds | bold | strong |
 * | 2 | the sentence, a charge's name and amount | body | medium, regular | strong |
 * | 3 | what the figure is, a charge's day | body | regular | quiet |
 *
 * Pure, as RingFit.kt is: a test pins every form at the reference grants.
 */

/** The forms of «In words». */
internal enum class WordsForm {
    /** One row too narrow for two columns: what the figure is, over the figure. */
    LINE,

    /** One row: the same at the leading side, the sentence and the next charge at the far edge. */
    ROW,

    /** Two rows and up: the figure at the bottom, as large as the card holds. */
    STACK,

    /** Two rows and up, three cells wide: the figure on top, the charges ahead in a table under it. */
    TABLE,
}

/**
 * What the card is asked to hold.
 *
 * @property eyebrowEms what the figure is, fullest first, in ems of the regular face.
 * @property sentenceEms the sentence, fullest first, on one line, in ems of the medium face.
 * @property sentenceTwoLineEms the same over two lines: the wider of the two.
 * @property factEm the next charge in a few words, on one line, in ems of the regular face; 0 for none.
 * @property factTwoLineEm the same over two lines.
 * @property charges how many charges ahead a table could list; none where the reader hides them.
 */
internal data class WordsSpec(
    val width: Float,
    val height: Float,
    val fontScale: Float,
    val heroEm: Float,
    val eyebrowEms: List<Float> = emptyList(),
    val sentenceEms: List<Float> = emptyList(),
    val sentenceTwoLineEms: List<Float> = sentenceEms,
    val factEm: Float = 0f,
    val factTwoLineEm: Float = factEm,
    val charges: Int = 0,
)

/** The plan: which of the caller's lines, at which size, over how many lines; -1 for none. */
internal data class WordsPlan(
    val form: WordsForm,
    val heroSp: Float,
    val eyebrow: Int = -1,
    val eyebrowSp: Float = WidgetType.BODY,
    val sentence: Int = -1,
    val sentenceLines: Int = 0,
    val factLines: Int = 0,
    /** The room the far edge's column takes: a [WordsForm.ROW], or a table's sentence beside the figure. */
    val farWidth: Float = 0f,
    val rows: Int = 0,
)

internal object WordsFit {

    fun form(width: Float, height: Float, charges: Int): WordsForm = when {
        height < RingFit.TallMinHeight -> if (width >= RowMinWidth) WordsForm.ROW else WordsForm.LINE
        width >= RingFit.WideMin && charges > 0 -> WordsForm.TABLE
        else -> WordsForm.STACK
    }

    fun plan(spec: WordsSpec): WordsPlan = when (form(spec.width, spec.height, spec.charges)) {
        WordsForm.LINE -> line(spec)
        WordsForm.ROW -> row(spec) ?: line(spec)
        WordsForm.STACK -> stack(spec)
        WordsForm.TABLE -> table(spec) ?: stack(spec)
    }

    private fun eyebrow(spec: WordsSpec, width: Float): Pair<Int, Float> {
        for (sp in EyebrowSizes) {
            val fits = spec.eyebrowEms.indexOfFirst { widthOf(it, sp, spec.fontScale) <= width }
            if (fits >= 0) return fits to sp
        }
        return -1 to EyebrowSizes.first()
    }

    private fun inner(spec: WordsSpec): Float = spec.width - RingFit.Padding * 2

    private fun hero(spec: WordsSpec, room: Float, width: Float, most: Float): Float = quarterPoint(
        minOf(sizeForLine(room, spec.fontScale), spThatFits(width, spec.heroEm, spec.fontScale), most),
    )

    private fun line(spec: WordsSpec): WordsPlan {
        val room = spec.height - RingFit.PaddingSnug * 2
        val (eyebrow, eyebrowSp) = eyebrow(spec, inner(spec))
        val top = if (eyebrow >= 0) lineHeight(eyebrowSp, spec.fontScale) else 0f
        return WordsPlan(
            form = WordsForm.LINE,
            heroSp = hero(spec, room - top, inner(spec), RowHeroMax),
            eyebrow = eyebrow,
            eyebrowSp = eyebrowSp,
        )
    }

    /** The far edge: the sentence, then the next charge, each whole; null where neither fits. */
    private class Column(val sentence: Int, val sentenceLines: Int, val factLines: Int, val width: Float)

    /**
     * The sentence, then the next charge where [fact], each whole, in [height]. [narrow]: a sentence
     * wider than [SentenceOneLine] takes two lines where it may, and leaves the room to the figure.
     */
    private fun column(
        spec: WordsSpec,
        width: Float,
        height: Float,
        fact: Boolean,
        narrow: Boolean = false,
    ): Column? {
        val scale = spec.fontScale
        val body = lineHeight(WidgetType.BODY, scale)
        val most = (height / body).toInt()
        fun lines(em: Float, twoLineEm: Float, room: Int, split: Boolean): Int {
            val wide = split && room >= 2 && widthOf(em, WidgetType.BODY, scale) > SentenceOneLine
            val count = linesFor(if (wide) Float.MAX_VALUE else em, twoLineEm, width, scale)
            return if (count <= room) count else 0
        }
        val sentences = spec.sentenceEms.indices.map {
            lines(spec.sentenceEms[it], spec.sentenceTwoLineEms[it], most, narrow)
        }
        val sentence = sentences.indexOfFirst { it > 0 }
        val sentenceLines = sentences.getOrElse(sentence) { 0 }
        val factLines = if (fact && spec.factEm > 0f) {
            lines(spec.factEm, spec.factTwoLineEm, most - sentenceLines, split = false)
        } else {
            0
        }
        if (sentenceLines + factLines == 0) return null
        val used = listOf(
            when (sentenceLines) {
                0 -> 0f
                1 -> spec.sentenceEms[sentence]
                else -> spec.sentenceTwoLineEms[sentence]
            },
            when (factLines) {
                0 -> 0f
                1 -> spec.factEm
                else -> spec.factTwoLineEm
            },
        ).max()
        return Column(sentence, sentenceLines, factLines, widthOf(used, WidgetType.BODY, scale))
    }

    private fun linesFor(em: Float, twoLineEm: Float, width: Float, scale: Float): Int = when {
        widthOf(em, WidgetType.BODY, scale) <= width -> 1
        widthOf(twoLineEm, WidgetType.BODY, scale) <= width -> 2
        else -> 0
    }

    /** One row: the leading column takes what its two lines measure, the far one what is left. */
    private fun row(spec: WordsSpec): WordsPlan? {
        val scale = spec.fontScale
        val room = spec.height - RingFit.PaddingSnug * 2
        val lead = inner(spec) - ColumnGap - SentenceColumnMin
        val (eyebrow, eyebrowSp) = eyebrow(spec, lead)
        val top = if (eyebrow >= 0) lineHeight(eyebrowSp, scale) else 0f
        val heroSp = hero(spec, room - top, lead, RowHeroMax)
        val leading = maxOf(
            widthOf(spec.heroEm, heroSp, scale),
            spec.eyebrowEms.getOrNull(eyebrow)?.let { widthOf(it, eyebrowSp, scale) } ?: 0f,
        )
        val far = column(spec, inner(spec) - ColumnGap - leading, room, fact = true) ?: return null
        return WordsPlan(
            form = WordsForm.ROW,
            heroSp = heroSp,
            eyebrow = eyebrow,
            eyebrowSp = eyebrowSp,
            sentence = far.sentence,
            sentenceLines = far.sentenceLines,
            factLines = far.factLines,
            farWidth = far.width,
        )
    }

    /** Tall: the lines first, then the figure takes all the height that is left, up to its most. */
    private fun stack(spec: WordsSpec): WordsPlan {
        val scale = spec.fontScale
        val width = inner(spec)
        val (eyebrow, eyebrowSp) = eyebrow(spec, width)
        val top = if (eyebrow >= 0) lineHeight(eyebrowSp, scale) else 0f
        val room = spec.height - RingFit.Padding * 2 - top
        val lines = column(spec, width, room - lineHeight(WidgetType.HERO, scale), fact = true)
        val used = lineHeight(WidgetType.BODY, scale) * ((lines?.sentenceLines ?: 0) + (lines?.factLines ?: 0))
        return WordsPlan(
            form = WordsForm.STACK,
            heroSp = hero(spec, room - used, width, TallHeroMax),
            eyebrow = eyebrow,
            eyebrowSp = eyebrowSp,
            sentence = lines?.sentence ?: -1,
            sentenceLines = lines?.sentenceLines ?: 0,
            factLines = lines?.factLines ?: 0,
        )
    }

    /**
     * Tall and wide: the figure at the hero's size with the sentence beside it (four cells) or under
     * it (three); the charges at the foot, as many as fit; and what they leave grows the figure.
     */
    private fun table(spec: WordsSpec): WordsPlan? {
        val scale = spec.fontScale
        val width = inner(spec)
        val body = lineHeight(WidgetType.BODY, scale)
        val (eyebrow, eyebrowSp) = eyebrow(spec, width)
        val top = if (eyebrow >= 0) lineHeight(eyebrowSp, scale) else 0f
        val heroLine = lineHeight(WidgetType.HERO, scale)
        val heroWidth = widthOf(spec.heroEm, WidgetType.HERO, scale)
        val beside = if (spec.width >= RingFit.DaysMinWidth) {
            column(spec, width - ColumnGap - heroWidth, heroLine, fact = false, narrow = true)
        } else {
            null
        }
        val under = if (beside == null) column(spec, width, body, fact = false) else null
        val used = top + heroLine + if (under != null) body else 0f
        val left = spec.height - RingFit.Padding * 2 - used - TableGap
        val rows = minOf(floor(left / body).toInt(), spec.charges, RowsMax)
        if (rows < 1) return null
        val sentence = beside ?: under
        val grown = hero(
            spec,
            heroLine + left - rows * body,
            width - if (beside != null) ColumnGap + beside.width else 0f,
            TallHeroMax,
        )
        return WordsPlan(
            form = WordsForm.TABLE,
            heroSp = grown,
            eyebrow = eyebrow,
            eyebrowSp = eyebrowSp,
            sentence = sentence?.sentence ?: -1,
            sentenceLines = sentence?.sentenceLines ?: 0,
            farWidth = beside?.width ?: 0f,
            rows = rows,
        )
    }

    /** Where a row has a leading column and a sentence's at their least. */
    private const val RowMinWidth = 240f
    private const val SentenceColumnMin = 84f
    private const val SentenceOneLine = 120f
    const val ColumnGap = 12f

    /** The most the figure grows on one row, and on a tall card, where it is the page's title. */
    private const val RowHeroMax = 40f
    private const val TallHeroMax = 56f
    private val EyebrowSizes = listOf(WidgetType.BODY, WidgetType.LABEL)

    /** The air kept over the table, and the most charges it lists. */
    const val TableGap = 10f
    const val RowsMax = 6
}
