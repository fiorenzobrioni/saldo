package com.callbackdev.saldo.feature.widget

import android.graphics.Paint
import android.graphics.Rect
import androidx.annotation.ColorInt
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import com.callbackdev.saldo.core.designsystem.theme.WidgetGround
import kotlin.math.roundToInt

/*
 * The parts the widget's settings screen is built from (16 Oct 2026): the
 * widget at the top, then every question on a rounded group under its own
 * heading, radio rows for one answer, switch rows with the sentence that says
 * what they do. Measured to the same numbers as the widget settings of the
 * rest of the developer's apps, so a reader who has configured one has
 * configured them all; deliberately not the app's own `SettingsGroup`
 * (a bordered card on a grey canvas), which is the settings screen's grammar
 * and not the widget's.
 */

/** A group's title: the section's name above its group. */
@Composable
internal fun ConfigHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

/** A sentence under a heading or a group, for what a row alone cannot say. */
@Composable
internal fun ConfigNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
    )
}

/** Rows that belong together, on one rounded ground. */
@Composable
internal fun ConfigGroup(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = ConfigGroupShape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(ConfigGroupShape),
    ) {
        Column { content() }
    }
}

internal val ConfigGroupCorner = 24.dp
internal val ConfigGroupShape = RoundedCornerShape(ConfigGroupCorner)

@Composable
internal fun ConfigDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = DividerAlpha),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

private const val DividerAlpha = 0.6f

/** One answer among several: the radio, the words, and what the answer looks like. */
@Composable
internal fun ConfigChoiceRow(
    label: String,
    selected: Boolean,
    onPick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onPick, role = Role.RadioButton)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        trailing?.invoke()
    }
}

/** One question's answers on one group: radio rows, no hairlines (one question). */
@Composable
internal fun <T> ConfigChoices(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    ConfigGroup {
        options.forEach { (value, label) ->
            ConfigChoiceRow(label = label, selected = value == selected, onPick = { onPick(value) })
        }
    }
}

/** A toggle with the sentence that says what it does; the whole row is the target. */
@Composable
internal fun ConfigSwitchRow(label: String, note: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onToggle, role = Role.Switch)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * How solid the card is: the name and the value on one line, the slider under
 * them, in steps of 5%. The value is said in words at the two ends.
 */
@Composable
internal fun OpacityRow(pct: Int, onChange: (Int) -> Unit, onDone: () -> Unit) {
    // The thumb stands where the caller says, not where the finger left it: the value is
    // told to the state at every composition.
    val slider = remember {
        SliderState(steps = FullOpacity / OpacityStep - 1, trackRange = 0f..FullOpacity.toFloat())
    }
    slider.value = pct.toFloat()
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.widget_config_opacity),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = when (pct) {
                    FullOpacity -> stringResource(R.string.widget_opacity_full)
                    0 -> stringResource(R.string.widget_opacity_transparent)
                    else -> stringResource(R.string.widget_opacity_percent, pct)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            state = slider,
            onValueChange = { raw -> onChange((raw / OpacityStep).roundToInt() * OpacityStep) },
            onValueChangeFinished = onDone,
        )
    }
}

/**
 * The one control that undoes the others: outlined, in the error colour, at
 * the foot, above "Done".
 */
@Composable
internal fun ConfigResetButton(onReset: () -> Unit) {
    OutlinedButton(
        onClick = onReset,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 24.dp),
    ) {
        Text(stringResource(R.string.widget_config_reset))
    }
}

/**
 * "Done", full width at the foot: the choices are saved as they are made, so
 * this only closes the door.
 */
@Composable
internal fun ConfigDoneButton(onDone: () -> Unit) {
    Button(
        onClick = onDone,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
    ) {
        Text(stringResource(R.string.widget_config_done))
    }
}

/** The finishes, from the quietest to the liveliest (ADR 58). Every [WidgetFinish] has its tile. */
internal val WidgetFinishChoices: List<Pair<WidgetFinish, Int>> = listOf(
    WidgetFinish.FLAT to R.string.widget_finish_flat,
    WidgetFinish.GLOW to R.string.widget_finish_glow,
    WidgetFinish.GLASS to R.string.widget_finish_glass,
    WidgetFinish.AURORA to R.string.widget_finish_aurora,
)

/**
 * Flat, or one of the three lights over the ground picked (ADR 58), as four tiles side by side,
 * each this card's own ground so finished and large enough to show it (owner, 1 Dec 2026: at a
 * swatch's size the four "seem almost the same"), the name under each. Four to a row where a
 * tile keeps its width at the reader's text size, else two over two.
 */
