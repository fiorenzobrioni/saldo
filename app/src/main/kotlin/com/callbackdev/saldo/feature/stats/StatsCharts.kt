package com.callbackdev.saldo.feature.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.component.rememberMotionEnabled
import com.callbackdev.saldo.core.designsystem.theme.MoneyColors
import com.callbackdev.saldo.core.designsystem.theme.saldoSurfaces
import com.callbackdev.saldo.core.designsystem.theme.tabularNumbers
import com.callbackdev.saldo.core.designsystem.visuals.CategoryVisuals
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.patrykandpatrick.vico.compose.cartesian.CartesianChart
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLineComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerVisibilityListener
import com.patrykandpatrick.vico.compose.cartesian.marker.ColumnCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.LineCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Vico 3.x chart wrappers for the statistics screen. Series carry amounts in
 * minor units (Long, exact in Double far beyond any realistic figure): the
 * Double values position pixels, every visible label goes back through
 * [MoneyMapper]/[MoneyFormatter], so money math never happens in
 * floating point.
 */

/**
 * Grouped monthly columns (one or two series) with month initials on the x
 * axis. [onSelectedIndexChange] reports the x index under the tap marker,
 * so the card can offer a drill-down for that month; the last index survives
 * the marker hiding on touch-up, keeping the drill-down actionable.
 */
@Composable
internal fun MonthlyBarsChart(
    series: List<BarSeries>,
    monthLabels: List<String>,
    currency: Currency,
    chartDescription: String,
    modifier: Modifier = Modifier,
    onSelectedIndexChange: ((Int?) -> Unit)? = null,
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(series) {
        modelProducer.runTransaction {
            columnModel {
                series.forEach { series(it.valuesMinor) }
            }
        }
    }
    val scale = remember(series) { amountScale(series.flatMap { it.valuesMinor }, currency) }
    ProvideVicoTheme(rememberM3VicoTheme()) {
        MonthsChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        series.map { barSeries ->
                            rememberLineComponent(
                                fill = Fill(barSeries.color),
                                thickness = COLUMN_THICKNESS,
                                shape = ColumnShape,
                            )
                        },
                    ),
                    groupSpacing = COLUMN_GROUP_GAP,
                    stackKeyProvider = ColumnCartesianLayer.StackKeyProvider.Grouped,
                    stackSpacing = COLUMN_GAP,
                    rangeProvider = remember(scale, monthLabels.size) { monthsRange(scale, monthLabels.size) },
                ),
                startAxis = amountAxis(scale, currency),
                bottomAxis = monthsAxis(monthLabels),
                marker = moneyMarker(currency),
                markerVisibilityListener = onSelectedIndexChange?.let { callback ->
                    remember(callback) { markerIndexListener(callback) }
                },
            ),
            modelProducer = modelProducer,
            modifier = modifier
                .fillMaxWidth()
                .height(CHART_HEIGHT)
                // The chart draws on a silent canvas: give TalkBack a summary.
                .semantics { contentDescription = chartDescription },
        )
    }
}

/**
 * The color of the expense columns. Expenses are neutral in this app ([MoneyColors.expense]), but
 * the ink of a figure is too heavy for a filled column: a lighter grey, far enough from the income
 * green to be told apart with any color vision.
 */
@Composable
internal fun expenseBarColor(): Color =
    lerp(MaterialTheme.colorScheme.outline, MaterialTheme.saldoSurfaces.card, EXPENSE_BAR_FADE)

/** The x axis of every month is shown, whatever the series covers, on [scale]'s whole steps. */
private fun monthsRange(scale: AmountScale, months: Int): CartesianLayerRangeProvider =
    CartesianLayerRangeProvider.fixed(
        minX = 0.0,
        maxX = (months - 1).coerceAtLeast(0).toDouble(),
        minY = scale.min.toDouble(),
        maxY = scale.max.toDouble(),
    )

