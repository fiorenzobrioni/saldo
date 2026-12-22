@file:Suppress("MagicNumber") // A palette is literal color values by nature.

package com.callbackdev.saldo.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Saldo's own Material 3 palette, used by default so the app has a recognizable
 * identity independent of the wallpaper (dynamic color remains an opt-in from
 * Settings). Seeded on the app's turquoise (`#00AEB0`, Material's HCT hue 198)
 * since 22 Dec 2026, which the launcher icon wears in deeper tones: the primary and secondary families hold as
 * much colour as each tone can carry and still read (ADR 60). The deep teal
 * before it kept the same hue at less than half the chroma, and looked dull.
 * The tertiary family is deliberately a green, because [MoneyColors.income]
 * maps to tertiary and income should read green under the brand palette.
 */
internal val BrandLightColorScheme = lightColorScheme(
    primary = Color(0xFF007476),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF8AF3F5),
    onPrimaryContainer = Color(0xFF002020),
    secondary = Color(0xFF326667),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB7ECED),
    onSecondaryContainer = Color(0xFF002020),
    tertiary = Color(0xFF3E6837),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBFEFB1),
    onTertiaryContainer = Color(0xFF002201),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFAFDFC),
    onBackground = Color(0xFF191C1C),
    surface = Color(0xFFFAFDFC),
    onSurface = Color(0xFF191C1C),
    surfaceVariant = Color(0xFFDAE4E5),
    onSurfaceVariant = Color(0xFF3F4849),
    outline = Color(0xFF6F7979),
    outlineVariant = Color(0xFFBEC8C9),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2D3131),
    inverseOnSurface = Color(0xFFEFF1F1),
    inversePrimary = Color(0xFF4DDADD),
    surfaceDim = Color(0xFFDADEDD),
    surfaceBright = Color(0xFFFAFDFC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F7F6),
    surfaceContainer = Color(0xFFEEF1F1),
    surfaceContainerHigh = Color(0xFFE9EBEB),
    surfaceContainerHighest = Color(0xFFE3E6E5),
)

internal val BrandDarkColorScheme = darkColorScheme(
    primary = Color(0xFF4DDADD),
    onPrimary = Color(0xFF003737),
    primaryContainer = Color(0xFF004F50),
    onPrimaryContainer = Color(0xFF8AF3F5),
    secondary = Color(0xFF9BD0D0),
    onSecondary = Color(0xFF003737),
    secondaryContainer = Color(0xFF164E4F),
    onSecondaryContainer = Color(0xFFB7ECED),
    tertiary = Color(0xFFA4D397),
    onTertiary = Color(0xFF11380D),
    tertiaryContainer = Color(0xFF275021),
    onTertiaryContainer = Color(0xFFBFEFB1),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111414),
    onBackground = Color(0xFFE1E3E3),
    surface = Color(0xFF111414),
    onSurface = Color(0xFFE1E3E3),
    surfaceVariant = Color(0xFF3F4849),
    onSurfaceVariant = Color(0xFFBEC8C9),
    outline = Color(0xFF889392),
    outlineVariant = Color(0xFF3F4849),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE1E3E3),
    inverseOnSurface = Color(0xFF2D3131),
    inversePrimary = Color(0xFF007476),
    surfaceDim = Color(0xFF111414),
    surfaceBright = Color(0xFF373A3A),
    surfaceContainerLowest = Color(0xFF0C0F0F),
    surfaceContainerLow = Color(0xFF191C1C),
    surfaceContainer = Color(0xFF1D2021),
    surfaceContainerHigh = Color(0xFF272B2B),
    surfaceContainerHighest = Color(0xFF323535),
)
