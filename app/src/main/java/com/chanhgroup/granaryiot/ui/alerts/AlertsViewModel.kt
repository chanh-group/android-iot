package com.chanhgroup.granaryiot.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.core.network.RealtimeEventSource
import com.chanhgroup.granaryiot.data.model.AlertDto
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import com.chanhgroup.granaryiot.data.remote.ApiException
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AlertFilterStatus(val label: String, val queryValue: String?) {
    ALL("Tất cả", null),
    OPEN("Đang mở", "open"),
    ACK("Đã xác nhận", "ack"),
    RESOLVED("Đã hồi phục", "resolved"),
}

data class AlertsUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val ackingAlertIds: Set<String> = emptySet(),
    val selectedStatus: AlertFilterStatus = AlertFilterStatus.ALL,
    val selectedNodeId: String? = null,
    val availableNodes: List<NodeSummaryDto> = emptyList(),
    val items: List<AlertDto> = emptyList(),
    val nextCursor: String? = null,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null,
)

class AlertsViewModel(
    private val repository: GranaryRepository,
    private val realtimeClient: RealtimeEventSource,
    initialNodeId: String? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlertsUiState(selectedNodeId = initialNodeId))
    val uiState: StateFlow<AlertsUiState> = _uiState.asStateFlow()

    init {
        observeRealtime()
        loadNodesForFilter()
        loadAlerts(initial = true)
    }

    private fun loadNodesForFilter() {
        viewModelScope.launch {
            runCatching { repository.fetchNodes() }
                .onSuccess { nodes -> _uiState.update { it.copy(availableNodes = nodes) } }
        }
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            realtimeClient.events.collect { event ->
                if (event is RealtimeEvent.Alert) {
                    loadAlerts(initial = false)
                }
            }
        }
        viewModelScope.launch {
            realtimeClient.resyncSignals.collect {
                loadAlerts(initial = false)
            }
        }
    }

    fun selectStatus(filter: AlertFilterStatus) {
        _uiState.update { it.copy(selectedStatus = filter) }
        loadAlerts(initial = true)
    }

    fun selectNodeFilter(nodeId: String?) {
        _uiState.update { it.copy(selectedNodeId = nodeId) }
        loadAlerts(initial = true)
    }

    fun refresh() {
        loadAlerts(initial = false)
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun loadMore() {
        val cursor = _uiState.value.nextCursor ?: return
        if (_uiState.value.loadingMore) return
        val statusQuery = _uiState.value.selectedStatus.queryValue
        val nodeIdQuery = _uiState.value.selectedNodeId
        viewModelScope.launch {
            _uiState.update { it.copy(loadingMore = true) }
            runCatching {
                repository.fetchAlerts(nodeId = nodeIdQuery, status = statusQuery, limit = 30, cursor = cursor)
            }.onSuccess { page ->
                _uiState.update { state ->
                    state.copy(
                        loadingMore = false,
                        items = state.items + page.items,
                        nextCursor = page.nextCursor,
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(loadingMore = false, snackbarMessage = "Không tải thêm được cảnh báo.")
                }
            }
        }
    }

    fun ackAlert(alertId: String) {
        if (alertId in _uiState.value.ackingAlertIds) return
        viewModelScope.launch {
            _uiState.update { it.copy(ackingAlertIds = it.ackingAlertIds + alertId) }
            runCatching { repository.ackAlert(alertId) }
                .onSuccess { updated ->
                    _uiState.update { state ->
                        val updatedList = state.items.map { item ->
                            if (item.id == updated.id) updated else item
                        }
                        state.copy(
                            ackingAlertIds = state.ackingAlertIds - alertId,
                            items = updatedList,
                            snackbarMessage = "Đã xác nhận cảnh báo.",
                        )
                    }
                }
                .onFailure { err ->
                    val (msg, shouldReload) = mapAckError(err)
                    _uiState.update {
                        it.copy(
                            ackingAlertIds = it.ackingAlertIds - alertId,
                            snackbarMessage = msg,
                        )
                    }
                    if (shouldReload) {
                        loadAlerts(initial = false)
                    }
                }
        }
    }

    private fun loadAlerts(initial: Boolean) {
        val statusQuery = _uiState.value.selectedStatus.queryValue
        val nodeIdQuery = _uiState.value.selectedNodeId
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loading = initial && it.items.isEmpty(),
                    refreshing = !initial,
                    errorMessage = null,
                )
            }
            runCatching { repository.fetchAlerts(nodeId = nodeIdQuery, status = statusQuery, limit = 30) }
                .onSuccess { page ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            items = page.items,
                            nextCursor = page.nextCursor,
                        )
                    }
                }
                .onFailure {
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

    private fun mapAckError(error: Throwable): Pair<String, Boolean> = when (error) {
        is ApiException -> when (error.statusCode) {
            409 -> "Cảnh báo đã tự hồi phục (resolved)." to true
            404, 403 -> "Bạn không có quyền xác nhận (write) trên kho này." to false
            else -> "Xác nhận thất bại (HTTP ${error.statusCode})." to false
        }
        else -> "Lỗi mạng khi xác nhận cảnh báo." to false
    }
}
