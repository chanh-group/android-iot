package com.chanhgroup.granaryiot.ui.alerts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.core.time.TimeFormatter
import com.chanhgroup.granaryiot.ui.theme.GranaryAmber
import com.chanhgroup.granaryiot.ui.theme.GranaryGreen
import com.chanhgroup.granaryiot.ui.theme.GranaryRed
import com.chanhgroup.granaryiot.ui.theme.GranarySlate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
    viewModel: AlertsViewModel,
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
                    Text(
                        text = "Lịch sử Cảnh báo",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlertSeverityFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.selectedSeverity == filter,
                        onClick = { viewModel.selectSeverity(filter) },
                        label = { Text(filter.label) },
                    )
                }
            }

            if (state.availableNodes.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.selectedNodeId == null,
                        onClick = { viewModel.selectNodeFilter(null) },
                        label = { Text("Mọi kho") },
                    )
                    state.availableNodes.forEach { node ->
                        FilterChip(
                            selected = state.selectedNodeId == node.nodeId,
                            onClick = { viewModel.selectNodeFilter(node.nodeId) },
                            label = { Text(node.name) },
                        )
                    }
                }
            }

            state.errorMessage?.let { err ->
                Text(
                    text = err,
                    color = GranaryRed,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            val items = state.visibleItems
            when {
                state.loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Không có cảnh báo nào.", color = GranarySlate)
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
                            items(items, key = { it.alert.id }) { item ->
                                AlertCard(item = item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertCard(item: AlertListItem) {
    val alert = item.alert
    val (severityLabel, statusColor) = when (alert.severity) {
        "error" -> "LỖI CẢM BIẾN" to GranaryRed
        "warning" -> "VƯỢT NGƯỠNG" to GranaryAmber
        "info" -> "HỒI PHỤC" to GranaryGreen
        else -> alert.severity.uppercase() to GranarySlate
    }
    val (typeTitle, typeIcon) = when (alert.type) {
        "temp_high" -> "Nhiệt độ cao" to Icons.Default.Thermostat
        "humidity_high" -> "Độ ẩm cao" to Icons.Default.WaterDrop
        "gas_high" -> "Nồng độ khí gas cao" to Icons.Default.Warning
        "sensor_fault" -> "Lỗi cảm biến" to Icons.Default.ErrorOutline
        "sensor_recovered" -> "Cảm biến hồi phục" to Icons.Default.CheckCircle
        else -> alert.type to Icons.Default.Warning
    }
    val detailLine = when (alert.type) {
        "temp_high" -> "Giá trị: ${alert.payload.value?.let { "%.1f".format(it) } ?: "?"}°C (ngưỡng ${alert.payload.threshold ?: 35.0}°C)"
        "humidity_high" -> "Giá trị: ${alert.payload.value?.let { "%.1f".format(it) } ?: "?"}% (ngưỡng ${alert.payload.threshold ?: 75.0}%)"
        "gas_high" -> "Giá trị thô: ${alert.payload.value ?: "?"} (ngưỡng ${alert.payload.threshold ?: "?"})"
        "sensor_fault" -> "Cảm biến: ${sensorName(alert.payload.sensor)} • Lỗi: ${alert.payload.error ?: "unknown"}"
        "sensor_recovered" -> "Cảm biến: ${sensorName(alert.payload.sensor)} đã hoạt động bình thường"
        else -> "Mã cảnh báo: ${alert.alertId}"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(statusColor),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
            ) {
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
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(statusColor.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = typeIcon,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "$typeTitle • ${item.nodeId}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = detailLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = statusColor.copy(alpha = 0.13f),
                    ) {
                        Text(
                            text = severityLabel,
                            color = statusColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Ghi nhận lúc: ${TimeFormatter.formatLocal(alert.receivedAt)} (${TimeFormatter.formatRelative(alert.receivedAt)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = GranarySlate,
                )
            }
        }
    }
}

private fun sensorName(sensor: String?): String = when (sensor) {
    "dht22_in" -> "DHT22 Trong kho"
    "dht22_out" -> "DHT22 Ngoài trời"
    else -> sensor ?: "?"
}
