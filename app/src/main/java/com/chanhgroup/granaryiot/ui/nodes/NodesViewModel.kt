package com.chanhgroup.granaryiot.ui.nodes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.data.model.NodeDashboardItem
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NodesUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val nodes: List<NodeDashboardItem> = emptyList(),
    val errorMessage: String? = null,
)

class NodesViewModel(
    private val repository: GranaryRepository,
    private val autoPollIntervalMs: Long = 5_000L,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val nowProvider: () -> Instant = { Instant.now() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(NodesUiState())
    val uiState: StateFlow<NodesUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null
    private var isForeground = true
    private val loadMutex = Mutex()
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    init {
        startPolling(initial = true)
    }

    fun setForeground(foreground: Boolean) {
        if (isForeground == foreground) return
        isForeground = foreground
        if (foreground) {
            startPolling(initial = false)
        } else {
            pollJob?.cancel()
            pollJob = null
            while (refreshRequests.tryReceive().isSuccess) { }
            _uiState.update { it.copy(loading = false, refreshing = false) }
        }
    }

    private fun startPolling(initial: Boolean) {
        pollJob = viewModelScope.launch {
            var first = initial
            var silent = !initial
            while (true) {
                val started = nowMs()
                loadMutex.withLock { loadNodes(initial = first, silent = silent) }
                first = false
                val now = nowProvider()
                val interval = (_uiState.value.nodes.map { node ->
                    listOfNotNull(
                        node.latestTelemetry?.let { it.intervalSec to it.receivedAt },
                        node.presence?.let { p -> p.intervalSec?.let { it to p.receivedAt } },
                    ).mapNotNull { (seconds, timestamp) ->
                        val at = timestamp?.let { runCatching { Instant.parse(it) }.getOrNull() }
                        if (seconds in 5..30 && at != null && !at.isAfter(now.plusSeconds(5)) &&
                            !at.isBefore(now.minusSeconds(60))) at to seconds else null
                    }.maxByOrNull { it.first }?.second ?: 5
                }.minOrNull() ?: 5) * 1_000L
                val requested = if (autoPollIntervalMs <= 0L) {
                    refreshRequests.receive()
                    true
                } else {
                    withTimeoutOrNull((interval - (nowMs() - started)).coerceAtLeast(1L)) {
                        refreshRequests.receive()
                        true
                    } ?: false
                }
                silent = !requested
            }
        }
    }

    fun refresh() {
        if (isForeground) refreshRequests.trySend(Unit)
    }

    fun logout(onLoggedOut: () -> Unit) {
        setForeground(false)
        viewModelScope.launch {
            repository.logout()
            onLoggedOut()
        }
    }

    private suspend fun loadNodes(initial: Boolean, silent: Boolean = false) {
        if (!silent) {
            _uiState.update {
                it.copy(loading = initial && it.nodes.isEmpty(), refreshing = !initial, errorMessage = null)
            }
        }
        try {
            val items = repository.fetchDashboardNodes()
            currentCoroutineContext().ensureActive()
            _uiState.update { it.copy(loading = false, refreshing = false, nodes = items, errorMessage = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            _uiState.update {
                it.copy(
                    loading = false,
                    refreshing = false,
                    nodes = it.nodes.map { node -> node.copy(presence = null, latestTelemetry = null) },
                    errorMessage = "Không tải được danh sách kho; trạng thái chưa xác định. Kéo xuống để thử lại.",
                )
            }
        }
    }

    override fun onCleared() {
        pollJob?.cancel()
        super.onCleared()
    }
}
