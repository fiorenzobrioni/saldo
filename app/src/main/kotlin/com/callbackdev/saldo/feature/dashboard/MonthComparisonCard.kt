package com.callbackdev.saldo.feature.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SsidChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.date.withLocaleDateCasing
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.component.rememberMotionEnabled
import com.callbackdev.saldo.core.designsystem.theme.tabularNumbers
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Currency

/**
 * Monthly comparison card: how much more or less has been spent than by the same day last month,
 * said in a sentence, and the two months' spending day by day under it. The current month is the
 * primary line and stops at today with a dot; the previous one runs muted to the end of its own
 * month. The key under the chart carries the two figures the sentence comes from. No forecast on
 * purpose: this card compares facts with facts. The figures are the spend of the month's
 * card. Tap opens the statistics tab.
 */
@Composable
internal fun MonthComparisonCard(
    comparison: MonthComparisonSeries?,
    previousSpend: BigDecimal,
    delta: BigDecimal,
    today: LocalDate,
    currency: Currency,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val approx = if (comparison?.includesConverted == true) "≈ " else ""
    DashboardCard(onClick = onClick, modifier = modifier) {
        DashboardCardHeader(
            icon = Icons.Outlined.SsidChart,
            title = stringResource(R.string.dashboard_month_comparison_title),
        )
        Spacer(Modifier.height(HEADLINE_TOP_GAP))
        Text(
            text = comparisonHeadline(delta, approx, currency),
            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
        )
        if (comparison != null) {
            Spacer(Modifier.height(CHART_TOP_GAP))
            MonthComparisonChart(
                comparison = comparison,
                currency = currency,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CHART_HEIGHT),
            )
        }
        Spacer(Modifier.height(LEGEND_TOP_GAP))
        Row(modifier = Modifier.fillMaxWidth()) {
            LegendEntry(
                color = MaterialTheme.colorScheme.primary,
                label = stringResource(R.string.dashboard_comparison_this_month),
                amount = approx + MoneyFormatter.format(previousSpend.add(delta), currency),
                modifier = Modifier.weight(1f),
            )
            LegendEntry(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = PREVIOUS_ALPHA),
                label = stringResource(
                    R.string.dashboard_comparison_previous_month,
                    // A 31st has no twin in a 30-day month: minusMonths clamps, like the query.
                    shortDayLabel(today.minusMonths(1)),
                ),
                amount = approx + MoneyFormatter.format(previousSpend, currency),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun comparisonHeadline(delta: BigDecimal, approx: String, currency: Currency): String {
    val amount = approx + MoneyFormatter.format(delta.abs(), currency)
    return when {
        delta.signum() < 0 -> stringResource(R.string.dashboard_comparison_less, amount)
        delta.signum() > 0 -> stringResource(R.string.dashboard_comparison_more, amount)
        else -> stringResource(R.string.dashboard_comparison_same)
    }
}

/** A day and its month, short, in the locale's own order and casing ("24 ago"). */
@Composable
private fun shortDayLabel(date: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(date, locale) {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM")
        date.format(DateTimeFormatter.ofPattern(pattern, locale)).withLocaleDateCasing(locale)
    }
}

/**
 * The overlay chart: both lines share one vertical scale and one horizontal day scale (the longer
 * month sets the width), so day N of one month sits exactly above day N of the other, and both
 * leave from nothing spent. Geometry is purely presentational; the canvas is mute for TalkBack
 * and the whole drawing carries one description with formatted amounts.
 */
@Composable
private fun MonthComparisonChart(
    comparison: MonthComparisonSeries,
    currency: Currency,
    modifier: Modifier = Modifier,
) {
    val currentColor = MaterialTheme.colorScheme.primary
    val previousColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = PREVIOUS_ALPHA)

    // "By this day last month" for TalkBack: the previous month's spend at
    // today's day, clamped to its own length (a 31st has no twin in a 30-day
    // month).
    val previousAtToday = comparison.previous[
        (comparison.current.size - 1).coerceAtMost(comparison.previous.lastIndex),
    ]
    val description = stringResource(
        R.string.dashboard_comparison_a11y,
        MoneyFormatter.format(comparison.current.last(), currency),
        MoneyFormatter.format(previousAtToday, currency),
    )

    // Both series prefixed with the zero they leave from, projected together
    // to [0, 1] fractions of the drawing height so they share one scale.
    val geometry = remember(comparison) {
        val previous = listOf(0f) + comparison.previous.map { it.toFloat() }
        val current = listOf(0f) + comparison.current.map { it.toFloat() }
        val max = (previous + current).max()
        // A month of refunds only stays on the floor of the drawing.
        fun normalize(series: List<Float>): List<Float> =
            series.map { if (max == 0f) 0f else (it / max).coerceAtLeast(0f) }
        ComparisonGeometry(
            previous = normalize(previous),
            current = normalize(current),
            // The longer month sets the horizontal day scale.
            daySteps = maxOf(previous.size, current.size) - 1,
        )
    }

    // One entrance reveal per screen visit, like the hero sparkline.
    val motionEnabled = rememberMotionEnabled()
    val reveal = remember { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (reveal.value < 1f) {
            reveal.animateTo(1f, tween(durationMillis = REVEAL_MILLIS, easing = FastOutSlowInEasing))
        }
    }

    Canvas(modifier.clearAndSetSemantics { contentDescription = description }) {
        val inset = INSET.dp.toPx()
        val width = size.width - 2 * inset
        val height = size.height - 2 * inset
        if (width <= 0f || height <= 0f || geometry.daySteps < 1) return@Canvas

        val step = width / geometry.daySteps
        fun points(series: List<Float>): List<Offset> = series.mapIndexed { index, fraction ->
            Offset(x = inset + step * index, y = inset + height * (1f - fraction))
        }

        clipRect(right = size.width * reveal.value) {
            // Previous month first, so the current line always covers it.
            if (geometry.previous.size > 1) {
                val previousPoints = points(geometry.previous)
                val tangents = monotoneTangents(geometry.previous).map { it * height }
                drawPath(
                    path = segmentPath(previousPoints, tangents, from = 0, to = previousPoints.lastIndex),
                    color = previousColor,
                    style = Stroke(width = PREVIOUS_STROKE.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            if (geometry.current.size > 1) {
                val currentPoints = points(geometry.current)
                val tangents = monotoneTangents(geometry.current).map { it * height }
                drawPath(
                    path = segmentPath(currentPoints, tangents, from = 0, to = currentPoints.lastIndex),
                    color = currentColor,
                    style = Stroke(width = CURRENT_STROKE.dp.toPx(), cap = StrokeCap.Round),
                )
                drawCircle(
                    color = currentColor,
                    radius = DOT_RADIUS.dp.toPx(),
                    center = currentPoints.last(),
                )
            }
        }
    }
}

/** The two series' normalized fractions plus the shared axes facts. */
private data class ComparisonGeometry(
    val previous: List<Float>,
    val current: List<Float>,
    val daySteps: Int,
)

/** One line's key: its color and name, and under them what had been spent by the day compared. */
@Composable
private fun LegendEntry(color: Color, label: String, amount: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(
                Modifier
                    .size(LEGEND_DOT_SIZE)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(Modifier.width(LEGEND_DOT_GAP))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = amount,
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val CHART_HEIGHT = 64.dp
private val CHART_TOP_GAP = 10.dp
private val HEADLINE_TOP_GAP = 4.dp
private val LEGEND_TOP_GAP = 6.dp
private val LEGEND_DOT_GAP = 4.dp
private val LEGEND_DOT_SIZE = 8.dp

private const val PREVIOUS_ALPHA = 0.45f
private const val PREVIOUS_STROKE = 1.5f
private const val CURRENT_STROKE = 2
private const val DOT_RADIUS = 3
private const val INSET = 4
private const val REVEAL_MILLIS = 600
