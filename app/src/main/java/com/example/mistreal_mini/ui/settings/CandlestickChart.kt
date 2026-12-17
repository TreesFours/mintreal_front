package com.example.mistreal_mini.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mistreal_mini.data.api.MarketCandle

// MT5-style mint/coral instead of the previous muddy forest-green/dark-red
// — matches the reference screenshot's candle coloring directly.
private val GREEN = Color(0xFF26A69A)
private val RED = Color(0xFFEF5350)
private val MOVING_AVERAGE_COLOR = Color(0xFF2196F3)
private val TREND_LINE_COLOR = Color(0xFFFFA000)
private val FIBONACCI_COLOR = Color(0xFFBA68C8)
private val GRID_COLOR = Color.White.copy(alpha = 0.12f)
private val AXIS_TEXT_COLOR = Color.White.copy(alpha = 0.6f)
private const val MOVING_AVERAGE_PERIOD = 20
private const val PRICE_GRID_LINES = 5
private const val TIME_GRID_LINES = 4

// Standard retracement ratios — drawn between the visible range's high and
// low, same convention every charting platform uses (0%/100% are the
// extremes themselves, the rest are the actual retracement levels traders
// watch for support/resistance).
private val FIBONACCI_RATIOS = listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0)

/**
 * Deliberately minimal — up to ~180 daily candles (≈6 months), no zoom/pan/
 * crosshair. That's a small enough dataset that a plain Canvas draw costs
 * nothing once laid out; no charting library needed for this.
 *
 * [showMovingAverage] overlays a simple 20-period moving average computed
 * from this same candle list — no new data fetch. The trend line is a
 * session-only annotation: drag anywhere on the chart to draw one, matching
 * the chart's own "deliberately minimal" philosophy rather than building a
 * persisted drawing-tools subsystem.
 */
