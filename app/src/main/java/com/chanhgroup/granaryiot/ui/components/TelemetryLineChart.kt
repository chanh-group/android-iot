package com.chanhgroup.granaryiot.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
                .height(180.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Chưa có dữ liệu lịch sử trong khoảng thời gian này.",
                style = MaterialTheme.typography.bodySmall,
                color = GranarySlate,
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
    val thresholds = when (metric) {
        TelemetryMetric.HUMIDITY -> listOf(
            ThresholdLine(thresholdsConfig.humOn, GranaryRed, "Mở >${thresholdsConfig.humOn.toInt()}%"),
            ThresholdLine(thresholdsConfig.humOff, GranaryGreen, "Hồi <${thresholdsConfig.humOff.toInt()}%"),
        )
        TelemetryMetric.TEMPERATURE -> listOf(
            ThresholdLine(thresholdsConfig.tempAlarm, GranaryRed, "Ngưỡng ${thresholdsConfig.tempAlarm.toInt()}°C"),
        )
        TelemetryMetric.GAS -> listOf(
            ThresholdLine(thresholdsConfig.gasAlarm.toDouble(), GranaryRed, "Ngưỡng ${thresholdsConfig.gasAlarm}"),
        )
    }

    val rawMin = values.min()
    val rawMax = values.max()
    val yMin = min(rawMin, thresholds.minOfOrNull { it.value } ?: rawMin) * 0.95
    val yMax = max(rawMax, thresholds.maxOfOrNull { it.value } ?: rawMax) * 1.05
    val span = (yMax - yMin).takeIf { it > 0.001 } ?: 1.0
    val lineColor = MaterialTheme.colorScheme.primary
    var selectedIndex by remember(ordered.size, metric) { mutableStateOf<Int?>(null) }

    val activeIdx = selectedIndex?.coerceIn(0, ordered.lastIndex)
    val activeReading = activeIdx?.let { ordered[it] }
    val activeValue = activeIdx?.let { values[it] }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Min: ${formatMetric(rawMin, metric)} • Max: ${formatMetric(rawMax, metric)}",
                style = MaterialTheme.typography.labelSmall,
                color = GranarySlate,
            )
            Text(
                text = if (activeValue != null && activeReading != null) {
                    "${formatMetric(activeValue, metric)} (${TimeFormatter.formatLocal(activeReading.receivedAt)})"
                } else {
                    "Mới nhất: ${formatMetric(values.last(), metric)}"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = lineColor,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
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
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

            thresholds.forEach { threshold ->
                val ratio = ((threshold.value - yMin) / span).toFloat().coerceIn(0f, 1f)
                val y = h - ratio * h
                drawLine(
                    color = threshold.color.copy(alpha = 0.6f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 2f,
                    pathEffect = dashEffect,
                )
            }

            if (values.size == 1) {
                val ratio = ((values[0] - yMin) / span).toFloat()
                drawCircle(
                    color = lineColor,
                    radius = 6f,
                    center = Offset(w / 2f, h - ratio * h),
                )
            } else {
                val path = Path()
                values.forEachIndexed { idx, value ->
                    val x = idx.toFloat() / (values.size - 1) * w
                    val ratio = ((value - yMin) / span).toFloat()
                    val y = h - ratio * h
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                activeIdx?.let { idx ->
                    val x = idx.toFloat() / (values.size - 1) * w
                    val ratio = ((values[idx] - yMin) / span).toFloat()
                    val y = h - ratio * h
                    drawLine(
                        color = GranarySlate.copy(alpha = 0.5f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 2f,
                    )
                    drawCircle(color = Color.White, radius = 9f, center = Offset(x, y))
                    drawCircle(color = lineColor, radius = 6f, center = Offset(x, y))
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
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
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            thresholds.forEach { threshold ->
                Text(
                    text = "-- ${threshold.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = threshold.color,
                )
            }
        }
    }
}

private fun formatMetric(value: Double, metric: TelemetryMetric): String = when (metric) {
    TelemetryMetric.GAS -> "${value.toInt()}"
    else -> "${"%.1f".format(value)}${metric.unit}"
}
