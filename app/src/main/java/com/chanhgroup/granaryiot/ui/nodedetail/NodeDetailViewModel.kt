package com.chanhgroup.granaryiot.ui.nodedetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.core.network.RealtimeEventSource
import com.chanhgroup.granaryiot.data.model.CommandDto
import com.chanhgroup.granaryiot.data.model.CommandResult
import com.chanhgroup.granaryiot.data.model.ControlCommandDto
import com.chanhgroup.granaryiot.data.model.NodeThresholdsDto
import com.chanhgroup.granaryiot.data.model.ReadingDto
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import com.chanhgroup.granaryiot.data.remote.ApiException
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import com.chanhgroup.granaryiot.ui.components.TelemetryMetric
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit

enum class HistoryRange(val label: String, val hours: Long) {
    ONE_HOUR("1 giờ", 1L),
    TWENTY_FOUR_HOURS("24 giờ", 24L),
    SEVEN_DAYS("7 ngày", 24L * 7L),
}

data class NodeDetailUiState(
    val nodeId: String,
    val loading: Boolean = true,
    val loadingMoreHistory: Boolean = false,
    val latest: ReadingDto? = null,
    val readings: List<ReadingDto> = emptyList(),
    val nextCursor: String? = null,
    val selectedRange: HistoryRange = HistoryRange.ONE_HOUR,
    val selectedMetric: TelemetryMetric = TelemetryMetric.HUMIDITY,
    val pingInFlight: Boolean = false,
    val activeCommand: CommandDto? = null,
    val pingError: String? = null,
    val controlInFlight: Boolean = false,
    val activeControlCommand: ControlCommandDto? = null,
    val controlMessage: String? = null,
    val thresholds: NodeThresholdsDto? = null,
    val savingThresholds: Boolean = false,
    val thresholdsMessage: String? = null,
    val errorMessage: String? = null,
)

