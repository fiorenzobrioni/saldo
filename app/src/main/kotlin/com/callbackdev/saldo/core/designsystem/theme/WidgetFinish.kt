package com.callbackdev.saldo.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How a widget card's ground is finished (PLANNING.md, ADR 58, owner, 30 Nov 2026): [FLAT],
 * the colour alone, as every card was before and every new card still is; or one of three lights
 * drawn from that colour, on any background the reader picked, each with a shape of its own so
 * that the four are told apart at a glance, on the card and in the settings' tiles (owner,
 * 1 Dec 2026, on the phone: the first Glow and Aurora "can hardly be told from the solid"):
 *
 * - [GLOW], a light in the upper-left corner, fuller in colour, over a ground that deepens away
 *   from it toward the lower right: the light of the launcher icon's ground, made a source;
 * - [GLASS], light from above and a thread of light along the top edge, a pane;
 * - [AURORA], two hues washed in from opposite corners, the liveliest.
 */
enum class WidgetFinish { FLAT, GLOW, GLASS, AURORA }

/**
 * What a finish paints over a card, in the order it is painted: the [base], then a [linear]
 * gradient (its angle read as a page reads one: 180 is top to bottom, 135 upper left to lower
 * right), then each of the [washes], then a hairline along one [edge].
 */
data class WidgetGround(
    val base: Color,
    val linear: Linear? = null,
    val washes: List<Wash> = emptyList(),
    val edge: Edge? = null,
) {
    data class Linear(val angleDegrees: Float, val stops: List<Pair<Float, Color>>)

    /**
     * A colour washed in from a [corner]: an ellipse centred on it, [width] and [height] times the
     * card's, its [color] at each stop's alpha from the corner (0) to the ellipse's edge (1).
     */
    data class Wash(
        val color: Color,
        val corner: Corner,
        val width: Float,
        val height: Float,
        val alphas: List<Pair<Float, Float>>,
    )

    enum class Corner { TOP_START, BOTTOM_END }

    /** A hairline along the top edge (light, on a dark ground) or the bottom one (dark, on a light ground). */
    data class Edge(val color: Color, val top: Boolean)

    /** Every colour the ground is painted in: what the inks must read on, everywhere. */
    val colors: List<Color>
        get() = listOf(base) + linear?.stops.orEmpty().map { it.second } + washes.map { it.color }
}

/**
 * [finish] over [base], the card's ground at full strength, for text set in [inks] as they are
 * drawn (alpha included); null for [WidgetFinish.FLAT], whose card is painted as it always was.
 *
 * Every colour painted keeps every ink at [MIN_INK_CONTRAST] or more: a shade that would go past
 * it is brought back to the last lightness that keeps it. That binds the light side of a finish
 * on a dark card (white on the seven colours has 1 to 6 points of OKLCH lightness to give), so a
 * finish is seen by other means: the dark side, which costs a light ink nothing, and colour, a
 * light made fuller rather than paler, hues turned far enough to read as two. An ink the flat
 * card itself carries under the bar is owed what the flat card gives it, no less. [inks] are the
 * inks of the card at full solidity, whatever its opacity, so that a finish is one picture that
 * only thins as the card does; an empty list binds nothing.
 *
 * Shades move in OKLCH, where a step of lightness looks the same size on every hue, and come back
 * into sRGB by losing chroma, never by changing hue. The light and dark surfaces have almost no
 * hue of their own, so their tints take [appHue], the app's own colour (an OKLCH hue, see
 * [oklchHue]): a white card deepening to grey reads as a shadow, to the app's blue as light.
 */
fun widgetGround(finish: WidgetFinish, base: Color, inks: List<Color>, appHue: Float): WidgetGround? {
    val shades = Shades(base, inks)
    return when (finish) {
        WidgetFinish.FLAT -> null
        WidgetFinish.GLOW -> glow(base, shades, appHue)
        WidgetFinish.GLASS -> glass(base, shades, appHue)
        WidgetFinish.AURORA -> aurora(base, shades, appHue)
    }
}