/** Amounts on a few whole steps, on hairlines that stay behind the data; no axis line. */
@Composable
private fun amountAxis(scale: AmountScale, currency: Currency) = VerticalAxis.rememberStart(
    line = null,
    label = axisLabel(),
    valueFormatter = compactMoneyAxisFormatter(currency),
    tick = null,
    guideline = rememberAxisGuidelineComponent(
        fill = Fill(MaterialTheme.colorScheme.outlineVariant.copy(alpha = GUIDELINE_ALPHA)),
        shape = RectangleShape,
    ),
    itemPlacer = remember(scale) { VerticalAxis.ItemPlacer.step({ scale.step.toDouble() }) },
)

@Composable
private fun monthsAxis(labels: List<String>) = HorizontalAxis.rememberBottom(
    line = rememberAxisLineComponent(fill = Fill(MaterialTheme.colorScheme.outlineVariant)),
    // No side padding: with a large text it made the axis skip every other month.
    label = axisLabel(padding = Insets(vertical = 2.dp)),
    valueFormatter = indexLabelFormatter(labels),
    tick = null,
    guideline = null,
)

/** Axis text in the app's own face: Vico's default is the phone's. */
@Composable
private fun axisLabel(padding: Insets = Insets(horizontal = 4.dp, vertical = 2.dp)) = rememberAxisLabelComponent(
    style = MaterialTheme.typography.labelSmall.tabularNumbers()
        .copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
    padding = padding,
)

/**
 * Adapts marker visibility events to a plain "selected x index" callback.
 * The selection is deliberately retained on hide: Vico hides the marker as
 * soon as the finger lifts, and clearing there would dismiss the drill-down
 * button before it could ever be tapped.
 */
private fun markerIndexListener(
    onSelectedIndexChange: (Int?) -> Unit,
): CartesianMarkerVisibilityListener = object : CartesianMarkerVisibilityListener {
    override fun onShown(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {
        onSelectedIndexChange(targets.firstOrNull()?.x?.toInt())
    }

    override fun onUpdated(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {
        onSelectedIndexChange(targets.firstOrNull()?.x?.toInt())
    }

    override fun onHidden(marker: CartesianMarker) {
        // Keep the last selection: the month stays selected after touch-up.
    }
}

/**
 * The end-of-month balance as a line with a soft area fill; can go below zero. [valuesMinor] are
 * the last months of [monthLabels]: a ledger younger than the axis starts where it starts.
 */
@Composable
internal fun BalanceLineChart(
    valuesMinor: List<Long>,
    monthLabels: List<String>,
    currency: Currency,
    chartDescription: String,
    modifier: Modifier = Modifier,
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(valuesMinor, monthLabels) {
        modelProducer.runTransaction {
            lineModel {
                series(x = valuesMinor.indices.map { monthLabels.size - valuesMinor.size + it }, y = valuesMinor)
            }
        }
    }
    val scale = remember(valuesMinor) { amountScale(valuesMinor, currency) }
    val lineColor = MaterialTheme.colorScheme.primary
    ProvideVicoTheme(rememberM3VicoTheme()) {
        MonthsChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(
                    lineProvider = LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(
                            fill = LineCartesianLayer.LineFill.single(Fill(lineColor)),
                            // Gradient area: strong under the line, fading out
                            // toward the bottom, matching the hero sparkline.
                            areaFill = LineCartesianLayer.AreaFill.single(
                                fill = Fill(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            lineColor.copy(alpha = AREA_ALPHA),
                                            Color.Transparent,
                                        ),
                                    ),
                                ),
                            ),
                            // One month alone has no line to draw: it gets a point.
                            pointProvider = if (valuesMinor.size == 1) {
                                LineCartesianLayer.PointProvider.single(
                                    LineCartesianLayer.Point(rememberShapeComponent(Fill(lineColor), CircleShape)),
                                )
                            } else {
                                null
                            },
                        ),
                    ),
                    rangeProvider = remember(scale, monthLabels.size) { monthsRange(scale, monthLabels.size) },
                ),
                startAxis = amountAxis(scale, currency),
                bottomAxis = monthsAxis(monthLabels),
                marker = moneyMarker(currency),
            ),
            modelProducer = modelProducer,
            modifier = modifier
                .fillMaxWidth()
                .height(CHART_HEIGHT)
                // The chart draws on a silent canvas: give TalkBack a summary.
                .semantics { contentDescription = chartDescription },
        )
    }
}

