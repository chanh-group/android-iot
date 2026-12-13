package com.chanhgroup.granaryiot.ui.nodes

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.core.network.WsConnectionState
import com.chanhgroup.granaryiot.core.time.TimeFormatter
import com.chanhgroup.granaryiot.data.model.FreshnessStatus
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.ui.theme.GranaryAmber
import com.chanhgroup.granaryiot.ui.theme.GranaryGreen
import com.chanhgroup.granaryiot.ui.theme.GranaryRed
import com.chanhgroup.granaryiot.ui.theme.GranarySlate
import kotlinx.coroutines.delay
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodesScreen(
    username: String,
    viewModel: NodesViewModel,
    onNodeClick: (String) -> Unit,
    onOpenAlerts: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    var nowInstant by remember { mutableStateOf(Instant.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000L)
            nowInstant = Instant.now()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Giám sát Kho", fontWeight = FontWeight.Bold)
                        Text(
                            text = "$username • ${wsLabel(state.wsState)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = wsColor(state.wsState),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.refreshing) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                    }
                    IconButton(onClick = { viewModel.logout(onLoggedOut) }) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Đăng xuất")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            state.latestAlertBanner?.let { alert ->
                Surface(
                    color = if (alert.status == "resolved") GranaryGreen.copy(alpha = 0.12f) else GranaryRed.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAlerts),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (alert.status == "resolved") GranaryGreen else GranaryRed,
                            )
                            Text(
                                text = " [${alert.nodeId}] ${alert.type}: ${alert.status.uppercase()}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        TextButton(onClick = viewModel::dismissAlertBanner) {
                            Text("Đóng")
                        }
                    }
                }
            }

            state.errorMessage?.let { err ->
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            when {
                state.loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.nodes.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Chưa có kho nào được gán quyền cho tài khoản này.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    PullToRefreshBox(
                        isRefreshing = state.refreshing,
                        onRefresh = viewModel::refresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(state.nodes, key = { it.nodeId }) { node ->
                                NodeCard(
                                    node = node,
                                    now = nowInstant,
                                    onClick = { onNodeClick(node.nodeId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeCard(
    node: NodeSummaryDto,
    now: Instant,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.name ?: node.nodeId,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = listOfNotNull(node.nodeId, node.location).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConnectionStatusBadge(node.connectionStatus)
                    FreshnessBadge(node.freshness)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val latest = node.latest
            if (latest == null) {
                Text(
                    text = "Chưa nhận được bản tin telemetry nào.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GranarySlate,
                )
            } else {
                if (!latest.sensorOk) {
                    Text(
                        text = "Cảnh báo: Cảm biến DHT báo lỗi (sensorOk = false)",
                        color = GranaryRed,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                if (latest.mq2Ready == false) {
                    Text(
                        text = "Cảm biến khí MQ-2 đang làm nóng (WARMUP 60s)...",
                        color = GranaryAmber,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                if (latest.gasHigh == true || latest.temperatureHigh == true) {
                    val reasons = buildList {
                        if (latest.gasHigh == true) add("Khí/Khói vượt ngưỡng")
                        if (latest.temperatureHigh == true) add("Nhiệt độ vượt ngưỡng")
                    }.joinToString(" • ")
                    Text(
                        text = "NGUY HIỂM: $reasons",
                        color = GranaryRed,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricItem(label = "Nhiệt độ", value = "${"%.1f".format(latest.temperature)} °C")
                    MetricItem(label = "Độ ẩm KK", value = "${"%.1f".format(latest.humidity)} %")
                    MetricItem(label = "Khí / Khói", value = "${latest.gas.toInt()}")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Quạt: ${if (latest.fan == 1) "BẬT" else "TẮT"} • Buzzer: ${if (latest.buzzer == 1) "KÊU" else "TẮT"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "${latest.mode} / ${latest.state}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (latest.state == "ALARM") GranaryRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Cập nhật: ${TimeFormatter.formatRelative(latest.receivedAt, now)} (${TimeFormatter.formatLocal(latest.receivedAt)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = GranarySlate,
                )
            }
        }
    }
}

@Composable
private fun MetricItem(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ConnectionStatusBadge(status: String?) {
    if (status != "online" && status != "offline") return
    val (label, color) = if (status == "online") "Online" to GranaryGreen else "Offline" to GranaryRed
    AssistChip(
        onClick = {},
        enabled = false,
        label = { Text(label, color = color, style = MaterialTheme.typography.labelSmall) },
        colors = AssistChipDefaults.assistChipColors(disabledContainerColor = color.copy(alpha = 0.12f)),
    )
}

@Composable
private fun FreshnessBadge(status: FreshnessStatus) {
    val (label, color) = when (status) {
        FreshnessStatus.FRESH -> "Mới" to GranaryGreen
        FreshnessStatus.STALE -> "Cũ >30s" to GranaryAmber
        FreshnessStatus.UNKNOWN -> "Chờ MQTT" to GranarySlate
        FreshnessStatus.NO_TELEMETRY -> "Chưa có dữ liệu" to GranarySlate
    }
    AssistChip(
        onClick = {},
        enabled = false,
        label = { Text(label, color = color, style = MaterialTheme.typography.labelSmall) },
        colors = AssistChipDefaults.assistChipColors(disabledContainerColor = color.copy(alpha = 0.12f)),
    )
}

private fun wsLabel(state: WsConnectionState): String = when (state) {
    WsConnectionState.CONNECTED -> "Realtime trực tuyến"
    WsConnectionState.CONNECTING -> "Đang kết nối WS..."
    WsConnectionState.RECONNECTING -> "Đang kết nối lại..."
    WsConnectionState.DISCONNECTED -> "Ngoại tuyến"
}

private fun wsColor(state: WsConnectionState): Color = when (state) {
    WsConnectionState.CONNECTED -> GranaryGreen
    WsConnectionState.CONNECTING, WsConnectionState.RECONNECTING -> GranaryAmber
    WsConnectionState.DISCONNECTED -> GranarySlate
}
