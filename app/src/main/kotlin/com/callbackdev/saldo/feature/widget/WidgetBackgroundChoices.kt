package com.callbackdev.saldo.feature.widget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.widgetCardContainer

/** What the background question offers, in order. */
internal val WidgetBackgroundChoices: List<Pair<WidgetBackground, Int>> = listOf(
    WidgetBackground.LIGHT to R.string.widget_bg_light,
    WidgetBackground.DARK to R.string.widget_bg_dark,
    WidgetBackground.SYSTEM to R.string.widget_bg_system,
    WidgetBackground.COLOR to R.string.widget_bg_color,
)

/** The seven, in their order. Every [WidgetCardColor] has its swatch. */
internal val WidgetCardColorChoices: List<Pair<WidgetCardColor, Int>> = listOf(
    WidgetCardColor.BLUE to R.string.widget_color_blue,
    WidgetCardColor.AZURE to R.string.widget_color_azure,
    WidgetCardColor.GREEN to R.string.widget_color_green,
    WidgetCardColor.TEAL to R.string.widget_color_teal,
    WidgetCardColor.PLUM to R.string.widget_color_plum,
    WidgetCardColor.CLAY to R.string.widget_color_clay,
    WidgetCardColor.OCHRE to R.string.widget_color_ochre,
)

/**
 * What kind of card, each row with a swatch of the ground it paints; and, once
 * "A colour" is picked, which colour, as a strip of swatches with the chosen
 * one's name under it (a swatch is never the only label).
 */
@Composable
internal fun BackgroundChoices(
    background: WidgetBackground,
    cardColor: WidgetCardColor,
    dress: WidgetDress,
    onPick: (WidgetBackground, WidgetCardColor) -> Unit,
) {
    Column(Modifier.selectableGroup()) {
        WidgetBackgroundChoices.forEach { (option, label) ->
            ConfigChoiceRow(
                label = stringResource(label),
                selected = option == background,
                onPick = { onPick(option, cardColor) },
            ) {
                val shape = RoundedCornerShape(10.dp)
                val swatch = Modifier
                    .size(width = 44.dp, height = 30.dp)
                    .clip(shape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                if (option == WidgetBackground.SYSTEM) {
                    // The phone's choice, drawn as both of its answers on a diagonal.
                    Canvas(swatch) {
                        drawRect(dress.lightScheme.surface)
                        drawPath(
                            Path().apply {
                                moveTo(size.width, 0f)
                                lineTo(size.width, size.height)
                                lineTo(0f, size.height)
                                close()
                            },
                            dress.darkScheme.surface,
                        )
                    }
                } else {
                    Box(swatch.background(dress.ground(option, cardColor, night = false)))
                }
            }
        }
    }
    if (background == WidgetBackground.COLOR) {
        ColorSwatches(cardColor) { onPick(background, it) }
    }
}

@Composable
private fun ColorSwatches(selected: WidgetCardColor, onPick: (WidgetCardColor) -> Unit) {
    Column(modifier = Modifier.padding(start = 10.dp, end = 2.dp, bottom = 12.dp)) {
        // Each colour is a 48dp target around its 36dp disc (the chosen one's
        // included), side by side: the gaps between the discs are the targets'
        // own. The strip starts under the radio buttons, so the first disc lines
        // up with them and seven fit one row from a 384dp phone; where they do
        // not (a 360dp phone, a larger display size), the rows are balanced,
        // four over three, never one alone.
        BoxWithConstraints {
            FlowRow(
                maxItemsInEachRow = swatchesPerRow(WidgetCardColorChoices.size, maxWidth),
                modifier = Modifier.selectableGroup(),
            ) {
                WidgetCardColorChoices.forEach { (color, label) ->
                    ColorSwatch(color, chosen = color == selected, name = stringResource(label)) { onPick(color) }
                }
            }
        }
        Text(
            text = stringResource(WidgetCardColorChoices.first { it.first == selected }.second),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** One colour of the strip: a 48dp target around its 36dp disc, the chosen one ringed and ticked. */
@Composable
private fun ColorSwatch(color: WidgetCardColor, chosen: Boolean, name: String, onPick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(SwatchTarget)
            .selectable(selected = chosen, onClick = onPick, role = Role.RadioButton)
            .semantics { contentDescription = name },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .border(
                    width = if (chosen) 2.dp else 0.dp,
                    color = if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = CircleShape,
                )
                .padding(if (chosen) 4.dp else 0.dp)
                .clip(CircleShape)
                .background(widgetCardContainer(color)),
        ) {
            if (chosen) {
                // Every card colour is a dark ground under white ink.
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** A swatch's touch target: the 48dp a finger needs, never less to fit one more. */
private val SwatchTarget = 48.dp

/**
 * How many swatches a row of the colour strip holds: all of them where they
 * fit, and where they do not, as few rows as they need, balanced, so the strip
 * never leaves one colour alone under the rest.
 */
internal fun swatchesPerRow(count: Int, width: Dp): Int {
    val fits = (width / SwatchTarget).toInt().coerceIn(1, count.coerceAtLeast(1))
    val rows = (count + fits - 1) / fits
    return (count + rows - 1) / rows
}
