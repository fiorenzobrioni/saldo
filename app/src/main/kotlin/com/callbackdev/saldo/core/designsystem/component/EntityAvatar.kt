package com.callbackdev.saldo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.core.designsystem.theme.AvatarShape
import com.callbackdev.saldo.core.designsystem.theme.saldoSurfaces

/**
 * The avatar of whatever the user gives an icon and a color (a category, an account, a goal, a
 * rule): its glyph on a faint tint of the same color. One for the whole app (ADR 65), so the same
 * account looks the same in its list, in a picker and in the statistics. The solid color is left to
 * what is selected and to the charts.
 */
@Composable
fun EntityAvatar(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    contentDescription: String? = null,
) {
    AvatarBox(ground = avatarGround(color), size = size, modifier = modifier) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = avatarInk(color),
            modifier = Modifier.size(size * GLYPH_SHARE),
        )
    }
}

/** The avatar of what has no color of its own: a transfer, an adjustment, a movement without category. */
@Composable
fun NeutralAvatar(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    AvatarBox(ground = MaterialTheme.colorScheme.surfaceContainerHighest, size = size, modifier = modifier) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size * GLYPH_SHARE),
        )
    }
}

/** The avatar of a name (a person, a tag): its initials, on the tint of the color it was given. */
@Composable
fun InitialsAvatar(initials: String, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    AvatarBox(ground = avatarGround(color), size = size, modifier = modifier) {
        Text(
            text = initials,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = avatarInk(color, TEXT_CONTRAST),
        )
    }
}

@Composable
private fun AvatarBox(ground: Color, size: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(AvatarShape)
            .background(ground),
    ) { content() }
}

/** The faint tint of [color] an avatar stands on. */
fun avatarGround(color: Color): Color = color.copy(alpha = GROUND_ALPHA)

/** [color] as the ink of an avatar, on its own tint over the card of the theme in use. */
@Composable
fun avatarInk(color: Color, contrast: Float = GLYPH_CONTRAST): Color {
    val card = MaterialTheme.saldoSurfaces.card
    return remember(color, card, contrast) { readableInk(color, card, contrast) }
}

/**
 * [color] taken toward black on a light [card], toward white on a dark one, by as little as reaches
 * [contrast] on its own tint. The palettes hold lime and orange, which on their tint over white
 * stand at 1.3 and 1.7 to 1: a glyph in the bare color was all but invisible.
 */
internal fun readableInk(color: Color, card: Color, contrast: Float): Color {
    val ground = avatarGround(color).compositeOver(card)
    val end = if (card.luminance() > MID_LUMINANCE) Color.Black else Color.White
    return (0..INK_STEPS)
        .asSequence()
        .map { lerp(color, end, it.toFloat() / INK_STEPS) }
        .first { contrastOf(it, ground) >= contrast || it == end }
}

/** The WCAG contrast ratio of two opaque colors. */
internal fun contrastOf(one: Color, other: Color): Float {
    val (dark, light) = listOf(one.luminance(), other.luminance()).sorted()
    return (light + CONTRAST_FLARE) / (dark + CONTRAST_FLARE)
}

private const val GROUND_ALPHA = 0.16f
private const val GLYPH_SHARE = 0.5f

/** What WCAG asks of a graphic, and of text this small. */
private const val GLYPH_CONTRAST = 3f
private const val TEXT_CONTRAST = 4.5f
private const val CONTRAST_FLARE = 0.05f
private const val MID_LUMINANCE = 0.5f
private const val INK_STEPS = 50
