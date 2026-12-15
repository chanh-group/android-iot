package com.chanhgroup.granaryiot.ui.nodes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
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
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.core.network.WsConnectionState
import com.chanhgroup.granaryiot.core.time.TimeFormatter
import com.chanhgroup.granaryiot.data.model.FreshnessStatus
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.ui.theme.GranaryAmber
import com.chanhgroup.granaryiot.ui.theme.GranaryGreen
import com.chanhgroup.granaryiot.ui.theme.GranaryGreenDark
import com.chanhgroup.granaryiot.ui.theme.GranaryRed
import com.chanhgroup.granaryiot.ui.theme.GranarySlate
import com.chanhgroup.granaryiot.ui.theme.SensorGasColor
import com.chanhgroup.granaryiot.ui.theme.SensorHumidityColor
import com.chanhgroup.granaryiot.ui.theme.SensorTempColor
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text(
                            text = "Giám sát Kho",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(wsColor(state.wsState)),
                            )
                            Text(
                                text = "$username • ${wsLabel(state.wsState)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = wsColor(state.wsState),
                                fontWeight = FontWeight.Medium,
                            )
                        }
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
                val bannerColor = if (alert.status == "resolved") GranaryGreen else GranaryRed
                Surface(
                    color = bannerColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable(onClick = onOpenAlerts),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                                tint = bannerColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "[${alert.nodeId}] ${alert.type}: ${alert.status.uppercase()}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = bannerColor,
                            )
                        }
                        TextButton(onClick = viewModel::dismissAlertBanner) {
                            Text("Đóng", color = bannerColor)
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
                        val onlineCount = state.nodes.count { it.connectionStatus == "online" }
                        val alertCount = state.nodes.count {
                            it.latest?.gasHigh == true ||
                                it.latest?.temperatureHigh == true ||
                                it.latest?.state == "ALARM" ||
                                it.latest?.sensorOk == false
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            item(key = "overview_hero") {
                                OverviewHeroBanner(
                                    totalNodes = state.nodes.size,
                                    onlineNodes = onlineCount,
                                    alertNodes = alertCount,
                                )
                            }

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
private fun OverviewHeroBanner(
    totalNodes: Int,
    onlineNodes: Int,
    alertNodes: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(GranaryGreen, GranaryGreenDark),
                ),
            )
            .padding(18.dp),
    ) {
        Column {
            Text(
                text = "Tổng quan hệ thống kho",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (alertNodes > 0) {
                    "$alertNodes kho cần chú ý ngay"
                } else {
                    "Tất cả kho hoạt động ổn định"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroStatPill(
                    label = "Tổng kho",
                    value = "$totalNodes",
                    modifier = Modifier.weight(1f),
                )
                HeroStatPill(
                    label = "Trực tuyến",
                    value = "$onlineNodes",
                    modifier = Modifier.weight(1f),
                )
                HeroStatPill(
                    label = "Cảnh báo",
                    value = "$alertNodes",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeroStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.16f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun NodeCard(
    node: NodeSummaryDto,
    now: Instant,
    onClick: () -> Unit,
) {
    val latest = node.latest
    val isDanger = latest?.gasHigh == true || latest?.temperatureHigh == true || latest?.state == "ALARM"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isDanger) 1.5.dp else 1.dp,
            color = if (isDanger) GranaryRed.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warehouse,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = node.name ?: node.nodeId,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = listOfNotNull(node.nodeId, node.location).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConnectionStatusBadge(node.connectionStatus)
                    FreshnessBadge(node.freshness)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (latest == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Chưa nhận được bản tin telemetry nào.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GranarySlate,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                if (!latest.sensorOk) {
                    AlertInlineTag(
                        text = "Cảm biến DHT báo lỗi (sensorOk = false)",
                        color = GranaryRed,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (latest.mq2Ready == false) {
                    AlertInlineTag(
                        text = "Cảm biến khí MQ-2 đang làm nóng (WARMUP 60s)...",
                        color = GranaryAmber,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (latest.gasHigh == true || latest.temperatureHigh == true) {
                    val reasons = buildList {
                        if (latest.gasHigh == true) add("Khí/Khói vượt ngưỡng")
                        if (latest.temperatureHigh == true) add("Nhiệt độ vượt ngưỡng")
                    }.joinToString(" • ")
                    AlertInlineTag(
                        text = "NGUY HIỂM: $reasons",
                        color = GranaryRed,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // 3 color-coded sensor KPI tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SensorKpiTile(
                        icon = Icons.Default.Thermostat,
                        label = "Nhiệt độ",
                        value = "${"%.1f".format(latest.temperature)}°C",
                        accent = if (latest.temperatureHigh == true) GranaryRed else SensorTempColor,
                        modifier = Modifier.weight(1f),
                    )
                    SensorKpiTile(
                        icon = Icons.Default.WaterDrop,
                        label = "Độ ẩm",
                        value = "${"%.1f".format(latest.humidity)}%",
                        accent = SensorHumidityColor,
                        modifier = Modifier.weight(1f),
                    )
                    SensorKpiTile(
                        icon = Icons.Default.Air,
                        label = "Khí/Khói",
                        value = "${latest.gas.toInt()}",
                        accent = if (latest.gasHigh == true) GranaryRed else SensorGasColor,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Actuator status strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActuatorMiniChip(
                            icon = Icons.Default.Air,
                            label = if (latest.fan == 1) "Quạt BẬT" else "Quạt TẮT",
                            active = latest.fan == 1,
                            activeColor = GranaryGreen,
                        )
                        ActuatorMiniChip(
                            icon = Icons.Default.NotificationsActive,
                            label = if (latest.buzzer == 1) "Còi KÊU" else "Còi TẮT",
                            active = latest.buzzer == 1,
                            activeColor = GranaryRed,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (latest.state == "ALARM") {
                            GranaryRed.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ) {
                        Text(
                            text = "${latest.mode.uppercase()} • ${latest.state}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (latest.state == "ALARM") GranaryRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Cập nhật: ${TimeFormatter.formatRelative(latest.receivedAt, now)} • ${TimeFormatter.formatLocal(latest.receivedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GranarySlate,
                )
            }
        }
    }
}

@Composable
private fun SensorKpiTile(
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
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ActuatorMiniChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
) {
    val bg = if (active) activeColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = fg,
            )
        }
    }
}

@Composable
private fun AlertInlineTag(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = color,
            )
        }
    }
}

@Composable
private fun ConnectionStatusBadge(status: String?) {
    if (status != "online" && status != "offline") return
    val (label, color) = if (status == "online") "Online" to GranaryGreen else "Offline" to GranaryRed
    StatusPill(label = label, color = color, showDot = true)
}

@Composable
private fun FreshnessBadge(status: FreshnessStatus) {
    val (label, color) = when (status) {
        FreshnessStatus.FRESH -> "Mới" to GranaryGreen
        FreshnessStatus.STALE -> "Cũ >30s" to GranaryAmber
        FreshnessStatus.UNKNOWN -> "Chờ MQTT" to GranarySlate
        FreshnessStatus.NO_TELEMETRY -> "Trống" to GranarySlate
    }
    StatusPill(label = label, color = color, showDot = false)
}

@Composable
private fun StatusPill(label: String, color: Color, showDot: Boolean) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.13f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color),
                )
            }
            Text(
                text = label,
                color = color,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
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
