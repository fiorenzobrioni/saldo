package com.callbackdev.saldo.feature.widget

import androidx.annotation.ColorInt
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.callbackdev.saldo.core.designsystem.theme.MoneyColors
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.widgetGround
import com.callbackdev.saldo.core.designsystem.theme.oklchHue
import com.callbackdev.saldo.core.designsystem.theme.WidgetGround
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import com.callbackdev.saldo.core.designsystem.theme.widgetCardContainer
import kotlin.math.roundToInt

/**
 * One colour as the two branches the launcher chooses between.
 *
 * `RemoteViews.setColorInt` takes a day value and a night value and lets the
 * host resolve which one applies, on its own, whenever the system theme flips.
 * That is the whole reason the palette is a pair rather than a resolved colour:
 * a widget is drawn in the launcher's process, and a single resolved value
 * would freeze it in whichever theme the app happened to render it under until
 * the next data change came along.
 *
 * Only the phone's card ([WidgetBackground.SYSTEM]) has two real branches; every
 * other ground is the same on both, so the launcher can flip all it likes and
 * the user's choice wins.
 */
internal data class WidgetColor(@ColorInt val light: Int, @ColorInt val dark: Int) {
    companion object {
        /** The same colour on both branches. */
        fun of(@ColorInt value: Int) = WidgetColor(value, value)
    }
}

/**
 * One theme as a widget needs it: both schemes and both sets of money colours at
 * once. A widget cannot ask the theme which mode it is in (the launcher draws
 * it, on a ground the app does not control), so every colour is resolved here
 * against the ground it really has.
 */
data class WidgetDress(
    val lightScheme: ColorScheme,
    val darkScheme: ColorScheme,
    val lightMoney: MoneyColors,
    val darkMoney: MoneyColors,
) {
    fun scheme(dark: Boolean): ColorScheme = if (dark) darkScheme else lightScheme

    fun money(dark: Boolean): MoneyColors = if (dark) darkMoney else lightMoney

    /** The card's ground at full strength, on the branch [night]: what the opacity thins. */
    fun ground(background: WidgetBackground, cardColor: WidgetCardColor, night: Boolean): Color =
        when (background) {
            WidgetBackground.LIGHT -> lightScheme.surface
            WidgetBackground.DARK -> darkScheme.surface
            WidgetBackground.SYSTEM -> scheme(night).surface
            WidgetBackground.COLOR -> widgetCardContainer(cardColor)
        }
}

/**
 * Every colour a render needs, as ARGB ints: `RemoteViews` knows nothing of
 * Compose `Color`.
 *
 * The card carries its colour opaque and its strength apart ([backgroundAlpha]),
 * because the only tint a `RemoteViews` can put on a shape is `setColorFilter`,
 * which an `ImageView` runs in `SRC_ATOP`: handed a translucent colour it
 * composites over the white *shape* it tints, not over what is behind the
 * widget, and comes out a chalky pastel. An opaque tint with the `ImageView`'s
 * own image alpha composites over the wallpaper, which is what makes a
 * see-through card possible at all.
 */
internal data class WidgetPalette(
    val background: WidgetColor,
    /** The card's solidity, 0 to 255: the user's opacity. */
    val backgroundAlpha: Int,
    /** The strong ink, and the quiet one. */
    val ink: WidgetColor,
    val quietInk: WidgetColor,
    /** What a ring or a bar is filled with. */
    val accent: WidgetColor,
    /** The same where the spending runs ahead: of the days, or of the usual month. */
    val attention: WidgetColor,
    /** Past the limit; never alone, always beside a word that says so. */
    val over: WidgetColor,
    /** What is not filled yet. */
    val track: WidgetColor,
    /**
     * The ground with the reader's finish on each branch (ADR 58), painted as images in place of
     * the tinted shape; null for a flat card, painted as it always was.
     */
    val finished: FinishedGrounds? = null,
)

/**
 * Builds the render palette from the dress and the look: [widgetInk]'s answer,
 * dressed in the colours it names, once per branch. Pure: the wallpaper's hint
 * is read by the caller, and only when [inkAsksWallpaper] says it matters.
 */