/** The source: full colour where the card is lit; the ground falls away from it. */
private fun glow(base: Color, shades: Shades, appHue: Float): WidgetGround {
    val (lit, near, far) = when {
        shades.neutral && shades.lightGround -> Triple(
            shades.at(0.03, appHue, 0.0),
            shades.at(-0.05, appHue, 0.03),
            shades.at(-0.13, appHue, 0.05),
        )

        shades.neutral -> Triple(
            shades.at(0.13, appHue, 0.07),
            shades.at(0.0, appHue, 0.03),
            shades.at(-0.08, appHue, 0.02),
        )

        // A warm colour darkened in place goes brown: it turns toward red as it deepens.
        else -> Triple(
            shades.moved(0.12, chromaTimes = 1.55),
            shades.moved(-0.03, chromaTimes = 1.15),
            shades.moved(-0.13, if (shades.hue in WARM_HUES) -12.0 else 0.0),
        )
    }
    return WidgetGround(
        base,
        linear = WidgetGround.Linear(135f, listOf(0f to near, 1f to far)),
        washes = listOf(
            WidgetGround.Wash(
                lit,
                WidgetGround.Corner.TOP_START,
                1.2f,
                1.7f,
                falloff(reach = 0.7f),
            ),
        ),
    )
}

/** Light from above, and a thread along the edge the light reaches. */
private fun glass(base: Color, shades: Shades, appHue: Float): WidgetGround = WidgetGround(
    base,
    // One curve from the head to the foot. Until 22 Dec 2026 it was four stops joined by straight
    // runs, the second paler in chroma than the ones around it: a greyish stripe a third of the
    // way down, and an edge the eye draws wherever a slope turns (owner, on the phone: "I see
    // bands"; ADR 60).
    linear = WidgetGround.Linear(
        180f,
        smoothRun(
            from = shades.moved(0.09, chromaTimes = GLASS_CHROMA),
            // A white pane's foot takes the app's hue, as Glow's deep corner does: left to its
            // own grey it reads as a shadow under the card, not as glass.
            to = if (shades.neutral && shades.lightGround) {
                shades.at(-0.1, appHue, GLASS_FOOT_TINT)
            } else {
                shades.moved(-0.12, chromaTimes = GLASS_CHROMA)
            },
        ),
    ),
    edge = when {
        !shades.neutral -> WidgetGround.Edge(Color.White.copy(alpha = 0.26f), top = true)

        // On a white card a light thread at the top would not show: a dark one at the foot.
        shades.lightGround -> WidgetGround.Edge(Color.Black.copy(alpha = 0.08f), top = false)

        else -> WidgetGround.Edge(Color.White.copy(alpha = 0.14f), top = true)
    },
)

/** Two hues washed in from opposite corners. */
private fun aurora(base: Color, shades: Shades, appHue: Float): WidgetGround {
    val (topStart, bottomEnd) = when {
        shades.neutral && shades.lightGround ->
            shades.at(-0.04, appHue - 35, 0.09) to shades.at(-0.06, appHue + 45, 0.09)

        shades.neutral -> shades.at(0.08, appHue - 40, 0.10) to shades.at(0.05, appHue + 45, 0.11)

        shades.hue in TURNS_TOWARD_OLIVE -> {
            // From red to green, a turn either way could land on yellow-olive, which goes
            // muddy when dark, and two turns away from it would leave the colour behind (a
            // green card all teal, a terracotta one all rose). So one corner turns, away from
            // olive (a green's as far as a sea blue) or, where a red has room before it, toward
            // amber; and the other is the card's own colour as a light, fuller and as light as
            // the inks allow: Glow's source, in the opposite corner. Never deeper: depth is
            // Glow's, and an aurora that deepened was Glow with a tint.
            val turn = when {
                shades.hue <= EMBER -> 24.0
                shades.hue < OLIVE -> -42.0
                else -> 52.0
            }
            // A terracotta's own light leans to red, so that amber and it read as two.
            val own = if (shades.hue <= EMBER) -8.0 else 0.0
            shades.moved(0.04, turn, 1.5) to shades.moved(0.12, own, 1.55)
        }

        else -> shades.moved(0.04, -45.0, 1.45) to shades.moved(-0.02, 50.0, 1.45)
    }
    val alphas = falloff(reach = 1f)
    return WidgetGround(
        base,
        washes = listOf(
            WidgetGround.Wash(topStart, WidgetGround.Corner.TOP_START, 1.1f, 1.5f, alphas),
            WidgetGround.Wash(bottomEnd, WidgetGround.Corner.BOTTOM_END, 1.1f, 1.5f, alphas),
        ),
    )
}

