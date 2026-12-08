package com.chanhgroup.granaryiot.ui.nodes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.core.network.RealtimeEventSource
import com.chanhgroup.granaryiot.core.network.WsConnectionState
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.data.model.RealtimeAlertData
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import com.chanhgroup.granaryiot.data.repository.applyRealtimeReading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NodesUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val nodes: List<NodeSummaryDto> = emptyList(),
    val wsState: WsConnectionState = WsConnectionState.DISCONNECTED,
    val latestAlertBanner: RealtimeAlertData? = null,
    val errorMessage: String? = null,
)

class NodesViewModel(
    private val repository: GranaryRepository,
    private val realtimeClient: RealtimeEventSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NodesUiState())
    val uiState: StateFlow<NodesUiState> = _uiState.asStateFlow()

    init {
        observeRealtime()
        loadNodes(initial = true)
        realtimeClient.connect()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            realtimeClient.connectionState.collect { state ->
                _uiState.update { it.copy(wsState = state) }
            }
        }
        viewModelScope.launch {
            realtimeClient.events.collect { event ->
                when (event) {
                    is RealtimeEvent.Reading -> {
                        _uiState.update { state ->
                            state.copy(nodes = state.nodes.applyRealtimeReading(event.data))
                        }
                    }
                    is RealtimeEvent.Alert -> {
                        _uiState.update { it.copy(latestAlertBanner = event.data) }
                    }
                }
            }
        }
        viewModelScope.launch {
            realtimeClient.resyncSignals.collect {
                loadNodes(initial = false)
            }
        }
    }

    fun refresh() {
        loadNodes(initial = false)
    }

    fun dismissAlertBanner() {
        _uiState.update { it.copy(latestAlertBanner = null) }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            realtimeClient.disconnect()
            repository.logout()
            onLoggedOut()
        }
    }

    private fun loadNodes(initial: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loading = initial && it.nodes.isEmpty(),
                    refreshing = !initial,
                    errorMessage = null,
                )
            }
            runCatching { repository.fetchNodes() }
                .onSuccess { items ->
                    _uiState.update {
                        it.copy(loading = false, refreshing = false, nodes = items)
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            errorMessage = "Không tải được danh sách kho. Kéo hoặc bấm làm mới để thử lại.",
                        )
                    }
                }
        }
    }

    override fun onCleared() {
        realtimeClient.disconnect()
        super.onCleared()
    }
}
