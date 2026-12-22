package com.callbackdev.saldo.feature.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.callbackdev.saldo.core.designsystem.theme.BrandDarkColorScheme
import com.callbackdev.saldo.core.designsystem.theme.BrandLightColorScheme
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.moneyColors
import com.callbackdev.saldo.core.designsystem.theme.widgetCardContainer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The palette is where the widget's colours stop being Compose and become the
 * day/night int pairs `RemoteViews.setColorInt` takes. What matters is that the
 * pair is a pair only where it should be: the phone's card has two real
 * branches, every card the user named arrives as the same value twice, or the
 * launcher's night mode would undo the choice.
 */
class WidgetPaletteTest {

    private val dress = WidgetDress(
        lightScheme = BrandLightColorScheme,
        darkScheme = BrandDarkColorScheme,
        lightMoney = moneyColors(BrandLightColorScheme, darkTheme = false),
        darkMoney = moneyColors(BrandDarkColorScheme, darkTheme = true),
    )

    private fun palette(background: WidgetBackground, pct: Int = 100, bright: Boolean = false) =
        widgetPalette(dress, background, WidgetCardColor.BLUE, pct, wallpaperCarriesDarkInk = bright)

    @Test
    fun `the phone's card hands the launcher two real branches`() {
        val system = palette(WidgetBackground.SYSTEM)
        assertEquals(BrandLightColorScheme.surface.toArgb(), system.background.light)
        assertEquals(BrandDarkColorScheme.surface.toArgb(), system.background.dark)
        assertNotEquals(system.ink.light, system.ink.dark)
    }

    @Test
    fun `a named card is the same on both branches`() {
        listOf(WidgetBackground.LIGHT, WidgetBackground.DARK, WidgetBackground.COLOR).forEach { background ->
            val named = palette(background)
            assertEquals(named.background.light, named.background.dark, "$background ground")
            assertEquals(named.ink.light, named.ink.dark, "$background ink")
            assertEquals(named.over.light, named.over.dark, "$background over")
        }
    }

    @Test
    fun `a colour card writes in white, and means things in the dark theme's colours`() {
        val blue = palette(WidgetBackground.COLOR)
        val card = widgetCardContainer(WidgetCardColor.BLUE).toArgb()
        assertEquals(card, blue.background.light)
        assertEquals(Color.White.toArgb(), blue.ink.light)
        assertEquals(Color.White.toArgb(), blue.accent.light)
        assertEquals(BrandDarkColorScheme.error.toArgb(), blue.over.light)
        assertEquals(moneyColors(BrandDarkColorScheme, darkTheme = true).warning.toArgb(), blue.attention.light)
    }

    @Test
    fun `the opacity becomes the card's image alpha, never the ink's`() {
        assertEquals(255, palette(WidgetBackground.COLOR, 100).backgroundAlpha)
        assertEquals(0, palette(WidgetBackground.COLOR, 0).backgroundAlpha)
        val half = palette(WidgetBackground.COLOR, 50)
        assertEquals(128, half.backgroundAlpha)
        assertEquals(0xFF, half.ink.light ushr 24)
    }

    @Test
    fun `a see-through colour card over a bright wallpaper writes in dark ink`() {
        val clear = palette(WidgetBackground.COLOR, pct = 20, bright = true)
        assertEquals(BrandLightColorScheme.onSurface.toArgb(), clear.ink.light)
        assertEquals(BrandLightColorScheme.onSurface.toArgb(), clear.ink.dark)
    }

    /** A ring is a graphic, 3:1; the word that says a budget is over is text, 4.5:1. */
    @Test
    fun `what a ring is filled with reads on every ground`() {
        val colours = WidgetCardColor.entries.map { it to WidgetBackground.COLOR }
        val surfaces = listOf(WidgetBackground.LIGHT, WidgetBackground.DARK).map { WidgetCardColor.TEAL to it }
        (colours + surfaces).forEach { (color, background) ->
            val palette = widgetPalette(dress, background, color, 100, false)
            val ground = palette.background.light
            assertTrue(contrast(palette.accent.light, ground) >= 3.0, "accent on $color $background")
            assertTrue(contrast(palette.attention.light, ground) >= 3.0, "attention on $color $background")
            assertTrue(contrast(palette.over.light, ground) >= 4.5, "over on $color $background")
        }
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((argb ushr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
