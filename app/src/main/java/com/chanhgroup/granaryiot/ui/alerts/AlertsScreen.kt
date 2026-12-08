package com.chanhgroup.granaryiot.ui.alerts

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.core.time.TimeFormatter
import com.chanhgroup.granaryiot.data.model.AlertDto
import com.chanhgroup.granaryiot.data.model.AlertStatus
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
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lịch sử Cảnh báo", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlertFilterStatus.entries.forEach { filter ->
                    FilterChip(
                        selected = state.selectedStatus == filter,
                        onClick = { viewModel.selectStatus(filter) },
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
                            label = { Text(node.name ?: node.nodeId) },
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

            when {
                state.loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.items.isEmpty() -> {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.items, key = { it.id }) { alert ->
                                AlertCard(
                                    alert = alert,
                                    acking = alert.id in state.ackingAlertIds,
                                    onAck = { viewModel.ackAlert(alert.id) },
                                )
                            }
                            if (state.nextCursor != null) {
                                item {
                                    OutlinedButton(
                                        onClick = viewModel::loadMore,
                                        enabled = !state.loadingMore,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(if (state.loadingMore) "Đang tải..." else "Tải thêm cảnh báo")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertCard(
    alert: AlertDto,
    acking: Boolean,
    onAck: () -> Unit,
) {
    val (statusLabel, statusColor) = when (alert.status) {
        AlertStatus.OPEN -> "ĐANG MỞ" to GranaryRed
        AlertStatus.ACK -> "ĐÃ XÁC NHẬN" to GranaryAmber
        AlertStatus.RESOLVED -> "ĐÃ HỒI PHỤC" to GranaryGreen
    }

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${alert.nodeId} • ${alert.type}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Giá trị: ${"%.1f".format(alert.value)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = {
                        Text(
                            statusLabel,
                            color = statusColor,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        disabledContainerColor = statusColor.copy(alpha = 0.12f),
                    ),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Tạo lúc: ${TimeFormatter.formatLocal(alert.createdAt)} (${TimeFormatter.formatRelative(alert.createdAt)})",
                style = MaterialTheme.typography.labelSmall,
                color = GranarySlate,
            )
            alert.acknowledgedAt?.let {
                Text(
                    text = "ACK lúc: ${TimeFormatter.formatLocal(it)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GranarySlate,
                )
            }
            alert.resolvedAt?.let {
                Text(
                    text = "Hồi phục lúc: ${TimeFormatter.formatLocal(it)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GranaryGreen,
                )
            }

            if (alert.status == AlertStatus.OPEN) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onAck,
                    enabled = !acking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Text(if (acking) "  Đang xác nhận..." else "  Xác nhận (ACK)")
                }
            }
        }
    }
}
