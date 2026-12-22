package com.callbackdev.saldo.feature.widget

import android.content.Context
import android.graphics.Paint
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.TextAppearanceSpan
import androidx.annotation.StyleRes
import com.callbackdev.saldo.R

/**
 * The three weights a card sets text in, each with the appearance its layouts name
 * (`text_faces.xml`): the weight, in the phone's own family. A maker's face can come out a tenth
 * wider than the plain sans-serif, and a figure measured in the wrong one is a figure cut.
 */
internal enum class TextWeight(@StyleRes val appearance: Int) {
    REGULAR(R.style.WidgetTextFace_Regular),
    MEDIUM(R.style.WidgetTextFace_Medium),
    BOLD(R.style.WidgetTextFace_Bold),
}

/**
 * Measures a card's words the way the launcher will lay them out. A `RemoteViews` has no measuring
 * pass of its own: what the host cuts is cut without a word, so every form is chosen on these
 * numbers, each line counted [FaceMargin] wider than it measures, for a launcher that sets it a
 * little wider. `WidgetFitTest` draws every form 5% wider and finds nothing cut.
 */
internal class CardMeasure(private val context: Context) {
    val fontScale: Float = context.resources.configuration.fontScale
    val density: Float = context.resources.displayMetrics.density
    private val paints = TextWeight.entries.associateWith { paint(it, ProbePx) }

    /** A paint in the face the launcher draws [weight] in, at [sizePx]. */
    fun paint(weight: TextWeight, sizePx: Float): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        TextAppearanceSpan(context, weight.appearance).updateMeasureState(this)
        textSize = sizePx
    }

    /** The width of [text] in ems at [weight], whatever the density and the reader's text size. */
    fun em(text: String, weight: TextWeight): Float =
        paints.getValue(weight).measureText(text) * FaceMargin / ProbePx

    /** The width of [text] over two lines, in ems: the narrowest of its splits at a space. */
    fun twoLineEm(text: String, weight: TextWeight): Float {
        val spaces = text.indices.filter { text[it] == ' ' }
        if (spaces.isEmpty()) return em(text, weight)
        return spaces.minOf { at -> maxOf(em(text.substring(0, at), weight), em(text.substring(at + 1), weight)) }
    }

    /** The width of [text] in ems over one line, two, and a word to a line. */
    fun ems(text: String, weight: TextWeight): List<Float> {
        val words = text.split(' ')
        val all = listOf(em(text, weight), twoLineEm(text, weight), words.maxOf { em(it, weight) })
        return all.take(words.size.coerceAtMost(all.size))
    }

    /** How many lines [text] takes across [widthDp] at [sp], broken as a `TextView` breaks it. */
    fun lines(
        text: String,
        widthDp: Float,
        weight: TextWeight = TextWeight.REGULAR,
        sp: Float = WidgetType.BODY,
    ): Int {
        if (text.isEmpty()) return 0
        val width = (widthDp * density / FaceMargin).toInt()
        if (width <= 0) return Int.MAX_VALUE
        val paint = paint(weight, sp * fontScale * density)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setIncludePad(true)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()
            .lineCount
    }

    private companion object {
        const val FaceMargin = 1.06f
        const val ProbePx = 100f
    }
}
