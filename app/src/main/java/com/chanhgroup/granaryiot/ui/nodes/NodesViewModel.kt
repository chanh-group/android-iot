package com.chanhgroup.granaryiot.ui.nodes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.data.model.NodeDashboardItem
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class NodesUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val nodes: List<NodeDashboardItem> = emptyList(),
    val errorMessage: String? = null,
)

class NodesViewModel(
    private val repository: GranaryRepository,
    private val autoPollIntervalMs: Long = 10_000L,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NodesUiState())
    val uiState: StateFlow<NodesUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null
    private var isForeground: Boolean = true

    init {
        loadNodes(initial = true)
        if (autoPollIntervalMs > 0L) {
            startPolling()
        }
    }

    fun setForeground(foreground: Boolean) {
        if (isForeground == foreground) return
        isForeground = foreground
        if (foreground) {
            loadNodes(initial = false, silent = true)
            if (autoPollIntervalMs > 0L) {
                startPolling()
            }
        } else {
            pollJob?.cancel()
            pollJob = null
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(autoPollIntervalMs)
                loadNodes(initial = false, silent = true)
            }
        }
    }

    fun refresh() {
        loadNodes(initial = false, silent = false)
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            pollJob?.cancel()
            repository.logout()
            onLoggedOut()
        }
    }

    private fun loadNodes(initial: Boolean, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update {
                    it.copy(
                        loading = initial && it.nodes.isEmpty(),
                        refreshing = !initial,
                        errorMessage = null,
                    )
                }
            }
            runCatching { repository.fetchDashboardNodes() }
                .onSuccess { items ->
                    _uiState.update {
                        it.copy(loading = false, refreshing = false, nodes = items, errorMessage = null)
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            errorMessage = if (silent && it.nodes.isNotEmpty()) {
                                it.errorMessage
                            } else {
                                "Không tải được danh sách kho. Kéo xuống để thử lại."
                            },
                        )
                    }
                }
        }
    }

    override fun onCleared() {
        pollJob?.cancel()
        super.onCleared()
    }
}
