package com.chanhgroup.granaryiot.ui.nodedetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.data.model.NodePresenceDto
import com.chanhgroup.granaryiot.data.model.TelemetryDto
import com.chanhgroup.granaryiot.data.remote.ApiException
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import com.chanhgroup.granaryiot.ui.components.TelemetryMetric
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

enum class HistoryRange(val label: String, val hours: Long) {
    ONE_HOUR("1 giờ", 1L),
    TWENTY_FOUR_HOURS("24 giờ", 24L),
    SEVEN_DAYS("7 ngày", 24L * 7L),
    TWENTY_EIGHT_DAYS("28 ngày", 24L * 28L),
}

data class CustomDateRange(
    val from: Instant,
    val to: Instant,
    val label: String,
)

data class NodeDetailUiState(
    val nodeId: String,
    val loading: Boolean = true,
    val presence: NodePresenceDto? = null,
    val telemetryAsc: List<TelemetryDto> = emptyList(),
    val selectedRange: HistoryRange? = HistoryRange.ONE_HOUR,
    val customRange: CustomDateRange? = null,
    val selectedMetric: TelemetryMetric = TelemetryMetric.HUMIDITY,
    val commandInFlight: Boolean = false,
    val commandMessage: String? = null,
    val commandSuccess: Boolean = true,
    val savingConfig: Boolean = false,
    val configMessage: String? = null,
    val configSuccess: Boolean = true,
    val errorMessage: String? = null,
) {
    val latest: TelemetryDto? get() = telemetryAsc.lastOrNull()
}

