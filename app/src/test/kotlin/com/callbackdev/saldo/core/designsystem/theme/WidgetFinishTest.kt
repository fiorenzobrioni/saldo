package com.callbackdev.saldo.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * The widget card's finishes (ADR 58): a light drawn from the card's own colour may move it
 * anywhere except under its inks' contrast, it must be seen (a first version, 30 Nov 2026,
 * could not be told from the flat card), and its turns of hue stay off yellow-olive, which goes
 * muddy when dark.
 */
class WidgetFinishTest {
    private val finishes = WidgetFinish.entries - WidgetFinish.FLAT

    /** The white inks a card colour carries (ADR 52): the ink and the quiet one. */
    private val whiteInks = listOf(Color.White, Color.White.copy(alpha = 0.75f))

    private class Ground(val name: String, val base: Color, val inks: List<Color>, val appHue: Float)

    private val colourGrounds = WidgetCardColor.entries.map { color ->
        Ground("$color", widgetCardContainer(color), whiteInks, oklchHue(BrandDarkColorScheme.primary))
    }

    private val surfaceGrounds = listOf(false, true).map { dark ->
        val scheme = if (dark) BrandDarkColorScheme else BrandLightColorScheme
        Ground(
            if (dark) "dark surface" else "light surface",
            scheme.surface,
            listOf(scheme.onSurface, scheme.onSurfaceVariant),
            oklchHue(scheme.primary),
        )
    }

    @Test
    fun `a flat card is painted as it always was`() {
        assertNull(widgetGround(WidgetFinish.FLAT, widgetCardContainer(WidgetCardColor.TEAL), whiteInks, 260f))
    }

    @Test
    fun `every ink reads on every colour a finish paints, on every ground`() {
        val cases = (colourGrounds + surfaceGrounds).flatMap { ground -> finishes.map { ground to it } }
        for ((ground, finish) in cases) {
            val painted = requireNotNull(widgetGround(finish, ground.base, ground.inks, ground.appHue))
            for ((color, ink) in painted.colors.flatMap { color -> ground.inks.map { color to it } }) {
                val ratio = contrastRatio(ink.compositeOver(color), color)
                assertTrue(ratio >= 4.5f, "$finish on ${ground.name}: $ink on $color is $ratio:1")
            }
        }
    }

    @Test
    fun `every finish reaches a colour told from the flat card, on every ground`() {
        // A first version moved a colour by 0.03 to 0.05 and could not be told from the flat card
        // on the phone (1 Dec 2026); a finish now reaches 0.06 at least, three times what an eye
        // tells apart side by side. This is the palette's reach, a colour that may stand at full
        // strength in one corner only: what the whole card shows is measured on the painted
        // bitmap (`GroundPainterTest`).
        for (ground in colourGrounds + surfaceGrounds) {
            for (finish in finishes) {
                val painted = requireNotNull(widgetGround(finish, ground.base, ground.inks, ground.appHue))
                val farthest = painted.colors.maxOf { oklabDistance(it, ground.base) }
                assertTrue(farthest >= 0.06f, "$finish on ${ground.name} moves the card by $farthest only")
            }
        }
    }

    @Test
    fun `the aurora's hues stay off yellow-olive`() {
        for (ground in colourGrounds) {
            val washes = requireNotNull(widgetGround(WidgetFinish.AURORA, ground.base, ground.inks, ground.appHue)).washes
            for (wash in washes) {
                val hue = oklchHue(wash.color)
                assertTrue(hue !in 100f..130f, "the aurora on ${ground.name} turns to $hue°")
            }
        }
    }