/**
 * The stops of one unbroken run between two shades: straight in OKLab, so neither its lightness
 * nor its colour turns back on the way, and eased a little at both ends, so nothing on the card
 * starts or stops at a line.
 */
private fun smoothRun(from: Color, to: Color): List<Pair<Float, Color>> {
    val head = Oklch.of(from)
    val foot = Oklch.of(to)
    return (0..CURVE_STEPS).map { step ->
        val t = step / CURVE_STEPS.toDouble()
        val eased = (1 - RUN_EASE) * t + RUN_EASE * smoothstep(t)
        t.toFloat() to head.towards(foot, eased).toColor()
    }
}

/** A wash's strength from its corner (1) to [reach] of its ellipse (0), with no turn in between. */
private fun falloff(reach: Float): List<Pair<Float, Float>> {
    val run = (0..CURVE_STEPS).map { step ->
        val t = step / CURVE_STEPS.toDouble()
        (t * reach).toFloat() to smoothstep(1 - t).toFloat()
    }
    return if (reach < 1f) run + (1f to 0f) else run
}

private fun smoothstep(t: Double): Double = t * t * (3 - 2 * t)

/** Enough straight pieces that a curve shows no corner. */
private const val CURVE_STEPS = 16

/** How much of the pane's run is eased; the rest is straight, so no stretch of it stands still. */
private const val RUN_EASE = 0.35

/** The pane holds a little more colour than the card, from its head to its foot. */
private const val GLASS_CHROMA = 1.12

/** How far apart two colours are, in OKLab: about 0.02 is the least an eye tells apart side by side. */
fun oklabDistance(a: Color, b: Color): Float {
    val p = Oklch.of(a)
    val q = Oklch.of(b)
    val da = p.c * cos(p.h * PI / 180) - q.c * cos(q.h * PI / 180)
    val db = p.c * sin(p.h * PI / 180) - q.c * sin(q.h * PI / 180)
    return sqrt((p.l - q.l).pow(2) + da * da + db * db).toFloat()
}

/** The hue of [color] in OKLCH, in degrees from 0 to 360: the app's hue a finish lends a neutral ground. */
fun oklchHue(color: Color): Float = Oklch.of(color).h.toFloat()

/** The lightness of [color] in OKLCH, from 0 to 1: a step of it looks the same size on every hue. */
fun oklchLightness(color: Color): Float = Oklch.of(color).l.toFloat()

/** The chroma of [color] in OKLCH: how much colour it has, whatever its lightness. */
fun oklchChroma(color: Color): Float = Oklch.of(color).c.toFloat()

/**
 * 4.5:1, WCAG's bar for text, with room for the 8-bit rounding
 * and the dither of a painted gradient.
 */
const val MIN_INK_CONTRAST: Float = 4.6f

/** WCAG's contrast ratio between two opaque colours. */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}

/**
 * Below this OKLCH chroma a ground has no hue worth turning: the light and dark surfaces. The seven
 * colours start at 0.068.
 */
private const val NEUTRAL_CHROMA = 0.04

/** The chroma of the app's hue at the foot of a white pane of glass: a tint, not a colour. */
private const val GLASS_FOOT_TINT = 0.03

private val WARM_HUES = 20.0..130.0

private val TURNS_TOWARD_OLIVE = 7.0..187.0
private const val OLIVE = 97.0

/** Up to this hue a colour is a red or a terracotta, with room to turn toward amber before olive. */
private const val EMBER = 60.0

/** The shades of one ground, each kept legible for its inks. */
private class Shades(private val base: Color, private val inks: List<Color>) {
    private val lch = Oklch.of(base)
    val lightness: Double get() = lch.l
    val chroma: Double get() = lch.c
    val hue: Double get() = lch.h

    /** No hue worth turning: the light and dark surfaces. */
    val neutral: Boolean get() = lch.c < NEUTRAL_CHROMA
    val lightGround: Boolean get() = lch.l > 0.5

    // What each ink is owed: the bar, or what the flat card gives it where that is already less
    // (no dress has such a card; a wallpaper's scheme may). A finish never costs an ink more.
    private val owed = inks.map { min(MIN_INK_CONTRAST, contrastRatio(it.compositeOver(base), base)) }
    private val lightInks = inks.isNotEmpty() && inks.first().compositeOver(base).luminance() > base.luminance()