/**
 * The host the two month charts share. Every month fits the width, with nothing to scroll or zoom:
 * a chart of twelve months that showed eight said nothing of the other four. It skips the reveal
 * animation, not the chart, when the reader has turned animations off.
 */
@Composable
private fun MonthsChartHost(
    chart: CartesianChart,
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberVicoScrollState(scrollEnabled = false)
    val zoomState = rememberVicoZoomState(
        zoomEnabled = false,
        initialZoom = Zoom.Content,
        minZoom = Zoom.Content,
        maxZoom = Zoom.Content,
    )
    if (rememberMotionEnabled()) {
        CartesianChartHost(
            chart = chart,
            modelProducer = modelProducer,
            modifier = modifier,
            scrollState = scrollState,
            zoomState = zoomState,
        )
    } else {
        CartesianChartHost(
            chart = chart,
            modelProducer = modelProducer,
            modifier = modifier,
            scrollState = scrollState,
            zoomState = zoomState,
            initialAnimationSpec = null,
        )
    }
}

/**
 * Category donut drawn with a plain Canvas (ADR 29): slices with straight ends, separated
 * by small gaps, a clockwise sweep-in on entry, the period total as a Compose
 * overlay in the hole, and slice taps that open the same drill-down as the
 * share rows below. Replaces the experimental Vico 3.x pie API; the geometry
 * (angles, hit-testing) is pure and JVM-tested in DonutGeometry.
 */