    @Test
    fun `the aurora turns no colour to yellow-olive, whatever its hue`() {
        // The seven are a table today; the rule is for any colour. A base that is olive itself
        // keeps its own hue in one corner, so only the others are asked.
        for (degrees in 0 until 360 step 3) {
            val base = Color.hsv(degrees.toFloat(), 0.75f, 0.42f)
            if (oklchChroma(base) < 0.05f || oklchHue(base) in 96f..134f) continue
            val washes = requireNotNull(widgetGround(WidgetFinish.AURORA, base, whiteInks, 260f)).washes
            for (wash in washes) {
                val hue = oklchHue(wash.color)
                assertTrue(hue !in 100f..130f, "the aurora on a colour at ${oklchHue(base)}° turns to $hue°")
            }
        }
    }

    @Test
    fun `the aurora lights a card colour, it never deepens it`() {
        // Depth is Glow's. On green, terracotta and ochre one corner was the card's own colour,
        // deeper: the aurora was the faintest of the three finishes on a green card, and the
        // nearest to Glow (review of 1 Dec 2026, measured on the gallery's pictures). That corner
        // is now the colour's own light, fuller than the card.
        for (ground in colourGrounds) {
            val washes = requireNotNull(widgetGround(WidgetFinish.AURORA, ground.base, ground.inks, ground.appHue)).washes
            for (wash in washes) {
                val deeper = oklchLightness(ground.base) - oklchLightness(wash.color)
                assertTrue(deeper <= 0.03f, "the aurora on ${ground.name} deepens it by $deeper")
            }
            assertTrue(
                washes.maxOf { oklchChroma(it.color) } > oklchChroma(ground.base) * 1.05f,
                "the aurora's own light on ${ground.name} is no fuller",
            )
        }
    }

    @Test
    fun `an ink the flat card carries under the bar is owed what the flat card gives it`() {
        // No dress has such a card; a wallpaper's scheme may. The inks that read are still kept,
        // and the one that does not is never made worse: a finish used to give up on all of them.
        val base = widgetCardContainer(WidgetCardColor.AZURE)
        val faint = Color.White.copy(alpha = 0.45f)
        val flat = contrastRatio(faint.compositeOver(base), base)
        assertTrue(flat < 4.5f, "the faint ink is under the bar on the flat card: $flat")
        for (finish in finishes) {
            val painted = requireNotNull(widgetGround(finish, base, whiteInks + faint, 260f))
            for (color in painted.colors) {
                val faintThere = contrastRatio(faint.compositeOver(color), color)
                assertTrue(faintThere >= flat - 0.02f, "$finish costs the faint ink: $faintThere under $flat")
                for (ink in whiteInks) {
                    val ratio = contrastRatio(ink.compositeOver(color), color)
                    assertTrue(ratio >= 4.5f, "$finish: $ink on $color is $ratio:1")
                }
            }
        }
    }

    @Test
    fun `a white pane of glass deepens toward the app's hue, never grey`() {
        // Its foot was the surface's own near-grey a tenth darker: a shadow, where Glow's deep
        // corner on the same card was already the app's colour.
        for (ground in surfaceGrounds.filter { it.base.luminance() > 0.5f }) {
            val glass = requireNotNull(widgetGround(WidgetFinish.GLASS, ground.base, ground.inks, ground.appHue)?.linear)
            val foot = glass.stops.last().second
            assertTrue(oklchChroma(foot) >= 0.02f, "the glass on ${ground.name} deepens to grey: $foot")
            assertEquals(ground.appHue, oklchHue(foot), 8f, ground.name)
        }
    }

    @Test
    fun `a white or dark surface takes the app's hue, never grey`() {
        for (ground in surfaceGrounds) {
            val first = requireNotNull(widgetGround(WidgetFinish.AURORA, ground.base, ground.inks, ground.appHue)).washes.first()
            val turn = if (ground.base.luminance() > 0.5f) 35f else 40f
            assertEquals(ground.appHue - turn, oklchHue(first.color), 6f, ground.name)
            val glow = requireNotNull(widgetGround(WidgetFinish.GLOW, ground.base, ground.inks, ground.appHue)?.linear)
            val deep = glow.stops.last().second
            assertTrue(abs(oklchHue(deep) - ground.appHue) < 8f, "the light on ${ground.name} deepens to grey: $deep")
        }
    }
}