@Composable
fun CandlestickChart(
    candles: List<MarketCandle>,
    modifier: Modifier = Modifier,
    showMovingAverage: Boolean = false,
    showFibonacci: Boolean = false
) {
    if (candles.isEmpty()) {
        Text("No chart data available.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        return
    }

    var trendLineStart by remember(candles) { mutableStateOf<Offset?>(null) }
    var trendLineEnd by remember(candles) { mutableStateOf<Offset?>(null) }
    val textMeasurer = rememberTextMeasurer()

    val maxPrice = candles.maxOf { it.high }
    val minPrice = candles.minOf { it.low }
    val range = (maxPrice - minPrice).takeIf { it > 0 } ?: 1.0

    val movingAverages: List<Double?> = remember(candles, showMovingAverage) {
        if (!showMovingAverage) emptyList()
        else candles.indices.map { i ->
            if (i < MOVING_AVERAGE_PERIOD - 1) null
            else candles.subList(i - MOVING_AVERAGE_PERIOD + 1, i + 1).map { it.close }.average()
        }
    }

    // Prices this chart shows range from sub-$1 forex pairs to $100k+ crypto
    // — a fixed decimal count would be wrong at one end or the other, same
    // reasoning MT5's own axis uses variable precision per instrument.
    fun formatPrice(price: Double): String = when {
        price < 10 -> "%.4f".format(price)
        price < 1000 -> "%.2f".format(price)
        else -> "%,.2f".format(price)
    }

    val timeFormatter = remember(candles) {
        val spanMs = (candles.last().timestamp - candles.first().timestamp).coerceAtLeast(1)
        // Intraday series (a handful of hours/days) show time-of-day; longer
        // daily/weekly series show the date — matching the reference's own
        // "10 Dec 20:00" (intraday) vs a plain date for a wider range.
        val pattern = if (spanMs < 3L * 24 * 60 * 60 * 1000) "d MMM HH:mm" else "d MMM"
        java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault())
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(candles) {
                detectDragGestures(
                    onDragStart = { offset ->
                        trendLineStart = offset
                        trendLineEnd = offset
                    },
                    onDrag = { change, _ -> trendLineEnd = change.position }
                )
            }
    ) {
        // Reserved gutters for the right-side price axis and bottom time
        // axis — candles/gridlines draw within [0, chartWidth] x
        // [0, chartHeight] only, same MT5 layout as the reference screenshot
        // rather than the previous edge-to-edge, axis-free canvas.
        val priceAxisWidth = 64.dp.toPx()
        val timeAxisHeight = 20.dp.toPx()
        val chartWidth = size.width - priceAxisWidth
        val chartHeight = size.height - timeAxisHeight
        val slot = chartWidth / candles.size
        val bodyWidth = (slot * 0.6f).coerceAtLeast(1f)

        fun yFor(price: Double): Float {
            val fraction = (price - minPrice) / range
            return chartHeight - (fraction * chartHeight).toFloat()
        }

        // Horizontal gridlines + right-axis price labels, evenly spaced
        // across the visible range.
        for (i in 0..PRICE_GRID_LINES) {
            val price = minPrice + range * (i.toDouble() / PRICE_GRID_LINES)
            val y = yFor(price)
            drawLine(
                color = GRID_COLOR,
                start = Offset(0f, y),
                end = Offset(chartWidth, y),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
            drawText(
                textMeasurer = textMeasurer,
                text = formatPrice(price),
                topLeft = Offset(chartWidth + 6f, (y - 7f).coerceIn(0f, chartHeight - 14f)),
                style = TextStyle(color = AXIS_TEXT_COLOR, fontSize = 9.sp)
            )
        }

        // Vertical gridlines + bottom-axis time labels.
        for (i in 0..TIME_GRID_LINES) {
            val index = ((candles.size - 1) * i / TIME_GRID_LINES).coerceIn(0, candles.size - 1)
            val x = index * slot + slot / 2f
            drawLine(
                color = GRID_COLOR,
                start = Offset(x, 0f),
                end = Offset(x, chartHeight),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
            val label = timeFormatter.format(java.util.Date(candles[index].timestamp))
            drawText(
                textMeasurer = textMeasurer,
                text = label,
                topLeft = Offset((x - 20f).coerceIn(0f, chartWidth - 50f), chartHeight + 4f),
                style = TextStyle(color = AXIS_TEXT_COLOR, fontSize = 8.sp)
            )
        }

        candles.forEachIndexed { index, candle ->
            val x = index * slot + slot / 2f
            val isUp = candle.close >= candle.open
            val color = if (isUp) GREEN else RED

            // Wick
            drawLine(
                color = color,
                start = Offset(x, yFor(candle.high)),
                end = Offset(x, yFor(candle.low)),
                strokeWidth = 1.5f,
                cap = StrokeCap.Round
            )

            // Body
            val top = yFor(maxOf(candle.open, candle.close))
            val bottom = yFor(minOf(candle.open, candle.close))
            drawRect(
                color = color,
                topLeft = Offset(x - bodyWidth / 2f, top),
                size = androidx.compose.ui.geometry.Size(bodyWidth, (bottom - top).coerceAtLeast(1f))
            )
        }

        // Live-price readout — a solid highlight band at the latest close,
        // same "colored pill crossing into the price axis" treatment MT5
        // uses for its bid/ask lines. This app only has OHLC data, not a
        // real bid/ask spread, so this is one line (last close), not two.
        val lastCandle = candles.last()
        val lastColor = if (lastCandle.close >= lastCandle.open) GREEN else RED
        val lastY = yFor(lastCandle.close)
        drawLine(
            color = lastColor.copy(alpha = 0.7f),
            start = Offset(0f, lastY),
            end = Offset(chartWidth, lastY),
            strokeWidth = 1f
        )
        val priceLabel = formatPrice(lastCandle.close)
        val labelLayout = textMeasurer.measure(priceLabel, style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold))
        drawRect(
            color = lastColor,
            topLeft = Offset(chartWidth, lastY - labelLayout.size.height / 2f - 2f),
            size = androidx.compose.ui.geometry.Size(priceAxisWidth, labelLayout.size.height + 4f)
        )
        drawText(
            textMeasurer = textMeasurer,
            text = priceLabel,
            topLeft = Offset(chartWidth + 4f, lastY - labelLayout.size.height / 2f),
            style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        )

        if (showMovingAverage) {
            var previousPoint: Offset? = null
            movingAverages.forEachIndexed { index, average ->
                if (average == null) return@forEachIndexed
                val point = Offset(index * slot + slot / 2f, yFor(average))
                previousPoint?.let { drawLine(color = MOVING_AVERAGE_COLOR, start = it, end = point, strokeWidth = 2f) }
                previousPoint = point
            }
        }

        if (showFibonacci) {
            FIBONACCI_RATIOS.forEach { ratio ->
                // Standard top-down convention: 0% at the range high, 100% at
                // the range low — matches how retracement levels are quoted
                // everywhere else (price "retraces" down from a high).
                val price = maxPrice - ratio * range
                val y = yFor(price)
                drawLine(
                    color = FIBONACCI_COLOR.copy(alpha = 0.6f),
                    start = Offset(0f, y),
                    end = Offset(chartWidth, y),
                    strokeWidth = 1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
                drawText(
                    textMeasurer = textMeasurer,
                    text = "${(ratio * 100).toInt()}% ${"%.4f".format(price)}",
                    topLeft = Offset(4f, (y - 14f).coerceIn(0f, chartHeight - 14f)),
                    style = TextStyle(color = FIBONACCI_COLOR, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                )
            }
        }

        val start = trendLineStart
        val end = trendLineEnd
        if (start != null && end != null) {
            drawLine(
                color = TREND_LINE_COLOR,
                start = start,
                end = end,
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
            )
        }
    }
}

private const val RSI_PERIOD = 14
private val RSI_LINE_COLOR = Color(0xFFFFC107)
private val RSI_OVERBOUGHT_COLOR = Color(0xFFC62828)
private val RSI_OVERSOLD_COLOR = Color(0xFF2E7D32)

/**
 * Standard Wilder's RSI (14-period) -- computed client-side from the same
 * candle series the price chart already has, no new data fetch. Returns
 * one value per candle, null for the first RSI_PERIOD candles where there
 * isn't enough history yet to compute a smoothed average.
 */
fun computeRsi(candles: List<MarketCandle>): List<Double?> {
    if (candles.size <= RSI_PERIOD) return List(candles.size) { null }

    val changes = (1 until candles.size).map { candles[it].close - candles[it - 1].close }
    val result = MutableList<Double?>(candles.size) { null }

    var avgGain = changes.take(RSI_PERIOD).filter { it > 0 }.sum() / RSI_PERIOD
    // Losses are negative changes -- sum them (sums to <= 0) then negate to
    // get a positive loss magnitude.
    var avgLoss = -changes.take(RSI_PERIOD).filter { it < 0 }.sum() / RSI_PERIOD

    fun rsiFrom(gain: Double, loss: Double): Double =
        if (loss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + gain / loss))

    result[RSI_PERIOD] = rsiFrom(avgGain, avgLoss)

    for (i in RSI_PERIOD until changes.size) {
        val change = changes[i]
        val gain = if (change > 0) change else 0.0
        val loss = if (change < 0) -change else 0.0
        avgGain = (avgGain * (RSI_PERIOD - 1) + gain) / RSI_PERIOD
        avgLoss = (avgLoss * (RSI_PERIOD - 1) + loss) / RSI_PERIOD
        result[i + 1] = rsiFrom(avgGain, avgLoss)
    }

    return result
}

/**
 * RSI gets its own panel, not an overlay on the price chart -- it's on a
 * fixed 0-100 scale unrelated to price, so sharing a Y axis with candles
 * would be meaningless. Fixed height, unlike the now-flexible price chart
 * above, since 70dp is genuinely enough for a single oscillator line.
 */
@Composable
fun RsiPanel(candles: List<MarketCandle>, modifier: Modifier = Modifier) {
    val rsiValues = remember(candles) { computeRsi(candles) }
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier.fillMaxWidth().height(70.dp)) {
        val width = size.width
        val height = size.height
        val slot = width / candles.size

        fun yFor(value: Double): Float = height - (value / 100.0 * height).toFloat()

        listOf(30.0 to RSI_OVERSOLD_COLOR, 70.0 to RSI_OVERBOUGHT_COLOR).forEach { (level, color) ->
            val y = yFor(level)
            drawLine(
                color = color.copy(alpha = 0.5f),
                start = Offset(0f, y),
                end = Offset(width, y),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
        }
        drawText(
            textMeasurer = textMeasurer,
            text = "RSI",
            topLeft = Offset(4f, 2f),
            style = TextStyle(color = RSI_LINE_COLOR, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        )

        var previousPoint: Offset? = null
        rsiValues.forEachIndexed { index, value ->
            if (value == null) return@forEachIndexed
            val point = Offset(index * slot + slot / 2f, yFor(value))
            previousPoint?.let { drawLine(color = RSI_LINE_COLOR, start = it, end = point, strokeWidth = 2f) }
            previousPoint = point
        }
    }
}
