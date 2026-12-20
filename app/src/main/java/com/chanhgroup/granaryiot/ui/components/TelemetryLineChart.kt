package com.chanhgroup.granaryiot.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.core.time.TimeFormatter
import com.chanhgroup.granaryiot.data.model.TelemetryDto
import com.chanhgroup.granaryiot.ui.theme.GranaryGreen
import com.chanhgroup.granaryiot.ui.theme.GranaryRed
import com.chanhgroup.granaryiot.ui.theme.GranarySlate
import com.chanhgroup.granaryiot.ui.theme.SensorGasColor
import com.chanhgroup.granaryiot.ui.theme.SensorHumidityColor
import com.chanhgroup.granaryiot.ui.theme.SensorTempColor
import java.time.Instant
import kotlin.math.max
import kotlin.math.min

enum class TelemetryMetric(val label: String, val unit: String) {
    HUMIDITY("Độ ẩm kho", "%"),
    TEMPERATURE("Nhiệt độ kho", "°C"),
    OUTDOOR_TEMP("Nhiệt độ ngoài", "°C"),
    ABSOLUTE_HUMIDITY("Ẩm tuyệt đối", " g/m³"),
    GAS("Gas ADC", " ADC"),
}

internal fun gasReading(item: TelemetryDto): Double? =
    item.gasRaw?.takeIf { it in 0..4095 && item.gasWarmup == false }?.toDouble()

internal fun gasPointsConnect(firstIndex: Int, secondIndex: Int): Boolean = secondIndex == firstIndex + 1

internal fun gasSummary(item: TelemetryDto): String {
    val raw = item.gasRaw?.takeIf { it in 0..4095 }?.let { "$it ADC" } ?: "-- ADC"
    val warmup = when (item.gasWarmup) { true -> "đang làm nóng"; false -> "đã làm nóng"; null -> "làm nóng chưa rõ" }
    val alert = when (item.gasAlertActive) { true -> "cảnh báo"; false -> "không cảnh báo"; null -> "cảnh báo chưa rõ" }
    return "Gas: $raw • $warmup • $alert"
}

private data class ThresholdLine(val value: Double, val color: Color, val label: String)

internal fun chartYBounds(minValue: Double, maxValue: Double): Pair<Double, Double> {
    val lower = minValue - kotlin.math.abs(minValue) * 0.06
    val upper = maxValue + kotlin.math.abs(maxValue) * 0.06
    return if (upper - lower > 0.001) lower to upper else (minValue - 0.5) to (maxValue + 0.5)
}

internal fun nearestSortedPosition(positions: List<Float>, target: Float): Int {
    fun lowerBound(value: Float): Int {
        var low = 0
        var high = positions.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (positions[mid] < value) low = mid + 1 else high = mid
        }
        return low
    }
    val next = lowerBound(target)
    if (next == 0) return 0
    val previous = positions[next - 1]
    return if (next == positions.size || target - previous <= positions[next] - target) lowerBound(previous) else next
}