class NodeDetailViewModel(
    private val nodeId: String,
    private val repository: GranaryRepository,
    private val realtimeClient: RealtimeEventSource,
    private val nowProvider: () -> Instant = { Instant.now() },
    private val pollIntervalMs: Long = 1_000L,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NodeDetailUiState(nodeId = nodeId))
    val uiState: StateFlow<NodeDetailUiState> = _uiState.asStateFlow()

    private var activeFromUtc: String = ""
    private var activeToUtc: String = ""
    private var pingPollingJob: Job? = null
    private var controlPollingJob: Job? = null

    init {
        observeRealtime()
        loadAll()
    }

    private fun observeRealtime() {
        viewModelScope.launch {
            realtimeClient.events.collect { event ->
                if (event is RealtimeEvent.Reading && event.data.nodeId == nodeId) {
                    val data = event.data
                    _uiState.update { state ->
                        val prev = state.latest
                        val updatedReading = ReadingDto(
                            id = prev?.id ?: "ws",
                            nodeId = data.nodeId,
                            temperature = data.temperature,
                            humidity = data.humidity,
                            gas = data.gas,
                            fan = prev?.fan ?: 0,
                            buzzer = prev?.buzzer ?: 0,
                            mode = prev?.mode ?: "auto",
                            state = prev?.state ?: "NORMAL",
                            sensorOk = prev?.sensorOk ?: true,
                            rssi = prev?.rssi ?: 0.0,
                            uptime = prev?.uptime ?: 0.0,
                            receivedAt = data.createdAt,
                        )
                        val updatedHistory = if (state.readings.firstOrNull()?.receivedAt == data.createdAt) {
                            state.readings
                        } else {
                            listOf(updatedReading) + state.readings
                        }
                        state.copy(latest = updatedReading, readings = updatedHistory)
                    }
                }
            }
        }
        viewModelScope.launch {
            realtimeClient.resyncSignals.collect {
                loadAll()
            }
        }
    }

    fun selectRange(range: HistoryRange) {
        _uiState.update { it.copy(selectedRange = range) }
        loadHistory(range)
    }

    fun selectMetric(metric: TelemetryMetric) {
        _uiState.update { it.copy(selectedMetric = metric) }
    }

    fun refresh() {
        loadAll()
    }

    private fun loadAll() {
        val range = _uiState.value.selectedRange
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, errorMessage = null) }
            val latestResult = runCatching { repository.fetchNodeLatest(nodeId) }
            val to = nowProvider().truncatedTo(ChronoUnit.MILLIS)
            val from = to.minus(range.hours, ChronoUnit.HOURS)
            activeFromUtc = from.toString()
            activeToUtc = to.toString()

            val historyResult = runCatching {
                repository.fetchNodeReadings(
                    nodeId = nodeId,
                    fromUtc = activeFromUtc,
                    toUtc = activeToUtc,
                    limit = 200,
                )
            }
            val thresholdsResult = runCatching { repository.fetchNodeThresholds(nodeId) }

            _uiState.update { state ->
                val error = when {
                    historyResult.isFailure -> mapReadError(historyResult.exceptionOrNull())
                    else -> null
                }
                state.copy(
                    loading = false,
                    latest = latestResult.getOrNull() ?: state.latest,
                    readings = historyResult.getOrNull()?.items ?: state.readings,
                    nextCursor = historyResult.getOrNull()?.nextCursor,
                    thresholds = thresholdsResult.getOrNull() ?: state.thresholds,
                    errorMessage = error,
                )
            }
        }
    }

    private fun loadHistory(range: HistoryRange) {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, errorMessage = null) }
            val to = nowProvider().truncatedTo(ChronoUnit.MILLIS)
            val from = to.minus(range.hours, ChronoUnit.HOURS)
            activeFromUtc = from.toString()
            activeToUtc = to.toString()

            runCatching {
                repository.fetchNodeReadings(
                    nodeId = nodeId,
                    fromUtc = activeFromUtc,
                    toUtc = activeToUtc,
                    limit = 200,
                )
            }.onSuccess { page ->
                _uiState.update {
                    it.copy(loading = false, readings = page.items, nextCursor = page.nextCursor)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, errorMessage = mapReadError(err)) }
            }
        }
    }

    fun loadMoreHistory() {
        val cursor = _uiState.value.nextCursor ?: return
        if (_uiState.value.loadingMoreHistory) return
        viewModelScope.launch {
            _uiState.update { it.copy(loadingMoreHistory = true) }
            runCatching {
                repository.fetchNodeReadings(
                    nodeId = nodeId,
                    fromUtc = activeFromUtc,
                    toUtc = activeToUtc,
                    limit = 200,
                    cursor = cursor,
                )
            }.onSuccess { page ->
                _uiState.update { state ->
                    state.copy(
                        loadingMoreHistory = false,
                        readings = state.readings + page.items,
                        nextCursor = page.nextCursor,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(loadingMoreHistory = false, errorMessage = mapReadError(err))
                }
            }
        }
    }

    fun sendPing() {
        if (_uiState.value.pingInFlight) return
        pingPollingJob?.cancel()
        pingPollingJob = viewModelScope.launch {
            _uiState.update { it.copy(pingInFlight = true, pingError = null) }
            val created = runCatching { repository.sendPingCommand(nodeId) }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(pingInFlight = false, pingError = mapPingError(err))
                    }
                }
                .getOrNull() ?: return@launch

            _uiState.update { it.copy(activeCommand = created) }
            if (created.result != CommandResult.PENDING) {
                _uiState.update { it.copy(pingInFlight = false) }
                return@launch
            }

            repeat(35) {
                delay(pollIntervalMs)
                val status = runCatching {
                    repository.fetchCommandStatus(nodeId, created.commandId)
                }.getOrNull() ?: return@repeat

                _uiState.update { it.copy(activeCommand = status) }
                if (status.result != CommandResult.PENDING) {
                    _uiState.update { it.copy(pingInFlight = false) }
                    return@launch
                }
            }
            _uiState.update { it.copy(pingInFlight = false) }
        }
    }

    private fun mapReadError(error: Throwable?): String = when (error) {
        is ApiException -> when (error.statusCode) {
            404 -> "Kho không tồn tại hoặc tài khoản không có quyền xem."
            else -> "Lỗi tải dữ liệu (HTTP ${error.statusCode})."
        }
        else -> "Không kết nối được tới máy chủ."
    }

    private fun mapPingError(error: Throwable): String = when (error) {
        is ApiException -> when (error.statusCode) {
            404, 403 -> "Tài khoản không có quyền ghi (write) để gửi lệnh tới kho này."
            else -> "Gửi lệnh Ping thất bại (HTTP ${error.statusCode})."
        }
        else -> "Lỗi mạng khi gửi lệnh Ping."
    }

    fun sendControl(mode: String, fan: Int? = null, buzzer: Int? = null) {
        if (_uiState.value.controlInFlight) return
        controlPollingJob?.cancel()
        controlPollingJob = viewModelScope.launch {
            _uiState.update { it.copy(controlInFlight = true, controlMessage = null) }
            val created = runCatching { repository.sendControlCommand(nodeId, mode, fan, buzzer) }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(controlInFlight = false, controlMessage = mapControlError(err))
                    }
                }
                .getOrNull() ?: return@launch

            _uiState.update { it.copy(activeControlCommand = created) }
            if (created.result != "pending") {
                _uiState.update {
                    it.copy(controlInFlight = false, controlMessage = formatControlOutcome(created))
                }
                return@launch
            }

            repeat(35) {
                delay(pollIntervalMs)
                val polled = runCatching {
                    repository.fetchControlCommandStatus(nodeId, created.commandId)
                }.getOrNull() ?: return@repeat

                _uiState.update { it.copy(activeControlCommand = polled) }
                if (polled.result != "pending") {
                    _uiState.update {
                        it.copy(controlInFlight = false, controlMessage = formatControlOutcome(polled))
                    }
                    return@launch
                }
            }
            _uiState.update { it.copy(controlInFlight = false) }
        }
    }

    fun updateThresholds(humOn: Double, humOff: Double, tempAlarm: Double, gasAlarm: Int) {
        if (humOff >= humOn || humOn !in 10.0..100.0 || humOff !in 0.0..95.0 ||
            tempAlarm !in 20.0..80.0 || gasAlarm !in 300..4000
        ) {
            _uiState.update {
                it.copy(thresholdsMessage = "Ngưỡng không hợp lệ (yêu cầu hum_off < hum_on, temp 20-80, gas 300-4000).")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(savingThresholds = true, thresholdsMessage = null) }
            runCatching { repository.updateNodeThresholds(nodeId, humOn, humOff, tempAlarm, gasAlarm) }
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            savingThresholds = false,
                            thresholds = updated,
                            thresholdsMessage = "Đã gửi cấu hình v${updated.desired.version} xuống node.",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(savingThresholds = false, thresholdsMessage = mapControlError(err))
                    }
                }
        }
    }

    private fun mapControlError(error: Throwable): String = when (error) {
        is ApiException -> when (error.statusCode) {
            404, 403 -> "Tài khoản không có quyền ghi (write) hoặc backend chưa bật API này."
            400 -> "Dữ liệu yêu cầu không hợp lệ."
            else -> "Thao tác thất bại (HTTP ${error.statusCode})."
        }
        else -> "Lỗi mạng khi gửi yêu cầu."
    }

    private fun formatControlOutcome(cmd: ControlCommandDto): String = when (cmd.result) {
        "applied" -> "Node đã áp dụng lệnh (${cmd.appliedMode ?: cmd.mode})."
        "rejected" -> when (cmd.reason) {
            "gas_alarm_interlock" -> "Bị khóa an toàn: Không thể bật quạt / tắt còi khi đang báo động khí/khói!"
            "temp_alarm_interlock" -> "Bị khóa an toàn: Không thể tắt còi khi đang báo động quá nhiệt!"
            else -> "Node từ chối lệnh (${cmd.reason ?: "interlock"})."
        }
        "unknown" -> "Quá hạn 30s chưa nhận phản hồi từ node."
        else -> "Đang chờ node phản hồi..."
    }

    override fun onCleared() {
        pingPollingJob?.cancel()
        controlPollingJob?.cancel()
        super.onCleared()
    }
}