class NodeDetailViewModel(
    private val nodeId: String,
    private val repository: GranaryRepository,
    private val nowProvider: () -> Instant = { Instant.now() },
    private val autoPollIntervalMs: Long = 10_000L,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NodeDetailUiState(nodeId = nodeId))
    val uiState: StateFlow<NodeDetailUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null
    private var isForeground: Boolean = true

    init {
        loadAll(silent = false)
        if (autoPollIntervalMs > 0L) {
            startPolling()
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(autoPollIntervalMs)
                loadAll(silent = true)
            }
        }
    }

    fun setForeground(foreground: Boolean) {
        if (isForeground == foreground) return
        isForeground = foreground
        if (foreground) {
            loadAll(silent = true)
            if (autoPollIntervalMs > 0L) {
                startPolling()
            }
        } else {
            pollJob?.cancel()
            pollJob = null
        }
    }

    fun selectRange(range: HistoryRange) {
        _uiState.update { it.copy(selectedRange = range, customRange = null) }
        loadAll(silent = false)
    }

    fun selectCustomRange(from: Instant, to: Instant, label: String): String? {
        val now = nowProvider().minusSeconds(1).truncatedTo(ChronoUnit.MILLIS)
        val clampedTo = if (to.isAfter(now)) now else to.truncatedTo(ChronoUnit.MILLIS)
        val cleanFrom = from.truncatedTo(ChronoUnit.MILLIS)
        val oldestAllowed = shiftUtcMonths(now, -6)
        val maxEndForFrom = shiftUtcMonths(cleanFrom, 1)

        if (cleanFrom.isBefore(oldestAllowed)) {
            return "Chỉ hỗ trợ truy vấn dữ liệu trong 6 tháng gần nhất."
        }
        if (!cleanFrom.isBefore(clampedTo)) {
            return "Ngày bắt đầu phải nhỏ hơn ngày kết thúc."
        }
        if (clampedTo.isAfter(maxEndForFrom)) {
            return "Mỗi lần truy vấn tối đa 1 tháng lịch."
        }
        _uiState.update {
            it.copy(
                selectedRange = null,
                customRange = CustomDateRange(from = cleanFrom, to = clampedTo, label = label),
            )
        }
        loadAll(silent = false)
        return null
    }

    fun selectMetric(metric: TelemetryMetric) {
        _uiState.update { it.copy(selectedMetric = metric) }
    }

    fun refresh() {
        loadAll(silent = false)
    }

    private fun loadAll(silent: Boolean) {
        val currentState = _uiState.value
        val presetRange = currentState.selectedRange
        val custom = currentState.customRange
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(loading = true, errorMessage = null) }
            }
            val (from, to) = if (custom != null) {
                custom.from to custom.to
            } else {
                val end = nowProvider().minusSeconds(1).truncatedTo(ChronoUnit.MILLIS)
                val start = end.minus((presetRange ?: HistoryRange.ONE_HOUR).hours, ChronoUnit.HOURS)
                start to end
            }

            val statusResult = runCatching { repository.fetchNodeStatus(nodeId) }
            val telemetryResult = runCatching {
                repository.fetchNodeTelemetry(
                    nodeId = nodeId,
                    fromUtc = from.toString(),
                    toUtc = to.toString(),
                    limit = 500,
                )
            }

            _uiState.update { state ->
                val error = when {
                    telemetryResult.isFailure -> mapReadError(telemetryResult.exceptionOrNull())
                    else -> null
                }
                state.copy(
                    loading = false,
                    presence = statusResult.getOrNull() ?: state.presence,
                    telemetryAsc = telemetryResult.getOrNull() ?: state.telemetryAsc,
                    errorMessage = if (silent && state.telemetryAsc.isNotEmpty()) state.errorMessage else error,
                )
            }
        }
    }

    fun sendFanAuto() = runCommand("Chuyển quạt sang chế độ Tự động (Auto)") {
        repository.sendSetFanModeAuto(nodeId)
    }

    fun sendFanManual(on: Boolean) = runCommand(
        if (on) "Bật quạt thủ công (Manual)" else "Tắt quạt thủ công (Manual)",
    ) {
        repository.sendSetFanModeManual(nodeId, on)
    }

    fun sendLed(on: Boolean) = runCommand(
        if (on) "Bật đèn LED" else "Tắt đèn LED",
    ) {
        repository.sendSetLed(nodeId, on)
    }

    fun sendPing() = runCommand("Gửi lệnh Ping kiểm tra kết nối") {
        repository.sendPing(nodeId)
    }

    private fun runCommand(label: String, action: suspend () -> com.chanhgroup.granaryiot.data.model.CommandRecordDto) {
        if (_uiState.value.commandInFlight) return
        viewModelScope.launch {
            _uiState.update { it.copy(commandInFlight = true, commandMessage = null) }
            runCatching { action() }
                .onSuccess { record ->
                    _uiState.update {
                        it.copy(
                            commandInFlight = false,
                            commandSuccess = true,
                            commandMessage = "$label đã gửi xuống node (status: ${record.status}). Đang chờ cập nhật telemetry...",
                        )
                    }
                    delay(2_000L)
                    loadAll(silent = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            commandInFlight = false,
                            commandSuccess = false,
                            commandMessage = mapControlError(err),
                        )
                    }
                }
        }
    }

    fun updateIntervalSec(intervalSec: Int) {
        if (intervalSec !in 5..30) {
            _uiState.update {
                it.copy(
                    configSuccess = false,
                    configMessage = "Chu kỳ gửi phải là số nguyên từ 5 đến 30 giây.",
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(savingConfig = true, configMessage = null) }
            runCatching { repository.sendIntervalConfig(nodeId, intervalSec) }
                .onSuccess { record ->
                    _uiState.update {
                        it.copy(
                            savingConfig = false,
                            configSuccess = true,
                            configMessage = "Đã gửi cấu hình chu kỳ ${record.intervalSec}s xuống node (status: ${record.status}).",
                        )
                    }
                    delay(2_000L)
                    loadAll(silent = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            savingConfig = false,
                            configSuccess = false,
                            configMessage = mapControlError(err),
                        )
                    }
                }
        }
    }

    private fun mapReadError(error: Throwable?): String = when (error) {
        is ApiException -> when (error.statusCode) {
            403, 404 -> "Kho không tồn tại hoặc tài khoản chưa được cấp quyền xem."
            400 -> "Khoảng thời gian truy vấn không hợp lệ (tối đa 1 tháng trong 6 tháng gần nhất)."
            else -> "Lỗi tải dữ liệu (HTTP ${error.statusCode})."
        }
        else -> "Không kết nối được tới máy chủ."
    }

    private fun mapControlError(error: Throwable): String = when (error) {
        is ApiException -> when (error.statusCode) {
            403 -> "Tài khoản không có quyền điều khiển kho này."
            400 -> "Tham số lệnh không hợp lệ."
            else -> "Gửi lệnh thất bại (HTTP ${error.statusCode})."
        }
        else -> "Lỗi mạng khi gửi lệnh tới máy chủ."
    }

    override fun onCleared() {
        pollJob?.cancel()
        super.onCleared()
    }

    companion object {
        private fun shiftUtcMonths(instant: Instant, months: Long): Instant =
            ZonedDateTime.ofInstant(instant, ZoneOffset.UTC).plusMonths(months).toInstant()
    }
}