@Composable
internal fun CategoryDonut(
    slices: List<CategorySlice>,
    centerAmount: String,
    centerLabel: String,
    chartDescription: String,
    modifier: Modifier = Modifier,
    onSliceClick: ((CategorySlice) -> Unit)? = null,
) {
    val arcs = remember(slices) {
        DonutGeometry.sliceAngles(slices.map { it.fraction }, gapDegrees = DONUT_GAP_DEGREES)
    }
    val colors = remember(slices) { slices.map { CategoryVisuals.color(it.category?.color) } }

    // One clockwise sweep-in per screen visit; a data change (period paging)
    // replays it, which reads as the chart redrawing for the new period.
    val motionEnabled = rememberMotionEnabled()
    val reveal = remember(slices) { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(slices) {
        if (reveal.value < 1f) {
            reveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = DONUT_REVEAL_MILLIS, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(DONUT_HEIGHT),
    ) {
        Canvas(
            modifier = Modifier
                .size(DONUT_HEIGHT)
                // The ring draws on a silent canvas: point TalkBack to the list.
                .semantics { contentDescription = chartDescription }
                .pointerInput(arcs, onSliceClick) {
                    if (onSliceClick == null) return@pointerInput
                    detectTapGestures { offset ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val distance = (offset - center).getDistance()
                        val outer = minOf(center.x, center.y)
                        val inner = outer - DONUT_STROKE.toPx() - DONUT_TOUCH_SLACK.toPx()
                        if (distance in inner..(outer + DONUT_TOUCH_SLACK.toPx())) {
                            val angle = Math.toDegrees(
                                kotlin.math.atan2(
                                    (offset.y - center.y).toDouble(),
                                    (offset.x - center.x).toDouble(),
                                ),
                            ).toFloat()
                            DonutGeometry.sliceIndexAt(angle, arcs)?.let { index ->
                                slices.getOrNull(index)?.let(onSliceClick)
                            }
                        }
                    }
                },
        ) {
            val stroke = DONUT_STROKE.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val revealedBudget = reveal.value * FULL_TURN_DEGREES
            arcs.forEachIndexed { index, arc ->
                // Sequential reveal: a slice draws only the part of its sweep
                // that the clockwise budget has already reached.
                val offsetFromStart = arc.startAngle - DonutGeometry.START_ANGLE
                val drawnSweep = (revealedBudget - offsetFromStart).coerceIn(0f, arc.sweepAngle)
                if (drawnSweep > 0f) {
                    drawArc(
                        color = colors[index],
                        startAngle = arc.startAngle,
                        sweepAngle = drawnSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        // Straight ends: a round one adds half the ring's thickness to each
                        // side, which quadrupled a 1% slice and hid the gaps.
                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                }
            }
        }
        // Kept inside the hole at any text size.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(DONUT_CENTER_WIDTH),
        ) {
            Text(
                text = centerAmount,
                style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = DONUT_AMOUNT_MIN,
                    maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
                ),
            )
            Text(
                text = centerLabel,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Maps x indexes (0-based) to the corresponding month label. */
@Composable
private fun indexLabelFormatter(labels: List<String>): CartesianValueFormatter =
    remember(labels) {
        CartesianValueFormatter { _, value, _ ->
            labels.getOrElse(value.toInt()) { "" }
        }
    }

/**
 * Axis labels for minor-unit values: localized, no decimals, thousands
 * compacted ("1.2k"). BigDecimal only; the Double is the exact minor amount.
 */
@Composable
private fun compactMoneyAxisFormatter(currency: Currency): CartesianValueFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(currency, locale) {
        CartesianValueFormatter { _, value, _ ->
            val amount = MoneyMapper.toAmount(value.toLong(), currency)
            val format = NumberFormat.getNumberInstance(locale)
            if (amount.abs() >= ONE_THOUSAND) {
                format.maximumFractionDigits = KILO_FRACTION_DIGITS
                format.format(
                    amount.divide(ONE_THOUSAND, KILO_FRACTION_DIGITS, RoundingMode.HALF_UP),
                ) + "k"
            } else {
                format.maximumFractionDigits = 0
                format.format(amount)
            }
        }
    }
}

/** Tap marker showing the tapped month's values as localized money. */
@Composable
private fun moneyMarker(currency: Currency): DefaultCartesianMarker {
    val formatter = remember(currency) { markerMoneyFormatter(currency) }
    return rememberDefaultCartesianMarker(
        label = rememberAxisLabelComponent(),
        valueFormatter = formatter,
    )
}

private fun markerMoneyFormatter(currency: Currency): DefaultCartesianMarker.ValueFormatter =
    DefaultCartesianMarker.ValueFormatter { _, targets ->
        targets.joinToString(separator = "  ") { target ->
            when (target) {
                is ColumnCartesianLayerMarkerTarget -> target.columns.joinToString(separator = "  ") {
                    formatMinor(it.entry.y, currency)
                }
                is LineCartesianLayerMarkerTarget -> target.points.joinToString(separator = "  ") {
                    formatMinor(it.entry.y, currency)
                }
                else -> ""
            }
        }
    }

private fun formatMinor(value: Double, currency: Currency): String =
    MoneyFormatter.format(MoneyMapper.toAmount(value.toLong(), currency), currency)

/** Month initial (localized, uppercase) for the x axis of the 12-month charts. */
internal fun monthInitial(month: java.time.YearMonth, locale: Locale): String =
    month.month.getDisplayName(java.time.format.TextStyle.NARROW, locale)

private val CHART_HEIGHT = 220.dp
private val DONUT_HEIGHT = 240.dp
private val DONUT_STROKE = 24.dp
private val DONUT_TOUCH_SLACK = 8.dp
private val DONUT_CENTER_WIDTH = 152.dp
private val DONUT_AMOUNT_MIN = 12.sp
private const val DONUT_GAP_DEGREES = 1.5f
private const val DONUT_REVEAL_MILLIS = 700
private const val FULL_TURN_DEGREES = 360f

// Sizes of the columns relative to each other: the zoom that fits the twelve months scales them all.
private val COLUMN_THICKNESS = 10.dp
private val COLUMN_GAP = 2.dp
private val COLUMN_GROUP_GAP = 10.dp
private val ColumnShape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
private const val EXPENSE_BAR_FADE = 0.15f
private const val GUIDELINE_ALPHA = 0.7f
private const val AREA_ALPHA = 0.30f
private const val KILO_FRACTION_DIGITS = 1
private const val KILO = 1000L
private val ONE_THOUSAND = BigDecimal(KILO)

