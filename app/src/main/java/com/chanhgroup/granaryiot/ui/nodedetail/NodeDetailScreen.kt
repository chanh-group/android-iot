package com.chanhgroup.granaryiot.ui.nodedetail

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.data.model.FanMargins
import com.chanhgroup.granaryiot.data.model.AlertThresholds
import com.chanhgroup.granaryiot.core.time.TimeFormatter
import com.chanhgroup.granaryiot.ui.components.TelemetryLineChart
import com.chanhgroup.granaryiot.ui.components.TelemetryMetric
import com.chanhgroup.granaryiot.ui.components.gasSummary
import com.chanhgroup.granaryiot.ui.theme.GranaryAmber
import com.chanhgroup.granaryiot.ui.theme.GranaryGreen
import com.chanhgroup.granaryiot.ui.theme.GranaryRed
import com.chanhgroup.granaryiot.ui.theme.GranarySlate
import com.chanhgroup.granaryiot.ui.theme.SensorGasColor
import com.chanhgroup.granaryiot.ui.theme.SensorHumidityColor
import com.chanhgroup.granaryiot.ui.theme.SensorTempColor
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeDetailScreen(
    viewModel: NodeDetailViewModel,
    onViewNodeAlerts: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text(
                            text = state.nodeId,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        val presence = state.presence
                        val subtitle = when {
                            presence?.online == true -> "Trực tuyến • FW ${presence.firmware ?: "?"} • ${presence.ip ?: ""}"
                            presence?.online == false -> "Ngoại tuyến (${presence.reason ?: "offline"})"
                            else -> "Chi tiết cảm biến & điều khiển"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (presence?.online == true) GranaryGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading && state.latest == null && state.telemetryAsc.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            state.errorMessage?.let { err ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            // Dual DHT22 latest metrics card
            item {
                SectionCard {
                    Text(
                        text = "Cảm biến trong kho",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val latest = state.latest
                    if (latest == null) {
                        Text("Không có hoặc không đọc được telemetry; trạng thái chưa xác định.", color = GranarySlate)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DetailKpiTile(
                                icon = Icons.Default.Thermostat,
                                label = "Nhiệt độ kho",
                                value = "${"%.1f".format(latest.temperatureC)}°C",
                                accent = if (latest.temperatureC >= (state.thresholds?.tempHighC ?: 35.0)) GranaryRed else SensorTempColor,
                                modifier = Modifier.weight(1f),
                            )
                            DetailKpiTile(
                                icon = Icons.Default.WaterDrop,
                                label = "Độ ẩm kho",
                                value = "${"%.1f".format(latest.humidityPct)}%",
                                accent = if (latest.humidityPct >= (state.thresholds?.humidityHighPct ?: 75.0)) GranaryRed else SensorHumidityColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DetailKpiTile(
                                icon = Icons.Default.Air,
                                label = "AH trong kho",
                                value = latest.indoorAbsoluteHumidityGm3?.let { "${"%.1f".format(it)} g/m³" } ?: "--",
                                accent = GranaryGreen,
                                modifier = Modifier.weight(1f),
                            )
                            DetailKpiTile(
                                icon = Icons.Default.Air,
                                label = "Khí gas (ADC)",
                                value = latest.gasRaw?.takeIf { it in 0..4095 }?.toString() ?: "--",
                                accent = if (latest.gasAlertActive == true) GranaryRed else SensorGasColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Cảm biến ngoài trời", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DetailKpiTile(
                                icon = Icons.Default.WbSunny,
                                label = "Nhiệt độ ngoài",
                                value = latest.outdoorTemperatureC?.let { "${"%.1f".format(it)}°C" } ?: "Lỗi / --",
                                accent = SensorGasColor,
                                modifier = Modifier.weight(1f),
                            )
                            DetailKpiTile(
                                icon = Icons.Default.WaterDrop,
                                label = "Độ ẩm ngoài",
                                value = latest.outdoorHumidityPct?.let { "${"%.1f".format(it)}%" } ?: "Lỗi / --",
                                accent = SensorHumidityColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DetailKpiTile(
                                icon = Icons.Default.Air,
                                label = "AH ngoài trời",
                                value = latest.outdoorAbsoluteHumidityGm3?.let { "${"%.1f".format(it)} g/m³" } ?: "--",
                                accent = GranarySlate,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(gasSummary(latest), style = MaterialTheme.typography.bodySmall, color = if (latest.gasAlertActive == true) GranaryRed else GranarySlate)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val isAlarmSilenced = state.acknowledgedAlarmSilenced ?: (latest.alarmSilenced == true)
                            val isAlarmSounding = (latest.alertActive && !isAlarmSilenced) || latest.buzzerOn || latest.ledOn
                            InfoTag(
                                text = "Quạt: ${fanStatusLabel(latest.fanStatus)}",
                                color = if (latest.fanOn) GranaryGreen else GranarySlate,
                            )
                            InfoTag(
                                text = when {
                                    isAlarmSounding -> "Báo động: NHẤP NHÁY & CÒI"
                                    latest.alertActive && isAlarmSilenced -> "Báo động: ĐÃ TẮT TIẾNG"
                                    else -> "Báo động: TẮT"
                                },
                                color = when {
                                    isAlarmSounding -> GranaryRed
                                    latest.alertActive && isAlarmSilenced -> GranaryAmber
                                    else -> GranarySlate
                                },
                            )
                            InfoTag(
                                text = "Chu kỳ: ${latest.intervalSec}s",
                                color = GranaryGreen,
                            )
                            InfoTag(
                                text = "Uptime: ${latest.uptimeMs / 1000}s",
                                color = GranarySlate,
                            )
                        }
                        val isAlarmSilencedBanner = state.acknowledgedAlarmSilenced ?: (latest.alarmSilenced == true)
                        val isAlarmSoundingBanner = (latest.alertActive && !isAlarmSilencedBanner) || latest.buzzerOn || latest.ledOn
                        if (isAlarmSoundingBanner) {
                            Spacer(modifier = Modifier.height(8.dp))
                            InlineBanner(
                                text = "Báo động đang kích hoạt: Đèn LED nhấp nháy & còi theo nhịp (theo telemetry gần nhất).",
                                color = GranaryRed,
                            )
                        } else if (latest.alertActive && isAlarmSilencedBanner) {
                            Spacer(modifier = Modifier.height(8.dp))
                            InlineBanner(
                                text = "Đã tắt tiếng báo động, nhưng chỉ số môi trường vẫn đang vượt ngưỡng.",
                                color = GranaryAmber,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Telemetry cuối${if (state.latestReadFailed) " (không cập nhật được; có thể đã cũ)" else " (có thể đã cũ)"}: ${TimeFormatter.formatLocal(latest.receivedAt)} (seq #${latest.seq})",
                            style = MaterialTheme.typography.labelSmall,
                            color = GranarySlate,
                        )
                    }
                }
            }

            // History chart card
            item {
                var showDateRangePicker by remember { mutableStateOf(false) }
                var rangeValidationError by remember { mutableStateOf<String?>(null) }

                SectionCard {
                    Text(
                        text = "Biểu đồ lịch sử",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HistoryRange.entries.forEach { range ->
                            FilterChip(
                                selected = state.selectedRange == range,
                                onClick = {
                                    rangeValidationError = null
                                    viewModel.selectRange(range)
                                },
                                label = { Text(range.label) },
                            )
                        }
                        FilterChip(
                            selected = state.customRange != null,
                            onClick = { showDateRangePicker = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.DateRange,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                val custom = state.customRange
                                Text(if (custom == null) "Tùy chọn" else "${TimeFormatter.formatLocal(custom.from.toString())} – ${TimeFormatter.formatLocal(custom.to.toString())} (không gồm cuối)")
                            },
                        )
                    }
                    rangeValidationError?.let { err ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(err, color = GranaryRed, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryMetric.entries.forEach { metric ->
                            FilterChip(
                                selected = state.selectedMetric == metric,
                                onClick = { viewModel.selectMetric(metric) },
                                label = { Text(metric.label) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.historyLoading && state.telemetryAsc.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = "Đang tải lịch sử" })
                        }
                    } else {
                        TelemetryLineChart(
                            telemetryAsc = state.telemetryAsc,
                            metric = state.selectedMetric,
                        )
                    }
                }

                if (showDateRangePicker) {
                    val pickerState = rememberDateRangePickerState()
                    val fmt = remember { DateTimeFormatter.ofPattern("dd/MM") }
                    DatePickerDialog(
                        onDismissRequest = { showDateRangePicker = false },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val startMs = pickerState.selectedStartDateMillis
                                    val endMs = pickerState.selectedEndDateMillis
                                    if (startMs == null || endMs == null) {
                                        rangeValidationError = "Vui lòng chọn cả ngày bắt đầu và kết thúc."
                                    } else {
                                        val zone = ZoneId.systemDefault()
                                        val startDate = Instant.ofEpochMilli(startMs).atZone(ZoneOffset.UTC).toLocalDate()
                                        val endDate = Instant.ofEpochMilli(endMs).atZone(ZoneOffset.UTC).toLocalDate()
                                        val startInstant = startDate.atStartOfDay(zone).toInstant()
                                        val endInstant = endDate.plusDays(1).atStartOfDay(zone).toInstant()
                                        val label = "${fmt.format(startDate)}–${fmt.format(endDate)}"
                                        rangeValidationError = viewModel.selectCustomRange(startInstant, endInstant, label)
                                        if (rangeValidationError == null) showDateRangePicker = false
                                    }
                                },
                            ) { Text("Áp dụng") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDateRangePicker = false }) { Text("Hủy") }
                        },
                    ) {
                        Column {
                        rangeValidationError?.let { error ->
                            Text(error, color = GranaryRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        DateRangePicker(
                            state = pickerState,
                            title = {
                                Text(
                                    "Chọn khoảng ngày (tối đa 1 tháng)",
                                    modifier = Modifier.padding(16.dp),
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                            modifier = Modifier.height(460.dp),
                        )
                        }
                    }
                }
            }

            // Actuator Control Card (Fan Auto/Manual + Unified Blinking Alarm Silence + Ping)
            item {
                val latest = state.latest
                val isAlarmSilenced = state.acknowledgedAlarmSilenced ?: (latest?.alarmSilenced == true)
                val resolvedAlarmOn = when {
                    latest == null -> null
                    (latest.alertActive && !isAlarmSilenced) || latest.buzzerOn || latest.ledOn -> true
                    else -> false
                }
                ControlCard(
                    currentMode = if (state.fanUncertain) null else state.acknowledgedFan?.fanMode ?: latest?.fanMode,
                    currentFanOn = if (state.fanUncertain) null else state.acknowledgedFan?.fanOn ?: latest?.fanOn,
                    currentFanStatus = if (state.fanUncertain) null else state.acknowledgedFan?.fanStatus ?: latest?.fanStatus,
                    alarmActive = resolvedAlarmOn,
                    alarmSilenced = isAlarmSilenced && latest?.alertActive == true,
                    inFlight = state.commandInFlight || state.savingConfig,
                    message = state.commandMessage,
                    success = state.commandSuccess,
                    onSetFanAuto = viewModel::sendFanAuto,
                    onSetFanManual = viewModel::sendFanManual,
                    onSilenceAlarm = viewModel::silenceAlarm,
                    onPing = viewModel::sendPing,
                )
            }

            item {
                ThresholdCard(state.thresholds, state.thresholdMessage, state.commandInFlight || state.savingConfig,
                    viewModel::sendPing, viewModel::updateThresholds)
            }

            item {
                FanMarginsCard(state.fanMargins, state.fanMarginsMessage, state.commandInFlight || state.savingConfig,
                    viewModel::sendPing, viewModel::updateFanMargins)
            }

            // Telemetry Interval Config Card (5..30s)
            item {
                IntervalConfigCard(
                    appliedIntervalSec = state.appliedIntervalSec,
                    saving = state.savingConfig || state.commandInFlight,
                    message = state.configMessage,
                    success = state.configSuccess,
                    onUpdateInterval = viewModel::updateIntervalSec,
                )
            }

            item {
                OutlinedButton(
                    onClick = { onViewNodeAlerts(state.nodeId) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null)
                    Text("  Xem lịch sử cảnh báo của ${state.nodeId}")
                }
            }
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun DetailKpiTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.09f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun InfoTag(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = color.copy(alpha = 0.1f)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun InlineBanner(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ControlCard(
    currentMode: String?,
    currentFanOn: Boolean?,
    currentFanStatus: String?,
    alarmActive: Boolean?,
    alarmSilenced: Boolean,
    inFlight: Boolean,
    message: String?,
    success: Boolean,
    onSetFanAuto: () -> Unit,
    onSetFanManual: (Boolean) -> Unit,
    onSilenceAlarm: () -> Unit,
    onPing: () -> Unit,
) {
    val isAuto = currentMode.equals("auto", ignoreCase = true)
    val isManual = currentMode.equals("manual", ignoreCase = true)
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Điều khiển Quạt & Báo động",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isAuto) GranaryGreen.copy(alpha = 0.13f) else GranaryAmber.copy(alpha = 0.15f),
            ) {
                Text(
                    text = if (currentMode == null) "CHƯA RÕ" else if (isAuto) "TỰ ĐỘNG" else "THỦ CÔNG",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isAuto) GranaryGreen else GranaryAmber,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ModeTabButton(
                label = "Tự động (Auto)",
                selected = isAuto,
                enabled = !inFlight && !isAuto,
                onClick = onSetFanAuto,
                modifier = Modifier.weight(1f),
            )
            ModeTabButton(
                label = "Thủ công (Manual)",
                selected = isManual,
                enabled = !inFlight && !isManual && currentFanOn != null,
                onClick = { onSetFanManual(currentFanOn == true) },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        ActuatorControlRow(
            icon = Icons.Default.Air,
            title = "Quạt hút xả",
            subtitle = if (currentFanOn == null) "Chưa xác nhận trạng thái" else "${if (currentFanOn == true) "BẬT" else "TẮT"} • ${fanStatusLabel(currentFanStatus)} (trạng thái gần nhất)",
            isOn = currentFanOn == true,
            activeColor = GranaryGreen,
            enabled = !inFlight && isManual,
            showControls = isManual,
            onTurnOn = { onSetFanManual(true) },
            onTurnOff = { onSetFanManual(false) },
        )

        Spacer(modifier = Modifier.height(8.dp))

        AlarmControlRow(
            alarmActive = alarmActive,
            alarmSilenced = alarmSilenced,
            enabled = !inFlight,
            onSilenceAlarm = onSilenceAlarm,
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onPing,
            enabled = !inFlight,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.NetworkPing, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Gửi lệnh Ping kiểm tra Node")
        }

        if (inFlight) {
            Spacer(modifier = Modifier.height(10.dp))
            InlineBanner(text = message ?: "Đang gửi lệnh tới node...", color = GranaryAmber)
        } else {
            message?.let { msg ->
                Spacer(modifier = Modifier.height(10.dp))
                InlineBanner(text = msg, color = if (success) GranaryGreen else GranaryRed)
            }
        }
    }
}

@Composable
private fun AlarmControlRow(
    alarmActive: Boolean?,
    alarmSilenced: Boolean,
    enabled: Boolean,
    onSilenceAlarm: () -> Unit,
) {
    val isSignaling = alarmActive == true
    val infiniteTransition = rememberInfiniteTransition(label = "detail_alarm_led")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "detail_alarm_alpha",
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            isSignaling -> GranaryRed.copy(alpha = 0.08f)
            alarmSilenced -> GranaryAmber.copy(alpha = 0.08f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = when {
            isSignaling -> BorderStroke(1.dp, GranaryRed.copy(alpha = 0.35f))
            alarmSilenced -> BorderStroke(1.dp, GranaryAmber.copy(alpha = 0.35f))
            else -> null
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSignaling) {
                                GranaryRed.copy(alpha = 0.12f + 0.18f * pulseAlpha)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isSignaling) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                        contentDescription = null,
                        tint = if (isSignaling) GranaryRed else if (alarmSilenced) GranaryAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Báo động (LED nhấp nháy & Còi)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (isSignaling) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(GranaryRed.copy(alpha = pulseAlpha)),
                            )
                        }
                    }
                    Text(
                        text = when {
                            isSignaling -> "Đèn nhấp nháy & còi kêu theo nhịp"
                            alarmSilenced -> "Đã tắt tiếng (cảnh báo vẫn còn)"
                            alarmActive == false -> "Đang tắt • An toàn"
                            else -> "Chưa rõ trạng thái báo động"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isSignaling -> GranaryRed
                            alarmSilenced -> GranaryAmber
                            else -> GranarySlate
                        },
                        fontWeight = if (isSignaling || alarmSilenced) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onSilenceAlarm,
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSignaling) GranaryRed else MaterialTheme.colorScheme.primary,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("  Tắt báo động", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ModeTabButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selected) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = modifier,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    } else {
        TextButton(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = modifier,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActuatorControlRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isOn: Boolean,
    activeColor: Color,
    enabled: Boolean,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    showControls: Boolean = true,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isOn) activeColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isOn) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOn) activeColor else GranarySlate,
                    )
                }
            }
            if (showControls) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(
                    onClick = onTurnOn,
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (isOn) activeColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (isOn) Color.White else MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(" Bật", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onTurnOff,
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("Tắt", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ThresholdCard(
    current: AlertThresholds?, message: String?, busy: Boolean,
    onRead: () -> Unit, onSave: (AlertThresholds) -> Unit,
) {
    var editing by remember(current) { mutableStateOf(false) }
    var fields by remember(current) { mutableStateOf(List(6) { 0.0 }) }
    SectionCard {
        Text("Ngưỡng cảnh báo", style = MaterialTheme.typography.titleMedium)
        Text(message ?: "Ngưỡng được node xác nhận gần nhất.", style = MaterialTheme.typography.bodySmall)
        if (current != null) {
            Text("Nhiệt: ${current.tempHighC} / ${current.tempClearC} °C • Ẩm: ${current.humidityHighPct} / ${current.humidityClearPct} % • Gas: ${current.gasHighRaw} / ${current.gasClearRaw} (cảnh báo / hồi phục)")
        }
        Row {
            TextButton(onClick = { editing = false; onRead() }, enabled = !busy) { Text("Đọc từ node (Ping)") }
            TextButton(onClick = {
                if (current != null) {
                    fields = listOf(current.tempHighC, current.tempClearC, current.humidityHighPct, current.humidityClearPct, current.gasHighRaw.toDouble(), current.gasClearRaw.toDouble())
                    editing = true
                }
            }, enabled = !busy && current != null) { Text("Chỉnh sửa") }
        }
        if (editing && current != null) {
            Text("Quạt dùng chung ngưỡng nhiệt/ẩm; điều kiện ngoài trời có thể chặn quạt. Gas không bật quạt.", style = MaterialTheme.typography.bodySmall)
            Text("DHT đo nhiệt độ hợp lệ đến 80 °C; ngưỡng cảnh báo trên 80 °C sẽ không kích hoạt cảnh báo nhiệt.", style = MaterialTheme.typography.bodySmall)
            Text("Gas: ADC 12-bit, tối đa 4095.", style = MaterialTheme.typography.bodySmall)
            val labels = listOf("Nhiệt cảnh báo °C", "Nhiệt hồi phục °C", "Ẩm cảnh báo %", "Ẩm hồi phục %", "Gas cảnh báo", "Gas hồi phục")
            val editable = fields.indices.all { index ->
                val max = if (index < 4) 100.0 else 4095.0
                fields[index].isFinite() && fields[index] in 0.0..max && fields[index] % 1.0 == 0.0
            }
            labels.forEachIndexed { index, label ->
                val max = if (index < 4) 100 else 4095
                val value = fields[index]
                val needsAdjustment = !value.isFinite() || value !in 0.0..max.toDouble() || value % 1.0 != 0.0
                Text("$label: $value")
                if (needsAdjustment) {
                    Text("Giá trị cũ ngoài phạm vi hoặc không nguyên; hãy điều chỉnh trước khi gửi.", color = GranaryRed)
                    TextButton(onClick = {
                        val adjusted = if (value.isFinite()) value.coerceIn(0.0, max.toDouble()).roundToInt().toDouble() else 0.0
                        fields = fields.toMutableList().also { it[index] = adjusted }
                    }, enabled = !busy) { Text("Đặt $label về giá trị hợp lệ gần nhất") }
                }
                Slider(
                    value = if (value.isFinite()) value.coerceIn(0.0, max.toDouble()).toFloat() else 0f,
                    onValueChange = { newValue -> fields = fields.toMutableList().also { it[index] = newValue.roundToInt().toDouble() } },
                    valueRange = 0f..max.toFloat(), steps = if (max == 4095) 0 else max - 1, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                )
            }
            val parsed = if (editable) AlertThresholds(fields[0], fields[1], fields[2], fields[3], fields[4].toInt(), fields[5].toInt()) else null
            if (parsed?.valid() != true) Text("Nhiệt và ẩm 0..100, gas 0..4095; hồi phục phải nhỏ hơn cảnh báo.", color = GranaryRed)
            Button(onClick = { if (parsed != null) { editing = false; onSave(parsed) } }, enabled = !busy && parsed?.valid() == true) { Text("Gửi ngưỡng") }
        }
    }
}

@Composable
private fun FanMarginsCard(
    current: FanMargins?, message: String?, busy: Boolean,
    onRead: () -> Unit, onSave: (FanMargins) -> Unit,
) {
    var editing by remember(current) { mutableStateOf(false) }
    var fields by remember(current) { mutableStateOf(List(4) { "" }) }
    SectionCard {
        Text("Biên điều khiển quạt", style = MaterialTheme.typography.titleMedium)
        Text(message ?: "", style = MaterialTheme.typography.bodySmall)
        if (current != null) Text("Ẩm tuyệt đối bật / duy trì: ${current.fanAhOnGm3} / ${current.fanAhKeepGm3} g/m³ • Làm mát bật / duy trì: ${current.fanCoolOnC} / ${current.fanCoolKeepC} °C")
        Row {
            TextButton(onClick = { editing = false; onRead() }, enabled = !busy) { Text("Đọc từ node (Ping)") }
            TextButton(onClick = {
                if (current != null) {
                    fields = listOf(current.fanAhOnGm3, current.fanAhKeepGm3, current.fanCoolOnC, current.fanCoolKeepC).map { it.toString() }
                    editing = true
                }
            }, enabled = !busy && current != null) { Text("Chỉnh sửa") }
        }
        if (editing && current != null) {
            listOf("Ẩm tuyệt đối bật (g/m³)", "Ẩm tuyệt đối duy trì (g/m³)", "Làm mát bật (°C)", "Làm mát duy trì (°C)").forEachIndexed { index, label ->
                OutlinedTextField(value = fields[index], onValueChange = { value ->
                    fields = fields.toMutableList().also { it[index] = value }
                }, label = { Text(label) }, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            val numbers = fields.map { it.toDoubleOrNull() }
            val parsed = if (numbers.all { it != null }) FanMargins(numbers[0]!!, numbers[1]!!, numbers[2]!!, numbers[3]!!) else null
            if (parsed?.valid() != true) Text("Giá trị hữu hạn 0..20; mức duy trì không vượt mức bật.", color = GranaryRed)
            Button(onClick = { if (parsed != null) { editing = false; onSave(parsed) } }, enabled = !busy && parsed?.valid() == true) { Text("Gửi biên quạt") }
        }
    }
}

@Composable
private fun IntervalConfigCard(
    appliedIntervalSec: Int?,
    saving: Boolean,
    message: String?,
    success: Boolean,
    onUpdateInterval: (Int) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Chu kỳ gửi Telemetry",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = appliedIntervalSec?.let { "Đang áp dụng: $it giây (5–30s)" } ?: "Chu kỳ chưa xác định",
                        style = MaterialTheme.typography.labelSmall,
                        color = GranaryGreen,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            FilledTonalButton(
                onClick = { showDialog = true },
                enabled = !saving,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                Text(" Tùy chỉnh", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(5, 10, 15, 30).forEach { preset ->
                FilterChip(
                    selected = appliedIntervalSec == preset,
                    onClick = { onUpdateInterval(preset) },
                    enabled = !saving,
                    label = { Text("${preset}s") },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        message?.let { msg ->
            Spacer(modifier = Modifier.height(10.dp))
            InlineBanner(text = msg, color = if (success) GranaryGreen else GranaryRed)
        }
    }

    if (showDialog) {
        var text by remember(appliedIntervalSec) { mutableStateOf(appliedIntervalSec?.toString() ?: "") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Đổi chu kỳ gửi telemetry", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it; err = null },
                        label = { Text("Số giây (5 – 30)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                    )
                    err?.let { Text(it, color = GranaryRed, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val value = text.trim().toIntOrNull()
                        if (value == null || value !in 5..30) {
                            err = "Vui lòng nhập số nguyên từ 5 đến 30."
                        } else {
                            showDialog = false
                            onUpdateInterval(value)
                        }
                    },
                ) {
                    Text("Lưu & Gửi Node")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Hủy") }
            },
        )
    }
}

private fun fanStatusLabel(status: String?): String = when (status) {
    "idle" -> "Chờ (ổn định)"
    "on_humidity" -> "Đang hút ẩm"
    "on_temperature" -> "Đang làm mát"
    "blocked_outdoor_humid" -> "Chặn: ngoài trời ẩm hơn"
    "blocked_outdoor_warm" -> "Chặn: ngoài trời nóng hơn"
    "blocked_sensor_fault" -> "Tắt an toàn: lỗi cảm biến"
    "on_manual" -> "Bật thủ công"
    "off_manual" -> "Tắt thủ công"
    else -> status ?: "Chưa rõ"
}
