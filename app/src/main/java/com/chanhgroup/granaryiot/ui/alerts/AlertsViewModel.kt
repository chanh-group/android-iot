package com.chanhgroup.granaryiot.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.data.model.NodeAccessDto
import com.chanhgroup.granaryiot.data.model.NodeAlertDto
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AlertSeverityFilter(val label: String, val severityValue: String?) {
    ALL("Tất cả", null),
    WARNING("Vượt ngưỡng", "warning"),
    ERROR("Lỗi cảm biến", "error"),
    INFO("Hồi phục", "info"),
}

data class AlertListItem(
    val nodeId: String,
    val alert: NodeAlertDto,
)

data class AlertsUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val selectedSeverity: AlertSeverityFilter = AlertSeverityFilter.ALL,
    val selectedNodeId: String? = null,
    val availableNodes: List<NodeAccessDto> = emptyList(),
    val allItems: List<AlertListItem> = emptyList(),
    val errorMessage: String? = null,
) {
    val visibleItems: List<AlertListItem>
        get() = allItems.filter { item ->
            val sevMatch = selectedSeverity.severityValue == null || item.alert.severity == selectedSeverity.severityValue
            val nodeMatch = selectedNodeId == null || item.nodeId == selectedNodeId
            sevMatch && nodeMatch
        }
}

class AlertsViewModel(
    private val repository: GranaryRepository,
    initialNodeId: String? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlertsUiState(selectedNodeId = initialNodeId))
    val uiState: StateFlow<AlertsUiState> = _uiState.asStateFlow()

    init {
        loadAlerts(initial = true)
    }

    fun selectSeverity(filter: AlertSeverityFilter) {
        _uiState.update { it.copy(selectedSeverity = filter) }
    }

    fun selectNodeFilter(nodeId: String?) {
        _uiState.update { it.copy(selectedNodeId = nodeId) }
    }

    fun refresh() {
        loadAlerts(initial = false)
    }

    private fun loadAlerts(initial: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loading = initial && it.allItems.isEmpty(),
                    refreshing = !initial,
                    errorMessage = null,
                )
            }
            runCatching {
                val nodes = repository.fetchMyNodes()
                val alerts = coroutineScope {
                    nodes.map { node ->
                        async {
                            runCatching { repository.fetchNodeAlerts(node.nodeId, limit = 100) }
                                .getOrDefault(emptyList())
                                .map { AlertListItem(nodeId = node.nodeId, alert = it) }
                        }
                    }.awaitAll().flatten().sortedByDescending { it.alert.receivedAt }
                }
                nodes to alerts
            }.onSuccess { (nodes, alerts) ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        availableNodes = nodes,
                        allItems = alerts,
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        errorMessage = "Không tải được danh sách cảnh báo.",
                    )
                }
            }
        }
    }
}
