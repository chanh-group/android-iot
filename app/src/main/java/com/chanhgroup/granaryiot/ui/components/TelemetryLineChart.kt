package com.chanhgroup.granaryiot.ui.components

import androidx.compose.foundation.Canvas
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class TelemetryMetric(val label: String, val unit: String) {
    HUMIDITY("Độ ẩm kho", "%"),
    TEMPERATURE("Nhiệt độ kho", "°C"),
    OUTDOOR_TEMP("Nhiệt độ ngoài", "°C"),
    ABSOLUTE_HUMIDITY("Ẩm tuyệt đối", " g/m³"),
}

private data class ThresholdLine(val value: Double, val color: Color, val label: String)

@Composable
fun TelemetryLineChart(
    telemetryAsc: List<TelemetryDto>,
    metric: TelemetryMetric,
    modifier: Modifier = Modifier,
) {
    val validPoints = remember(telemetryAsc, metric) {
        telemetryAsc.mapNotNull { item ->
            val v = when (metric) {
                TelemetryMetric.HUMIDITY -> item.humidityPct
                TelemetryMetric.TEMPERATURE -> item.temperatureC
                TelemetryMetric.OUTDOOR_TEMP -> item.outdoorTemperatureC
                TelemetryMetric.ABSOLUTE_HUMIDITY -> item.indoorAbsoluteHumidityGm3
            }
            v?.let { item to it }
        }
    }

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
                text = "Chưa có dữ liệu lịch sử cho chỉ số này trong khoảng thời gian đã chọn.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val values = validPoints.map { it.second }
    val lineColor = when (metric) {
        TelemetryMetric.HUMIDITY -> SensorHumidityColor
        TelemetryMetric.TEMPERATURE -> SensorTempColor
        TelemetryMetric.OUTDOOR_TEMP -> SensorGasColor
        TelemetryMetric.ABSOLUTE_HUMIDITY -> GranaryGreen
    }
    // Firmware PROTOCOL.md v1.1.0 default warning thresholds: temp >= 35°C / <= 34°C, humidity >= 75% / <= 72%
    val thresholds = when (metric) {
        TelemetryMetric.HUMIDITY -> listOf(
            ThresholdLine(75.0, GranaryRed, "Cảnh báo ≥75%"),
            ThresholdLine(72.0, GranaryGreen, "Hồi phục ≤72%"),
        )
        TelemetryMetric.TEMPERATURE -> listOf(
            ThresholdLine(35.0, GranaryRed, "Cảnh báo ≥35°C"),
            ThresholdLine(34.0, GranaryGreen, "Hồi phục ≤34°C"),
        )
        TelemetryMetric.OUTDOOR_TEMP, TelemetryMetric.ABSOLUTE_HUMIDITY -> emptyList()
    }

    val rawMin = values.min()
    val rawMax = values.max()
    val yMin = min(rawMin, thresholds.minOfOrNull { it.value } ?: rawMin) * 0.94
    val yMax = max(rawMax, thresholds.maxOfOrNull { it.value } ?: rawMax) * 1.06
    val span = (yMax - yMin).takeIf { it > 0.001 } ?: 1.0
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
                        "Mới nhất: ${formatMetric(values.last(), metric)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = lineColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(185.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 6.dp, vertical = 10.dp)
                .pointerInput(values.size) {
                    detectTapGestures { offset ->
                        selectedIndex = if (values.size <= 1 || size.width <= 0) {
                            0
                        } else {
                            ((offset.x / size.width) * (values.size - 1))
                                .roundToInt()
                                .coerceIn(0, values.lastIndex)
                        }
                    }
                }
                .pointerInput(values.size) {
                    detectHorizontalDragGestures(
                        onDragEnd = { selectedIndex = null },
                        onDragCancel = { selectedIndex = null },
                    ) { change, _ ->
                        selectedIndex = if (values.size <= 1 || size.width <= 0) {
                            0
                        } else {
                            ((change.position.x / size.width) * (values.size - 1))
                                .roundToInt()
                                .coerceIn(0, values.lastIndex)
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)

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
                drawCircle(color = lineColor, radius = 7f, center = Offset(w / 2f, h - ratio * h))
            } else {
                val points = values.mapIndexed { idx, value ->
                    val x = idx.toFloat() / (values.size - 1) * w
                    val ratio = ((value - yMin) / span).toFloat()
                    Offset(x, h - ratio * h)
                }

                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, h)
                    lineTo(points.first().x, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)),
                        startY = 0f,
                        endY = h,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                val highlightIdx = activeIdx ?: points.lastIndex
                val pt = points[highlightIdx]
                if (activeIdx != null) {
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
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = TimeFormatter.formatLocal(validPoints.first().first.receivedAt),
                style = MaterialTheme.typography.labelSmall,
                color = GranarySlate,
            )
            Text(
                text = TimeFormatter.formatLocal(validPoints.last().first.receivedAt),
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
    else -> "${"%.1f".format(value)}${metric.unit}"
}
