package com.chanhgroup.granaryiot.ui.nodedetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.chanhgroup.granaryiot.data.model.CommandDto
import com.chanhgroup.granaryiot.data.model.CommandPublishStatus
import com.chanhgroup.granaryiot.data.model.CommandResult
import com.chanhgroup.granaryiot.data.model.ControlCommandDto
import com.chanhgroup.granaryiot.data.model.NodeThresholdsDto
import com.chanhgroup.granaryiot.data.model.ThresholdValuesDto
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
                        Text(
                            text = "Chi tiết cảm biến & điều khiển",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        if (state.loading && state.latest == null && state.readings.isEmpty()) {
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

            item {
                SectionCard {
                    Text(
                        text = "Số liệu mới nhất",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val latest = state.latest
                    if (latest == null) {
                        Text("Chưa có dữ liệu telemetry.", color = GranarySlate)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DetailKpiTile(
                                icon = Icons.Default.Thermostat,
                                label = "Nhiệt độ",
                                value = "${"%.1f".format(latest.temperature)}°C",
                                accent = if (latest.temperatureHigh == true) GranaryRed else SensorTempColor,
                                modifier = Modifier.weight(1f),
                            )
                            DetailKpiTile(
                                icon = Icons.Default.WaterDrop,
                                label = "Độ ẩm",
                                value = "${"%.1f".format(latest.humidity)}%",
                                accent = SensorHumidityColor,
                                modifier = Modifier.weight(1f),
                            )
                            DetailKpiTile(
                                icon = Icons.Default.Air,
                                label = "Khí/Khói",
                                value = "${latest.gas.toInt()}",
                                accent = if (latest.gasHigh == true) GranaryRed else SensorGasColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            InfoTag(
                                text = "DHT: ${if (latest.sensorOk) "OK" else "LỖI"}",
                                color = if (latest.sensorOk) GranaryGreen else GranaryRed,
                            )
                            InfoTag(
                                text = "RSSI: ${latest.rssi.toInt()} dBm",
                                color = GranarySlate,
                            )
                            InfoTag(
                                text = "Uptime: ${latest.uptime.toInt()}s",
                                color = GranarySlate,
                            )
                        }
                        if (latest.mq2Ready == false) {
                            Spacer(modifier = Modifier.height(8.dp))
                            InlineBanner(
                                text = "MQ-2 đang làm nóng (WARMUP) — tạm bỏ qua báo động khí.",
                                color = GranaryAmber,
                            )
                        }
                        if (latest.gasHigh == true || latest.temperatureHigh == true) {
                            val flags = buildList {
                                if (latest.gasHigh == true) add("KHÍ/KHÓI CAO")
                                if (latest.temperatureHigh == true) add("QUÁ NHIỆT")
                            }.joinToString(" • ")
                            Spacer(modifier = Modifier.height(8.dp))
                            InlineBanner(
                                text = "CẢNH BÁO AN TOÀN: $flags",
                                color = GranaryRed,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Nhận lúc: ${TimeFormatter.formatLocal(latest.receivedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GranarySlate,
                        )
                    }
                }
            }

            item {
                SectionCard {
                    Text(
                        text = "Biểu đồ lịch sử",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HistoryRange.entries.forEach { range ->
                            FilterChip(
                                selected = state.selectedRange == range,
                                onClick = { viewModel.selectRange(range) },
                                label = { Text(range.label) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        readingsDesc = state.readings,
                        metric = state.selectedMetric,
                        thresholdsConfig = state.thresholds?.desired ?: ThresholdValuesDto(),
                    )
                    if (state.nextCursor != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = viewModel::loadMoreHistory,
                            enabled = !state.loadingMoreHistory,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (state.loadingMoreHistory) "Đang tải..." else "Tải thêm dữ liệu cũ hơn")
                        }
                    }
                }
            }

            item {
                ControlCard(
                    currentMode = state.latest?.mode ?: "auto",
                    currentFan = state.latest?.fan ?: 0,
                    currentBuzzer = state.latest?.buzzer ?: 0,
                    controlInFlight = state.controlInFlight,
                    activeCommand = state.activeControlCommand,
                    controlMessage = state.controlMessage,
                    onSendControl = viewModel::sendControl,
                )
            }

            item {
                ThresholdsCard(
                    thresholds = state.thresholds,
                    saving = state.savingThresholds,
                    message = state.thresholdsMessage,
                    onUpdateThresholds = viewModel::updateThresholds,
                )
            }

            item {
                PingCommandCard(
                    pingInFlight = state.pingInFlight,
                    command = state.activeCommand,
                    pingError = state.pingError,
                    onSendPing = viewModel::sendPing,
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
                    Text("  Xem cảnh báo của kho ${state.nodeId}")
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
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun InfoTag(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.1f),
    ) {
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
    currentFan: Int,
    currentBuzzer: Int,
    controlInFlight: Boolean,
    activeCommand: ControlCommandDto?,
    controlMessage: String?,
    onSendControl: (mode: String, fan: Int?, buzzer: Int?) -> Unit,
) {
    val isAuto = currentMode.equals("auto", ignoreCase = true)
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Điều khiển Quạt & Còi",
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

        // Segmented-style mode switch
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
                enabled = !controlInFlight,
                onClick = { onSendControl("auto", null, null) },
                modifier = Modifier.weight(1f),
            )
            ModeTabButton(
                label = "Thủ công (Manual)",
                selected = !isAuto,
                enabled = !controlInFlight,
                onClick = { onSendControl("manual", currentFan, currentBuzzer) },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Fan control row
        ActuatorControlRow(
            icon = Icons.Default.Air,
            title = "Quạt thông gió",
            isOn = currentFan == 1,
            activeColor = GranaryGreen,
            onLabel = "Bật",
            offLabel = "Tắt",
            enabled = !controlInFlight,
            onTurnOn = { onSendControl("manual", 1, null) },
            onTurnOff = { onSendControl("manual", 0, null) },
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Buzzer control row
        ActuatorControlRow(
            icon = if (currentBuzzer == 1) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
            title = "Còi báo động",
            isOn = currentBuzzer == 1,
            activeColor = GranaryRed,
            onLabel = "Bật",
            offLabel = "Tắt",
            enabled = !controlInFlight,
            onTurnOn = { onSendControl("manual", null, 1) },
            onTurnOff = { onSendControl("manual", null, 0) },
        )

        if (controlInFlight) {
            Spacer(modifier = Modifier.height(10.dp))
            InlineBanner(
                text = "Đang gửi lệnh và chờ node xác nhận (cmd_ack)...",
                color = GranaryAmber,
            )
        }

        controlMessage?.let { msg ->
            Spacer(modifier = Modifier.height(10.dp))
            val msgColor = when (activeCommand?.result) {
                "applied" -> GranaryGreen
                else -> GranaryRed
            }
            InlineBanner(text = msg, color = msgColor)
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
    isOn: Boolean,
    activeColor: Color,
    onLabel: String,
    offLabel: String,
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
                        text = if (isOn) "Đang BẬT" else "Đang TẮT",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOn) activeColor else GranarySlate,
                        fontWeight = if (isOn) FontWeight.Bold else FontWeight.Normal,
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
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(" $onLabel", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onTurnOff,
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(offLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ThresholdsCard(
    thresholds: NodeThresholdsDto?,
    saving: Boolean,
    message: String?,
    onUpdateThresholds: (humOn: Double, humOff: Double, tempAlarm: Double, gasAlarm: Int) -> Unit,
) {
    val desired = thresholds?.desired ?: ThresholdValuesDto()
    var showEditDialog by remember { mutableStateOf(false) }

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
                        Icons.Default.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Ngưỡng cảnh báo & quạt",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            FilledTonalButton(
                onClick = { showEditDialog = true },
                enabled = !saving,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                Text(" Sửa", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        val (syncText, syncColor) = when (thresholds?.syncStatus) {
            "applied" -> "Đã đồng bộ trên node (v${thresholds.appliedVersion ?: desired.version})" to GranaryGreen
            "pending" -> "Đang chờ node xác nhận (v${desired.version})" to GranaryAmber
            else -> "Ngưỡng mặc định firmware" to GranarySlate
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(syncColor),
            )
            Text(
                text = syncText,
                style = MaterialTheme.typography.labelSmall,
                color = syncColor,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThresholdMiniTile("Bật quạt", "${"%.0f".format(desired.humOn)}%", SensorHumidityColor, Modifier.weight(1f))
            ThresholdMiniTile("Tắt quạt", "${"%.0f".format(desired.humOff)}%", GranaryGreen, Modifier.weight(1f))
            ThresholdMiniTile("Quá nhiệt", "${"%.0f".format(desired.tempAlarm)}°C", SensorTempColor, Modifier.weight(1f))
            ThresholdMiniTile("Khí/Khói", "${desired.gasAlarm}", SensorGasColor, Modifier.weight(1f))
        }

        message?.let { msg ->
            Spacer(modifier = Modifier.height(10.dp))
            InlineBanner(
                text = msg,
                color = if (msg.startsWith("Đã gửi")) GranaryGreen else GranaryRed,
            )
        }
    }

    if (showEditDialog) {
        EditThresholdsDialog(
            initial = desired,
            onDismiss = { showEditDialog = false },
            onConfirm = { humOn, humOff, tempAlarm, gasAlarm ->
                showEditDialog = false
                onUpdateThresholds(humOn, humOff, tempAlarm, gasAlarm)
            },
        )
    }
}

@Composable
private fun ThresholdMiniTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = accent)
        }
    }
}

@Composable
private fun EditThresholdsDialog(
    initial: ThresholdValuesDto,
    onDismiss: () -> Unit,
    onConfirm: (humOn: Double, humOff: Double, tempAlarm: Double, gasAlarm: Int) -> Unit,
) {
    var humOnText by remember(initial) { mutableStateOf(initial.humOn.toString()) }
    var humOffText by remember(initial) { mutableStateOf(initial.humOff.toString()) }
    var tempAlarmText by remember(initial) { mutableStateOf(initial.tempAlarm.toString()) }
    var gasAlarmText by remember(initial) { mutableStateOf(initial.gasAlarm.toString()) }
    var inputError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cập nhật ngưỡng cảm biến", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = humOnText,
                    onValueChange = { humOnText = it },
                    label = { Text("Độ ẩm bật quạt (hum_on %)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = humOffText,
                    onValueChange = { humOffText = it },
                    label = { Text("Độ ẩm tắt quạt (hum_off %)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = tempAlarmText,
                    onValueChange = { tempAlarmText = it },
                    label = { Text("Ngưỡng quá nhiệt (°C)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = gasAlarmText,
                    onValueChange = { gasAlarmText = it },
                    label = { Text("Ngưỡng khí/khói (ADC)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                )
                inputError?.let { err ->
                    Text(err, color = GranaryRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val humOn = humOnText.trim().toDoubleOrNull()
                    val humOff = humOffText.trim().toDoubleOrNull()
                    val tempAlarm = tempAlarmText.trim().toDoubleOrNull()
                    val gasAlarm = gasAlarmText.trim().toIntOrNull()
                    if (humOn == null || humOff == null || tempAlarm == null || gasAlarm == null) {
                        inputError = "Vui lòng nhập đầy đủ số hợp lệ."
                    } else if (humOff >= humOn) {
                        inputError = "Độ ẩm tắt quạt phải nhỏ hơn độ ẩm bật quạt."
                    } else {
                        onConfirm(humOn, humOff, tempAlarm, gasAlarm)
                    }
                },
            ) {
                Text("Lưu & Gửi Node")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        },
    )
}

@Composable
private fun PingCommandCard(
    pingInFlight: Boolean,
    command: CommandDto?,
    pingError: String?,
    onSendPing: () -> Unit,
) {
    SectionCard {
        Text(
            text = "Kiểm tra kết nối Node (Mock Ping)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Gửi lệnh ping qua MQTT QoS 1 và chờ node phản hồi pong (tối đa 30s).",
            style = MaterialTheme.typography.bodySmall,
            color = GranarySlate,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onSendPing,
            enabled = !pingInFlight,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Icon(Icons.Default.NetworkPing, contentDescription = null)
            Text(if (pingInFlight) "  Đang chờ phản hồi..." else "  Gửi lệnh Ping")
        }

        pingError?.let { err ->
            Spacer(modifier = Modifier.height(8.dp))
            InlineBanner(text = err, color = GranaryRed)
        }

        command?.let { cmd ->
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Command ID: ${cmd.commandId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GranarySlate,
                    )
                    val pubColor = when (cmd.publishStatus) {
                        CommandPublishStatus.PUBLISHED -> GranaryGreen
                        CommandPublishStatus.PUBLISH_FAILED -> GranaryRed
                        else -> GranaryAmber
                    }
                    val resColor = when (cmd.result) {
                        CommandResult.PONG -> GranaryGreen
                        CommandResult.UNKNOWN -> GranaryRed
                        CommandResult.PENDING -> GranaryAmber
                    }
                    Text(
                        text = "Broker (publish_status): ${cmd.publishStatus.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = pubColor,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Node (result): ${cmd.result.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = resColor,
                        fontWeight = FontWeight.Bold,
                    )
                    cmd.respondedAt?.let {
                        Text(
                            text = "Thời điểm pong: ${TimeFormatter.formatLocal(it)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GranarySlate,
                        )
                    }
                }
            }
        }
    }
}
