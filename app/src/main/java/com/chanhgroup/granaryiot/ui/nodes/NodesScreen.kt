package com.chanhgroup.granaryiot.ui.nodes

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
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
import com.chanhgroup.granaryiot.core.time.TimeFormatter
import com.chanhgroup.granaryiot.data.model.NodeDashboardItem
import com.chanhgroup.granaryiot.ui.components.gasSummary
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
                                    .background(GranaryGreen),
                            )
                            Text(
                                text = "$username • Tự động làm mới 10s",
                                style = MaterialTheme.typography.labelSmall,
                                color = GranaryGreen,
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
                        val onlineCount = state.nodes.count { it.presence?.online == true }
                        val activeAlertNodes = state.nodes.filter { it.latestTelemetry?.alertActive == true }
                        val alertCount = activeAlertNodes.size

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

                            if (activeAlertNodes.isNotEmpty()) {
                                item(key = "active_alert_banner") {
                                    Surface(
                                        color = GranaryRed.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, GranaryRed.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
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
                                                    tint = GranaryRed,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Telemetry cuối báo cảnh báo tại: ${activeAlertNodes.joinToString(", ") { it.node.name }} (có thể đã cũ). Bấm để xem chi tiết →",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = GranaryRed,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            items(state.nodes, key = { it.node.nodeId }) { item ->
                                NodeCard(
                                    item = item,
                                    now = nowInstant,
                                    onClick = { onNodeClick(item.node.nodeId) },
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
            .background(Brush.linearGradient(colors = listOf(GranaryGreen, GranaryGreenDark)))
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
                    "$alertNodes kho đang có cảnh báo vượt ngưỡng"
                } else {
                    "Trạng thái cảnh báo theo telemetry gần nhất; có thể chưa xác định"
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
                HeroStatPill(label = "Tổng kho", value = "$totalNodes", modifier = Modifier.weight(1f))
                HeroStatPill(label = "Trực tuyến", value = "$onlineNodes", modifier = Modifier.weight(1f))
                HeroStatPill(label = "Cảnh báo", value = "$alertNodes", modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.16f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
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
    item: NodeDashboardItem,
    now: Instant,
    onClick: () -> Unit,
) {
    val latest = item.latestTelemetry
    val presence = item.presence
    val isAlarm = latest != null && (latest.alertActive || latest.buzzerOn || latest.ledOn)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isAlarm) 1.5.dp else 1.dp,
            color = if (isAlarm) GranaryRed.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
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
                            text = item.node.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = listOfNotNull(item.node.nodeId, item.node.description).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                PresenceBadge(online = presence?.online, observed = presence?.observed == true)
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (latest == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Không có hoặc không đọc được telemetry; trạng thái chưa xác định.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GranarySlate,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                if (isAlarm) {
                    AlertInlineTag(
                        text = "Báo động đang kích hoạt: Đèn LED nhấp nháy & còi theo nhịp.",
                        color = GranaryRed,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (latest.outdoorTemperatureC == null) {
                    AlertInlineTag(
                        text = "Cảm biến ngoài trời (DHT22) chưa có dữ liệu hoặc đang lỗi.",
                        color = GranaryAmber,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SensorKpiTile(
                        icon = Icons.Default.Thermostat,
                        label = "Trong kho",
                        value = "${"%.1f".format(latest.temperatureC)}°C",
                        accent = if (latest.temperatureC >= 35.0) GranaryRed else SensorTempColor,
                        modifier = Modifier.weight(1f),
                    )
                    SensorKpiTile(
                        icon = Icons.Default.WaterDrop,
                        label = "Độ ẩm kho",
                        value = "${"%.1f".format(latest.humidityPct)}%",
                        accent = if (latest.humidityPct >= 75.0) GranaryRed else SensorHumidityColor,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SensorKpiTile(
                        icon = Icons.Default.WbSunny,
                        label = "Ngoài trời",
                        value = if (latest.outdoorTemperatureC != null && latest.outdoorHumidityPct != null) {
                            "${"%.0f".format(latest.outdoorTemperatureC)}°/${"%.0f".format(latest.outdoorHumidityPct)}%"
                        } else {
                            "--"
                        },
                        accent = SensorGasColor,
                        modifier = Modifier.weight(1f),
                    )
                    SensorKpiTile(
                        icon = Icons.Default.Air,
                        label = "Khí gas (ADC)",
                        value = latest.gasRaw?.takeIf { it in 0..4095 }?.toString() ?: "--",
                        accent = if (latest.gasAlertActive == true) GranaryRed else SensorGasColor,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(gasSummary(latest), style = MaterialTheme.typography.bodySmall, color = if (latest.gasAlertActive == true) GranaryRed else GranarySlate)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ActuatorMiniChip(
                            icon = Icons.Default.Air,
                            label = if (latest.fanOn) "Quạt BẬT" else "Quạt TẮT",
                            active = latest.fanOn,
                            activeColor = GranaryGreen,
                        )
                        BlinkingAlarmChip(active = isAlarm)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "${(latest.fanMode ?: "auto").uppercase()} • ${latest.intervalSec}s",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Telemetry cuối (có thể đã cũ): ${TimeFormatter.formatRelative(latest.receivedAt, now)} • ${TimeFormatter.formatLocal(latest.receivedAt)}",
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
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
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
private fun BlinkingAlarmChip(active: Boolean) {
    if (!active) {
        ActuatorMiniChip(
            icon = Icons.Default.NotificationsOff,
            label = "Báo động TẮT",
            active = false,
            activeColor = GranarySlate,
        )
        return
    }
    val infiniteTransition = rememberInfiniteTransition(label = "alarm_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "alarm_alpha",
    )
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = GranaryRed.copy(alpha = 0.14f + 0.14f * pulseAlpha),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(GranaryRed.copy(alpha = pulseAlpha)),
            )
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = GranaryRed,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "BÁO ĐỘNG",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = GranaryRed,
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
    Surface(shape = RoundedCornerShape(10.dp), color = bg) {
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
            Icon(Icons.Default.Warning, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color)
        }
    }
}

@Composable
private fun PresenceBadge(online: Boolean?, observed: Boolean) {
    val (label, color) = when {
        !observed || online == null -> "Chưa rõ" to GranarySlate
        online -> "Online" to GranaryGreen
        else -> "Offline" to GranaryRed
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.13f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = label,
                color = color,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