@Composable
internal fun FinishChoices(
    finish: WidgetFinish,
    background: WidgetBackground,
    cardColor: WidgetCardColor,
    dress: WidgetDress,
    onPick: (WidgetFinish) -> Unit,
) {
    val night = isSystemInDarkTheme()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.padding(horizontal = FinishGroupInset, vertical = FinishGroupInset)) {
        val perRow = finishTilesPerRow(WidgetFinishChoices.size, maxWidth, density.fontScale)
        val tileWidth = (maxWidth - FinishTileGap * (perRow - 1)) / perRow
        val pictureSize = DpSize(tileWidth - FinishTileRing * 2, FinishTileHeight)
        // Rows of equal weights, so rounding can never push the last tile onto a line of its own.
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(FinishTileGap)) {
            WidgetFinishChoices.chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(FinishTileGap)) {
                    row.forEach { (option, label) ->
                        // The finish itself, whole: a tile does not thin with the card's opacity.
                        val palette = widgetPalette(
                            dress,
                            background,
                            cardColor,
                            FullOpacity,
                            wallpaperCarriesDarkInk = false,
                            option,
                        )
                        // Keyed by what is painted, not by the dress: the wallpaper's schemes are
                        // new objects at every composition, and would repaint all four each time.
                        val ground = palette.finished?.let { if (night) it.night else it.day }
                        val fill = if (night) palette.background.dark else palette.background.light
                        val picture = remember(ground, fill, density.density, pictureSize) {
                            finishSwatch(ground, fill, density.density, pictureSize)
                        }
                        FinishTile(picture, stringResource(label), finish == option, Modifier.weight(1f)) {
                            onPick(option)
                        }
                    }
                }
            }
        }
    }
}

/** One finish: its picture in a ring (the chosen one's in the accent) and its name under it. */
@Composable
private fun FinishTile(picture: ImageBitmap, label: String, chosen: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(FinishTileCorner + FinishTileRing))
            .selectable(selected = chosen, onClick = onPick, role = Role.RadioButton)
            .padding(bottom = 4.dp),
    ) {
        Image(
            bitmap = picture,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (chosen) 2.dp else 1.dp,
                    color = if (chosen) scheme.primary else scheme.outlineVariant,
                    shape = RoundedCornerShape(FinishTileCorner + FinishTileRing),
                )
                .padding(FinishTileRing)
                .height(FinishTileHeight)
                .clip(RoundedCornerShape(FinishTileCorner)),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (chosen) FontWeight.Medium else FontWeight.Normal,
            color = if (chosen) scheme.primary else scheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/**
 * A tile's picture at [size]: [finished], painted as the card's ground is, thread included; or
 * [fill] alone, the flat card.
 */
private fun finishSwatch(finished: WidgetGround?, @ColorInt fill: Int, density: Float, size: DpSize): ImageBitmap {
    val width = (size.width.value * density).roundToInt().coerceAtLeast(1)
    val height = (size.height.value * density).roundToInt().coerceAtLeast(1)
    val bitmap = createBitmap(width, height)
    val canvas = android.graphics.Canvas(bitmap)
    if (finished == null) {
        canvas.drawColor(fill)
    } else {
        val painted = GroundPainter.paintGround(finished, width, height, 1f)
        canvas.drawBitmap(painted, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        finished.edge?.let { edge ->
            val strip = GroundPainter.paintEdge(edge, width, FinishTileCorner.value * density, density, 1f)
            canvas.drawBitmap(strip, 0f, if (edge.top) 0f else (height - strip.height).toFloat(), null)
        }
    }
    return bitmap.asImageBitmap()
}

private val FinishTileHeight = 52.dp
private val FinishTileCorner = 12.dp

/** The ring a tile wears: the chosen one's border, and the air between it and the picture. */
private val FinishTileRing = 3.dp
private val FinishTileGap = 8.dp

/** The air between the group's edge and its tiles, on every side. */
private val FinishGroupInset = 12.dp

/**
 * The narrowest a tile may be at the default text size before the four go two over two: room for
 * the longest name with air on both sides, and the 70 dp a 360 dp phone, the narrowest in use,
 * leaves each of four.
 */
private val FinishTileMinWidth = 64.dp

/**
 * How many of [count] finishes stand in a row [width] wide: all of them where each keeps
 * [FinishTileMinWidth] at the reader's text size ([fontScale]), else two, so that four are two
 * over two and never three and one.
 */
internal fun finishTilesPerRow(count: Int, width: Dp, fontScale: Float): Int {
    val each = (width - FinishTileGap * (count - 1)) / count
    return if (each >= FinishTileMinWidth * fontScale) count else 2
}