internal fun widgetPalette(
    dress: WidgetDress,
    background: WidgetBackground,
    cardColor: WidgetCardColor,
    opacityPct: Int,
    wallpaperCarriesDarkInk: Boolean,
    finish: WidgetFinish = WidgetFinish.FLAT,
): WidgetPalette {
    val day = side(dress, background, cardColor, opacityPct, night = false, wallpaperCarriesDarkInk)
    val night = side(dress, background, cardColor, opacityPct, night = true, wallpaperCarriesDarkInk)
    // The ground's finish is computed for the two inks it carries when it is solid, at any
    // opacity: a see-through card may write in others (the wallpaper's say), which no ground can
    // answer for, and a finish computed for them changed its colours as the opacity crossed
    // [InkTrustFloorPct], under the reader's finger and unlike its tile in the settings. So a
    // finish is one picture, and the opacity only thins it. At no opacity there is no ground left
    // to finish: its images would be bitmaps of nothing, sent at every repaint.
    fun finished(night: Boolean): WidgetGround? {
        if (opacityPct <= 0) return null
        val solid = side(dress, background, cardColor, FullOpacity, night, wallpaperCarriesDarkInk = false)
        return widgetGround(
            finish,
            Color(solid.ground),
            listOf(Color(solid.ink), Color(solid.quietInk)),
            oklchHue(dress.scheme(solid.darkGround).primary),
        )
    }
    fun pair(pick: (Side) -> Int) = WidgetColor(pick(day), pick(night))
    return WidgetPalette(
        background = pair(Side::ground),
        backgroundAlpha = (opacityPct.coerceIn(0, FullOpacity) * MaxChannel / FullOpacity.toFloat()).roundToInt(),
        ink = pair(Side::ink),
        quietInk = pair(Side::quietInk),
        accent = pair(Side::accent),
        attention = pair(Side::attention),
        over = pair(Side::over),
        track = pair { side -> (side.ink and RgbMask) or (TrackAlpha shl AlphaShift) },
        finished = finished(night = false)?.let { lit ->
            FinishedGrounds(day = lit, night = checkNotNull(finished(night = true)))
        },
    )
}

/** A finished ground on each branch, the launcher picking the one for its theme. */
internal data class FinishedGrounds(val day: WidgetGround, val night: WidgetGround)

/** One branch of the palette, resolved against the ground it really has. */
private data class Side(
    val ground: Int,
    val ink: Int,
    val quietInk: Int,
    val accent: Int,
    val attention: Int,
    val over: Int,
    val darkGround: Boolean,
)

@Suppress("LongParameterList")
private fun side(
    dress: WidgetDress,
    background: WidgetBackground,
    cardColor: WidgetCardColor,
    opacityPct: Int,
    night: Boolean,
    wallpaperCarriesDarkInk: Boolean,
): Side {
    val ground = dress.ground(background, cardColor, night).toArgb()
    val ink = widgetInk(background, opacityPct, night, wallpaperCarriesDarkInk)
    val dark = ink.darkGround
    val scheme = dress.scheme(dark)
    // White on every card colour (ADR 52), the accent included; the colours that mean something
    // are the dark theme's, the set made to read on a dark ground.
    val overColor = ink == WidgetInk.OVER_COLOR
    return Side(
        ground = ground,
        ink = if (overColor) White else scheme.onSurface.toArgb(),
        quietInk = if (overColor) QuietWhite else scheme.onSurfaceVariant.toArgb(),
        accent = if (overColor) White else scheme.primary.toArgb(),
        attention = dress.money(dark).warning.toArgb(),
        over = scheme.error.toArgb(),
        darkGround = dark,
    )
}

private const val White: Int = -0x1 // 0xFFFFFFFF

/** The quiet ink over a card colour: white at 75%. */
private const val QuietWhite: Int = -0x40000001 // 0xBFFFFFFF

/** The track: the strong ink at a quarter, present but under the arc. */
private const val TrackAlpha = 0x40
private const val RgbMask = 0x00FFFFFF
private const val MaxChannel = 0xFF
private const val AlphaShift = 24