@Composable
fun TelemetryLineChart(
    telemetryAsc: List<TelemetryDto>,
    metric: TelemetryMetric,
    modifier: Modifier = Modifier,
) {
    val timestamps = remember(telemetryAsc) {
        telemetryAsc.map { runCatching { Instant.parse(it.receivedAt).toEpochMilli() }.getOrNull() }
    }
    val indexedPoints = remember(telemetryAsc, metric, timestamps) {
        telemetryAsc.mapIndexedNotNull { index, item ->
            val v = when (metric) {
                TelemetryMetric.HUMIDITY -> item.humidityPct
                TelemetryMetric.TEMPERATURE -> item.temperatureC
                TelemetryMetric.OUTDOOR_TEMP -> item.outdoorTemperatureC
                TelemetryMetric.ABSOLUTE_HUMIDITY -> item.indoorAbsoluteHumidityGm3
                TelemetryMetric.GAS -> gasReading(item)
            }
            v?.takeIf { timestamps[index] != null }?.let { index to (item to it) }
        }
    }

    val validPoints = remember(indexedPoints) { indexedPoints.map { it.second } }
    if (validPoints.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (metric == TelemetryMetric.GAS) "Không có gas ADC sau làm nóng đã xác nhận trong khoảng này." else "Chưa có dữ liệu lịch sử cho chỉ số này trong khoảng thời gian đã chọn.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val values = remember(validPoints) { validPoints.map { it.second } }
    val domainTimes = remember(indexedPoints, timestamps, metric) {
        if (metric == TelemetryMetric.GAS) timestamps.filterNotNull() else indexedPoints.map { timestamps[it.first]!! }
    }
    val startTime = remember(domainTimes) { domainTimes.min() }
    val endTime = remember(domainTimes) { domainTimes.max() }
    val positions = remember(indexedPoints, timestamps, startTime, endTime) {
        indexedPoints.map { (index, _) ->
            if (startTime == endTime) 0.5f else ((timestamps[index]!! - startTime).toDouble() / (endTime - startTime)).toFloat()
        }
    }
    val positionsSorted = remember(positions) { positions.zipWithNext().all { (a, b) -> a <= b } }
    val startLabel = remember(startTime) { TimeFormatter.formatLocal(Instant.ofEpochMilli(startTime).toString()) }
    val endLabel = remember(endTime) { TimeFormatter.formatLocal(Instant.ofEpochMilli(endTime).toString()) }
    val lineColor = when (metric) {
        TelemetryMetric.HUMIDITY -> SensorHumidityColor
        TelemetryMetric.TEMPERATURE -> SensorTempColor
        TelemetryMetric.OUTDOOR_TEMP -> SensorGasColor
        TelemetryMetric.ABSOLUTE_HUMIDITY -> GranaryGreen
        TelemetryMetric.GAS -> SensorGasColor
    }
    val thresholds = emptyList<ThresholdLine>()

    val rawMin = remember(values) { values.min() }
    val rawMax = remember(values) { values.max() }
    val (yMin, yMax) = chartYBounds(
        min(rawMin, thresholds.minOfOrNull { it.value } ?: rawMin),
        max(rawMax, thresholds.maxOfOrNull { it.value } ?: rawMax),
    )
    val span = yMax - yMin
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    var selectedIndex by remember(validPoints.size, metric) { mutableStateOf<Int?>(null) }

    val activeIdx = selectedIndex?.coerceIn(0, validPoints.lastIndex)
    val activePair = activeIdx?.let { validPoints[it] }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Min ${formatMetric(rawMin, metric)} • Max ${formatMetric(rawMax, metric)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = lineColor.copy(alpha = 0.12f),
            ) {
                Text(
                    text = if (activePair != null) {
                        "${formatMetric(activePair.second, metric)} • ${TimeFormatter.formatLocal(activePair.first.receivedAt)}"
                    } else {
                        "Gần nhất có dữ liệu: ${formatMetric(values.last(), metric)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = lineColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (metric == TelemetryMetric.GAS) {
            Text("Chỉ vẽ mẫu đã xác nhận hết làm nóng; khoảng trống là dữ liệu thiếu hoặc chưa xác định.", style = MaterialTheme.typography.labelSmall, color = GranarySlate)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(185.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 6.dp, vertical = 10.dp)
                .pointerInput(positions) {
                    detectTapGestures { offset ->
                        selectedIndex = if (values.size <= 1 || size.width <= 0) {
                            0
                        } else {
                            val target = offset.x / size.width
                            if (positionsSorted) nearestSortedPosition(positions, target) else positions.indices.minBy { kotlin.math.abs(positions[it] - target) }
                        }
                    }
                }
                .pointerInput(positions) {
                    detectHorizontalDragGestures(
                        onDragEnd = { selectedIndex = null },
                        onDragCancel = { selectedIndex = null },
                    ) { change, _ ->
                        selectedIndex = if (values.size <= 1 || size.width <= 0) {
                            0
                        } else {
                            val target = change.position.x / size.width
                            if (positionsSorted) nearestSortedPosition(positions, target) else positions.indices.minBy { kotlin.math.abs(positions[it] - target) }
                        }
                    }
                }
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    val points = values.mapIndexed { idx, value ->
                        val ratio = ((value - yMin) / span).toFloat()
                        Offset(positions[idx] * w, h - ratio * h)
                    }
                    val linePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 0 until points.lastIndex) {
                            val p0 = points[i]
                            val p1 = points[i + 1]
                            if (metric == TelemetryMetric.GAS && !gasPointsConnect(indexedPoints[i].first, indexedPoints[i + 1].first)) {
                                moveTo(p1.x, p1.y)
                            } else {
                                val midX = (p0.x + p1.x) / 2f
                                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                            }
                        }
                    }
                    val fillPath = if (metric != TelemetryMetric.GAS) Path().apply {
                        addPath(linePath)
                        lineTo(points.last().x, h)
                        lineTo(points.first().x, h)
                        close()
                    } else null
                    val gradient = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)),
                        startY = 0f, endY = h,
                    )
                    val isolatedGasPoints = if (metric == TelemetryMetric.GAS) points.indices.filter { i ->
                        (i == 0 || !gasPointsConnect(indexedPoints[i - 1].first, indexedPoints[i].first)) &&
                            (i == points.lastIndex || !gasPointsConnect(indexedPoints[i].first, indexedPoints[i + 1].first))
                    } else emptyList()
                    onDrawBehind {
                        val drawActiveIdx = selectedIndex?.coerceIn(0, points.lastIndex)
                        for (i in 1..3) {
                            val gy = h * (i / 4f)
                            drawLine(
                                color = gridColor.copy(alpha = 0.55f),
                                start = Offset(0f, gy),
                                end = Offset(w, gy),
                                strokeWidth = 1.5f,
                            )
                        }

                        thresholds.forEach { threshold ->
                            val ratio = ((threshold.value - yMin) / span).toFloat().coerceIn(0f, 1f)
                            val y = h - ratio * h
                            drawLine(
                                color = threshold.color.copy(alpha = 0.7f),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 2.5f,
                                pathEffect = dashEffect,
                            )
                        }

                        if (values.size == 1) {
                            val ratio = ((values[0] - yMin) / span).toFloat()
                            val x = positions[0] * w
                            drawCircle(color = lineColor, radius = 7f, center = Offset(x, h - ratio * h))
                        } else {
                            if (fillPath != null) drawPath(path = fillPath, brush = gradient)
                            drawPath(
                                path = linePath,
                                color = lineColor,
                                style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )

                            isolatedGasPoints.forEach { drawCircle(color = lineColor, radius = 5f, center = points[it]) }
                            val highlightIdx = drawActiveIdx ?: points.lastIndex
                            val pt = points[highlightIdx]
                            if (drawActiveIdx != null) {
                                drawLine(
                                    color = lineColor.copy(alpha = 0.45f),
                                    start = Offset(pt.x, 0f),
                                    end = Offset(pt.x, h),
                                    strokeWidth = 2.5f,
                                )
                            }
                            drawCircle(color = lineColor.copy(alpha = 0.22f), radius = 14f, center = pt)
                            drawCircle(color = Color.White, radius = 8f, center = pt)
                            drawCircle(color = lineColor, radius = 5.5f, center = pt)
                        }
                    }
                },
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = startLabel,
                style = MaterialTheme.typography.labelSmall,
                color = GranarySlate,
            )
            Text(
                text = endLabel,
                style = MaterialTheme.typography.labelSmall,
                color = GranarySlate,
            )
        }
        if (thresholds.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                thresholds.forEach { threshold ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(threshold.color),
                        )
                        Text(
                            text = threshold.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = threshold.color,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

private fun formatMetric(value: Double, metric: TelemetryMetric): String = when (metric) {
    TelemetryMetric.ABSOLUTE_HUMIDITY -> "${"%.2f".format(value)}${metric.unit}"
    TelemetryMetric.GAS -> "${value.toInt()}${metric.unit}"
    else -> "${"%.1f".format(value)}${metric.unit}"
}
