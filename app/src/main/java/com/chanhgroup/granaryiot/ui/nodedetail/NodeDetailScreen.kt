package com.chanhgroup.granaryiot.ui.nodedetail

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeDetailScreen(
    viewModel: NodeDetailViewModel,
    onViewNodeAlerts: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chi tiết: ${state.nodeId}", fontWeight = FontWeight.Bold) },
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
                    Text(err, color = GranaryRed, style = MaterialTheme.typography.bodySmall)
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Số liệu mới nhất",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val latest = state.latest
                        if (latest == null) {
                            Text("Chưa có dữ liệu telemetry.", color = GranarySlate)
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                DetailStat("Nhiệt độ", "${"%.1f".format(latest.temperature)} °C")
                                DetailStat("Độ ẩm KK", "${"%.1f".format(latest.humidity)} %")
                                DetailStat("Khí / Khói", "${latest.gas.toInt()}")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Quạt: ${if (latest.fan == 1) "BẬT" else "TẮT"} • Buzzer: ${if (latest.buzzer == 1) "KÊU" else "TẮT"} • ${latest.mode}/${latest.state}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "DHT: ${if (latest.sensorOk) "OK" else "LỖI"} • RSSI: ${latest.rssi.toInt()} dBm • Uptime: ${latest.uptime.toInt()}s",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (latest.sensorOk) GranarySlate else GranaryRed,
                            )
                            if (latest.mq2Ready == false) {
                                Text(
                                    text = "MQ-2 đang làm nóng (WARMUP) — tạm bỏ qua báo động khí.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GranaryAmber,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            if (latest.gasHigh == true || latest.temperatureHigh == true) {
                                val flags = buildList {
                                    if (latest.gasHigh == true) add("KHÍ/KHÓI CAO")
                                    if (latest.temperatureHigh == true) add("QUÁ NHIỆT")
                                }.joinToString(" • ")
                                Text(
                                    text = "CẢNH BÁO AN TOÀN: $flags",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GranaryRed,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = "Nhận lúc: ${TimeFormatter.formatLocal(latest.receivedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GranarySlate,
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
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
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = viewModel::loadMoreHistory,
                                enabled = !state.loadingMoreHistory,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (state.loadingMoreHistory) "Đang tải..." else "Tải thêm dữ liệu cũ hơn")
                            }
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
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null)
                    Text("  Xem cảnh báo của kho ${state.nodeId}")
                }
            }
        }
    }
}

@Composable
private fun PingCommandCard(
    pingInFlight: Boolean,
    command: CommandDto?,
    pingError: String?,
    onSendPing: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.NetworkPing, contentDescription = null)
                Text(if (pingInFlight) "  Đang chờ phản hồi..." else "  Gửi lệnh Ping")
            }

            pingError?.let { err ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(err, color = GranaryRed, style = MaterialTheme.typography.bodySmall)
            }

            command?.let { cmd ->
                Spacer(modifier = Modifier.height(10.dp))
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
                    text = "Gửi Broker (publish_status): ${cmd.publishStatus.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = pubColor,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Phản hồi Node (result): ${cmd.result.name}",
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Điều khiển Quạt & Còi",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Chế độ hiện tại: ${currentMode.uppercase()} • Quạt: ${if (currentFan == 1) "BẬT" else "TẮT"} • Còi: ${if (currentBuzzer == 1) "KÊU" else "TẮT"}",
                style = MaterialTheme.typography.bodySmall,
                color = GranarySlate,
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = currentMode.equals("auto", ignoreCase = true),
                    onClick = { onSendControl("auto", null, null) },
                    enabled = !controlInFlight,
                    label = { Text("Tự động (Auto)") },
                )
                FilterChip(
                    selected = currentMode.equals("manual", ignoreCase = true),
                    onClick = { onSendControl("manual", currentFan, currentBuzzer) },
                    enabled = !controlInFlight,
                    label = { Text("Thủ công (Manual)") },
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onSendControl("manual", 1, null) },
                    enabled = !controlInFlight,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Bật quạt")
                }
                OutlinedButton(
                    onClick = { onSendControl("manual", 0, null) },
                    enabled = !controlInFlight,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Tắt quạt")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onSendControl("manual", null, 1) },
                    enabled = !controlInFlight,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Bật còi")
                }
                OutlinedButton(
                    onClick = { onSendControl("manual", null, 0) },
                    enabled = !controlInFlight,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Tắt còi")
                }
            }

            if (controlInFlight) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Đang gửi lệnh và chờ node xác nhận (cmd_ack)...",
                    style = MaterialTheme.typography.bodySmall,
                    color = GranaryAmber,
                )
            }

            controlMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                val msgColor = when (activeCommand?.result) {
                    "applied" -> GranaryGreen
                    "rejected", "unknown" -> GranaryRed
                    else -> GranaryRed
                }
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = msgColor,
                    fontWeight = FontWeight.Medium,
                )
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tune, contentDescription = null)
                    Text(
                        text = "  Ngưỡng cảnh báo & quạt",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(
                    onClick = { showEditDialog = true },
                    enabled = !saving,
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Text(" Sửa")
                }
            }

            val syncText = when (thresholds?.syncStatus) {
                "applied" -> "Đã đồng bộ trên node (v${thresholds.appliedVersion ?: desired.version})"
                "pending" -> "Đang chờ node xác nhận (v${desired.version})"
                else -> "Ngưỡng mặc định firmware"
            }
            val syncColor = when (thresholds?.syncStatus) {
                "applied" -> GranaryGreen
                "pending" -> GranaryAmber
                else -> GranarySlate
            }
            Text(
                text = syncText,
                style = MaterialTheme.typography.labelSmall,
                color = syncColor,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DetailStat("Bật quạt", "${"%.0f".format(desired.humOn)}%")
                DetailStat("Tắt quạt", "${"%.0f".format(desired.humOff)}%")
                DetailStat("Quá nhiệt", "${"%.0f".format(desired.tempAlarm)}°C")
                DetailStat("Khí/Khói", "${desired.gasAlarm}")
            }

            message?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (msg.startsWith("Đã gửi")) GranaryGreen else GranaryRed,
                )
            }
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
        title = { Text("Cập nhật ngưỡng cảm biến") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = humOnText,
                    onValueChange = { humOnText = it },
                    label = { Text("Độ ẩm bật quạt (hum_on %)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = humOffText,
                    onValueChange = { humOffText = it },
                    label = { Text("Độ ẩm tắt quạt (hum_off %)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = tempAlarmText,
                    onValueChange = { tempAlarmText = it },
                    label = { Text("Ngưỡng quá nhiệt (°C)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = gasAlarmText,
                    onValueChange = { gasAlarmText = it },
                    label = { Text("Ngưỡng khí/khói (ADC)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
private fun DetailStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = GranarySlate)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
