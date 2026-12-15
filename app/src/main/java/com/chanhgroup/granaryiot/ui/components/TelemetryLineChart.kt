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
import com.chanhgroup.granaryiot.data.model.ReadingDto
import com.chanhgroup.granaryiot.data.model.ThresholdValuesDto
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
    HUMIDITY("Độ ẩm", "%"),
    TEMPERATURE("Nhiệt độ", "°C"),
    GAS("Khí / Khói", ""),
}

private data class ThresholdLine(val value: Double, val color: Color, val label: String)

@Composable
fun TelemetryLineChart(
    readingsDesc: List<ReadingDto>,
    metric: TelemetryMetric,
    thresholdsConfig: ThresholdValuesDto = ThresholdValuesDto(),
    modifier: Modifier = Modifier,
) {
    if (readingsDesc.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Chưa có dữ liệu lịch sử trong khoảng thời gian này.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val ordered = readingsDesc.asReversed()
    val values = ordered.map { reading ->
        when (metric) {
            TelemetryMetric.HUMIDITY -> reading.humidity
            TelemetryMetric.TEMPERATURE -> reading.temperature
            TelemetryMetric.GAS -> reading.gas
        }
    }
    val lineColor = when (metric) {
        TelemetryMetric.HUMIDITY -> SensorHumidityColor
        TelemetryMetric.TEMPERATURE -> SensorTempColor
        TelemetryMetric.GAS -> SensorGasColor
    }
    val thresholds = when (metric) {
        TelemetryMetric.HUMIDITY -> listOf(
            ThresholdLine(thresholdsConfig.humOn, GranaryRed, "Mở quạt >${thresholdsConfig.humOn.toInt()}%"),
            ThresholdLine(thresholdsConfig.humOff, GranaryGreen, "Tắt quạt <${thresholdsConfig.humOff.toInt()}%"),
        )
        TelemetryMetric.TEMPERATURE -> listOf(
            ThresholdLine(thresholdsConfig.tempAlarm, GranaryRed, "Quá nhiệt ${thresholdsConfig.tempAlarm.toInt()}°C"),
        )
        TelemetryMetric.GAS -> listOf(
            ThresholdLine(thresholdsConfig.gasAlarm.toDouble(), GranaryRed, "Ngưỡng khí ${thresholdsConfig.gasAlarm}"),
        )
    }

    val rawMin = values.min()
    val rawMax = values.max()
    val yMin = min(rawMin, thresholds.minOfOrNull { it.value } ?: rawMin) * 0.94
    val yMax = max(rawMax, thresholds.maxOfOrNull { it.value } ?: rawMax) * 1.06
    val span = (yMax - yMin).takeIf { it > 0.001 } ?: 1.0
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    var selectedIndex by remember(ordered.size, metric) { mutableStateOf<Int?>(null) }

    val activeIdx = selectedIndex?.coerceIn(0, ordered.lastIndex)
    val activeReading = activeIdx?.let { ordered[it] }
    val activeValue = activeIdx?.let { values[it] }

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
                    text = if (activeValue != null && activeReading != null) {
                        "${formatMetric(activeValue, metric)} • ${TimeFormatter.formatLocal(activeReading.receivedAt)}"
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

            // Subtle horizontal reference gridlines
            for (i in 1..3) {
                val gy = h * (i / 4f)
                drawLine(
                    color = gridColor.copy(alpha = 0.55f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1.5f,
                )
            }

            // Threshold dashed lines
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
                drawCircle(
                    color = lineColor,
                    radius = 7f,
                    center = Offset(w / 2f, h - ratio * h),
                )
            } else {
                val points = values.mapIndexed { idx, value ->
                    val x = idx.toFloat() / (values.size - 1) * w
                    val ratio = ((value - yMin) / span).toFloat()
                    Offset(x, h - ratio * h)
                }

                // Smooth cubic Bézier spline path
                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }

                // Soft vertical gradient fill under the spline
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, h)
                    lineTo(points.first().x, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.28f),
                            lineColor.copy(alpha = 0.02f),
                        ),
                        startY = 0f,
                        endY = h,
                    ),
                )

                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                // Active scrubber or latest point glow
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
                text = TimeFormatter.formatLocal(ordered.first().receivedAt),
                style = MaterialTheme.typography.labelSmall,
                color = GranarySlate,
            )
            Text(
                text = TimeFormatter.formatLocal(ordered.last().receivedAt),
                style = MaterialTheme.typography.labelSmall,
                color = GranarySlate,
            )
        }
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

private fun formatMetric(value: Double, metric: TelemetryMetric): String = when (metric) {
    TelemetryMetric.GAS -> "${value.toInt()}"
    else -> "${"%.1f".format(value)}${metric.unit}"
}