    fun moved(dL: Double, dH: Double = 0.0, chromaTimes: Double = 1.0): Color = at(dL, hue + dH, chroma * chromaTimes)

    fun at(dL: Double, h: Number, c: Number): Color {
        val hue = h.toDouble()
        val chroma = c.toDouble()
        val target = (lch.l + dL).coerceIn(0.0, 1.0)
        val wanted = Oklch(target, chroma, hue).toColor()
        if (legible(wanted)) return wanted
        // The nearest lightness that keeps every ink, between the target and the far end where
        // they read for sure (black under light inks, white under dark ones).
        var good = if (lightInks) 0.0 else 1.0
        // Inks on both sides of the ground leave no such end: the flat colour, which owes nothing.
        if (!legible(Oklch(good, chroma, hue).toColor())) return base
        var bad = target
        repeat(SEARCH_STEPS) {
            val mid = (good + bad) / 2
            if (legible(Oklch(mid, chroma, hue).toColor())) good = mid else bad = mid
        }
        return Oklch(good, chroma, hue).toColor()
    }

    private fun legible(ground: Color): Boolean =
        inks.indices.all { contrastRatio(inks[it].compositeOver(ground), ground) >= owed[it] }
}

private const val SEARCH_STEPS = 24

/** A colour in OKLCH (Björn Ottosson, 2020): lightness 0 to 1, chroma, hue in degrees. */
private data class Oklch(val l: Double, val c: Double, val h: Double) {
    /** Back to sRGB at this lightness and hue, chroma lowered until the colour exists there. */
    fun toColor(): Color {
        var rgb = linear(c)
        if (!inGamut(rgb)) {
            var lo = 0.0
            var hi = c
            repeat(SEARCH_STEPS) {
                val mid = (lo + hi) / 2
                if (inGamut(linear(mid))) lo = mid else hi = mid
            }
            rgb = linear(lo)
        }
        return Color(encode(rgb[0]), encode(rgb[1]), encode(rgb[2]))
    }

    /** The colour [t] of the way to [other], along a straight line in OKLab. */
    fun towards(other: Oklch, t: Double): Oklch {
        val a = c * cos(h * PI / 180) * (1 - t) + other.c * cos(other.h * PI / 180) * t
        val b = c * sin(h * PI / 180) * (1 - t) + other.c * sin(other.h * PI / 180) * t
        return Oklch(l * (1 - t) + other.l * t, sqrt(a * a + b * b), (atan2(b, a) * 180 / PI + 360) % 360)
    }

    private fun linear(chroma: Double): DoubleArray {
        val a = chroma * cos(h * PI / 180)
        val b = chroma * sin(h * PI / 180)
        val long = (l + 0.3963377774 * a + 0.2158037573 * b).pow(3)
        val medium = (l - 0.1055613458 * a - 0.0638541728 * b).pow(3)
        val short = (l - 0.0894841775 * a - 1.2914855480 * b).pow(3)
        return doubleArrayOf(
            4.0767416621 * long - 3.3077115913 * medium + 0.2309699292 * short,
            -1.2684380046 * long + 2.6097574011 * medium - 0.3413193965 * short,
            -0.0041960863 * long - 0.7034186147 * medium + 1.7076147010 * short,
        )
    }

    companion object {
        fun of(color: Color): Oklch {
            val r = decode(color.red)
            val g = decode(color.green)
            val b = decode(color.blue)
            val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
            val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
            val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
            val okL = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
            val okA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
            val okB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
            val hue = (atan2(okB, okA) * 180 / PI + 360) % 360
            return Oklch(okL, sqrt(okA * okA + okB * okB), hue)
        }

        private const val GAMUT_SLACK = 1e-6

        private fun inGamut(rgb: DoubleArray): Boolean = rgb.all { it in -GAMUT_SLACK..1 + GAMUT_SLACK }

        private fun decode(v: Float): Double = if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)

        private fun encode(v: Double): Float {
            val x = v.coerceIn(0.0, 1.0)
            return (if (x <= 0.0031308) 12.92 * x else 1.055 * x.pow(1 / 2.4) - 0.055).toFloat()
        }
    }
}
