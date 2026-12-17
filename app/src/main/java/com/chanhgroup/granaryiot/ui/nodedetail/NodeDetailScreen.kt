package com.chanhgroup.granaryiot.ui.nodedetail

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
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.NetworkPing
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import java.time.Instant
import java.time.ZoneId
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.core.time.TimeFormatter
import com.chanhgroup.granaryiot.ui.components.TelemetryLineChart
import com.chanhgroup.granaryiot.ui.components.TelemetryMetric
import com.chanhgroup.granaryiot.ui.theme.GranaryAmber
import com.chanhgroup.granaryiot.ui.theme.GranaryGreen
import com.chanhgroup.granaryiot.ui.theme.GranaryRed
import com.chanhgroup.granaryiot.ui.theme.GranarySlate
import com.chanhgroup.granaryiot.ui.theme.SensorGasColor
import com.chanhgroup.granaryiot.ui.theme.SensorHumidityColor
import com.chanhgroup.granaryiot.ui.theme.SensorTempColor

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
                        text = "Cảm biến Trong kho & Ngoài trời",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val latest = state.latest
                    if (latest == null) {
                        Text("Chưa có dữ liệu telemetry trong khoảng thời gian này.", color = GranarySlate)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DetailKpiTile(
                                icon = Icons.Default.Thermostat,
                                label = "Nhiệt độ kho",
                                value = "${"%.1f".format(latest.temperatureC)}°C",
                                accent = if (latest.temperatureC >= 35.0) GranaryRed else SensorTempColor,
                                modifier = Modifier.weight(1f),
                            )
                            DetailKpiTile(
                                icon = Icons.Default.WaterDrop,
                                label = "Độ ẩm kho",
                                value = "${"%.1f".format(latest.humidityPct)}%",
                                accent = if (latest.humidityPct >= 75.0) GranaryRed else SensorHumidityColor,
                                modifier = Modifier.weight(1f),
                            )
                            DetailKpiTile(
                                icon = Icons.Default.Air,
                                label = "AH trong kho",
                                value = latest.indoorAbsoluteHumidityGm3?.let { "${"%.1f".format(it)} g/m³" } ?: "--",
                                accent = GranaryGreen,
                                modifier = Modifier.weight(1f),
                            )
                        }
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
                            DetailKpiTile(
                                icon = Icons.Default.Air,
                                label = "AH ngoài trời",
                                value = latest.outdoorAbsoluteHumidityGm3?.let { "${"%.1f".format(it)} g/m³" } ?: "--",
                                accent = GranarySlate,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            InfoTag(
                                text = "Quạt: ${fanStatusLabel(latest.fanStatus)}",
                                color = if (latest.fanOn) GranaryGreen else GranarySlate,
                            )
                            InfoTag(
                                text = "Còi: ${if (latest.buzzerOn) "KÊU" else "TẮT"}",
                                color = if (latest.buzzerOn) GranaryRed else GranarySlate,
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
                        if (latest.alertActive) {
                            Spacer(modifier = Modifier.height(8.dp))
                            InlineBanner(
                                text = "CẢNH BÁO: Kho đang vượt ngưỡng nhiệt độ (≥35°C) hoặc độ ẩm (≥75%)!",
                                color = GranaryRed,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Nhận lúc: ${TimeFormatter.formatLocal(latest.receivedAt)} (seq #${latest.seq})",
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
                            label = { Text(state.customRange?.label ?: "Tùy chọn") },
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
                    TelemetryLineChart(
                        telemetryAsc = state.telemetryAsc,
                        metric = state.selectedMetric,
                    )
                }

                if (showDateRangePicker) {
                    val pickerState = rememberDateRangePickerState()
                    val fmt = remember { DateTimeFormatter.ofPattern("dd/MM").withZone(ZoneId.systemDefault()) }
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
                                        val startInstant = Instant.ofEpochMilli(startMs)
                                        val endInstant = Instant.ofEpochMilli(endMs + 86_399_000L)
                                        val label = "${fmt.format(startInstant)}–${fmt.format(Instant.ofEpochMilli(endMs))}"
                                        rangeValidationError = viewModel.selectCustomRange(startInstant, endInstant, label)
                                    }
                                    showDateRangePicker = false
                                },
                            ) { Text("Áp dụng") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDateRangePicker = false }) { Text("Hủy") }
                        },
                    ) {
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

            // Actuator Control Card (Fan Auto/Manual + LED + Ping)
            item {
                ControlCard(
                    currentMode = state.latest?.fanMode ?: state.presence?.fanMode ?: "auto",
                    currentFanOn = state.latest?.fanOn == true,
                    currentFanStatus = state.latest?.fanStatus,
                    currentLedOn = state.latest?.ledOn == true,
                    inFlight = state.commandInFlight,
                    message = state.commandMessage,
                    success = state.commandSuccess,
                    onSetFanAuto = viewModel::sendFanAuto,
                    onSetFanManual = viewModel::sendFanManual,
                    onSetLed = viewModel::sendLed,
                    onPing = viewModel::sendPing,
                )
            }

            // Telemetry Interval Config Card (5..30s)
            item {
                IntervalConfigCard(
                    appliedIntervalSec = state.latest?.intervalSec ?: state.presence?.intervalSec ?: 10,
                    saving = state.savingConfig,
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
    currentMode: String,
    currentFanOn: Boolean,
    currentFanStatus: String?,
    currentLedOn: Boolean,
    inFlight: Boolean,
    message: String?,
    success: Boolean,
    onSetFanAuto: () -> Unit,
    onSetFanManual: (Boolean) -> Unit,
    onSetLed: (Boolean) -> Unit,
    onPing: () -> Unit,
) {
    val isAuto = currentMode.equals("auto", ignoreCase = true)
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Điều khiển Quạt & Đèn LED",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isAuto) GranaryGreen.copy(alpha = 0.13f) else GranaryAmber.copy(alpha = 0.15f),
            ) {
                Text(
                    text = if (isAuto) "TỰ ĐỘNG" else "THỦ CÔNG",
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
                enabled = !inFlight,
                onClick = onSetFanAuto,
                modifier = Modifier.weight(1f),
            )
            ModeTabButton(
                label = "Thủ công (Manual)",
                selected = !isAuto,
                enabled = !inFlight,
                onClick = { onSetFanManual(currentFanOn) },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        ActuatorControlRow(
            icon = Icons.Default.Air,
            title = "Quạt hút xả",
            subtitle = "${if (currentFanOn) "Đang BẬT" else "Đang TẮT"} • ${fanStatusLabel(currentFanStatus)}",
            isOn = currentFanOn,
            activeColor = GranaryGreen,
            enabled = !inFlight,
            onTurnOn = { onSetFanManual(true) },
            onTurnOff = { onSetFanManual(false) },
        )

        Spacer(modifier = Modifier.height(8.dp))

        ActuatorControlRow(
            icon = Icons.Default.Lightbulb,
            title = "Đèn LED trạng thái",
            subtitle = if (currentLedOn) "Đang BẬT" else "Đang TẮT",
            isOn = currentLedOn,
            activeColor = GranaryAmber,
            enabled = !inFlight,
            onTurnOn = { onSetLed(true) },
            onTurnOff = { onSetLed(false) },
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
            InlineBanner(text = "Đang gửi lệnh tới node...", color = GranaryAmber)
        }

        message?.let { msg ->
            Spacer(modifier = Modifier.height(10.dp))
            InlineBanner(text = msg, color = if (success) GranaryGreen else GranaryRed)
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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
private fun IntervalConfigCard(
    appliedIntervalSec: Int,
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
                        text = "Đang áp dụng: ${appliedIntervalSec} giây (5–30s)",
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
        var text by remember(appliedIntervalSec) { mutableStateOf(appliedIntervalSec.toString()) }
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
