package com.chanhgroup.granaryiot.ui.nodedetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.data.model.FanMargins
import com.chanhgroup.granaryiot.data.model.AlertThresholds
import com.chanhgroup.granaryiot.data.model.CommandStateDto
import com.chanhgroup.granaryiot.data.model.NodePresenceDto
import com.chanhgroup.granaryiot.data.model.TelemetryDto
import com.chanhgroup.granaryiot.data.remote.ApiException
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import com.chanhgroup.granaryiot.ui.components.TelemetryMetric
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
    val historyLoading: Boolean = true,
    val presence: NodePresenceDto? = null,
    val telemetryAsc: List<TelemetryDto> = emptyList(),
    val latest: TelemetryDto? = null,
    val latestReadFailed: Boolean = false,
    val acknowledgedFan: CommandStateDto? = null,
    val fanResponseAt: Instant? = null,
    val fanUncertain: Boolean = false,
    val fanUncertaintyBaseline: Instant? = null,
    val selectedRange: HistoryRange? = HistoryRange.ONE_HOUR,
    val customRange: CustomDateRange? = null,
    val selectedMetric: TelemetryMetric = TelemetryMetric.HUMIDITY,
    val acknowledgedLedOn: Boolean? = null,
    val ledResponseAt: Instant? = null,
    val ledUncertain: Boolean = false,
    val ledUncertaintyBaseline: Instant? = null,
    val acknowledgedAlarmSilenced: Boolean? = null,
    val alarmResponseAt: Instant? = null,
    val fanMargins: FanMargins? = null,
    val fanMarginsMessage: String? = "Chưa biết biên quạt; đọc từ node trước khi chỉnh sửa.",
    val thresholds: AlertThresholds? = null,
    val thresholdMessage: String? = "Chưa biết ngưỡng thực tế; tải từ node trước khi chỉnh sửa.",
    val commandInFlight: Boolean = false,
    val commandMessage: String? = null,
    val commandSuccess: Boolean = true,
    val savingConfig: Boolean = false,
    val intervalAck: Int? = null,
    val intervalAckAt: Instant? = null,
    val intervalUnknownSince: Instant? = null,
    val configMessage: String? = null,
    val configSuccess: Boolean = true,
    val errorMessage: String? = null,
) {
    val appliedIntervalSec: Int?
        get() = listOfNotNull(
            latest?.let { it.intervalSec to it.receivedAt },
            presence?.let { p -> p.intervalSec?.let { it to p.receivedAt } },
            intervalAck?.let { it to intervalAckAt?.toString() },
        ).mapNotNull { (value, timestamp) ->
            val at = timestamp?.let { runCatching { Instant.parse(it) }.getOrNull() }
            if (value in 5..30 && at != null && (intervalUnknownSince == null || at.isAfter(intervalUnknownSince))) at to value else null
        }.maxByOrNull { it.first }?.second
}

class NodeDetailViewModel(
    private val nodeId: String,
    private val repository: GranaryRepository,
    private val nowProvider: () -> Instant = { Instant.now() },
    private val autoPollIntervalMs: Long = 5_000L,
    private val historyDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NodeDetailUiState(nodeId = nodeId))
    val uiState: StateFlow<NodeDetailUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null
    private var timerJob: Job? = null
    private var historyJob: Job? = null
    private var liveLoadJob: Job? = null
    private val loadMutex = Mutex()
    private var requests = Channel<Unit>(Channel.CONFLATED)
    private var isForeground: Boolean = true
    private var loadGeneration = 0L
    private var pendingSilent = true
    private var intervalSeconds = 5
    private var historyLoadedAt: Instant? = null

    init {
        startPolling()
        loadAll(silent = false)
    }

    private fun startPolling() {
        val queue = requests
        pollJob = viewModelScope.launch {
            for (request in queue) {
                val generation = loadGeneration
                val silent = pendingSilent
                pendingSilent = true
                timerJob?.cancel()
                liveLoadJob = launch {
                    loadMutex.withLock { performLoad(silent, generation) }
                }
                liveLoadJob?.join()
                if (autoPollIntervalMs > 0L && isForeground && generation == loadGeneration) {
                    timerJob = viewModelScope.launch {
                        delay(intervalSeconds * 1_000L)
                        queue.trySend(Unit)
                    }
                }
            }
        }
    }

    fun setForeground(foreground: Boolean) {
        if (isForeground == foreground) return
        isForeground = foreground
        if (foreground) {
            requests = Channel(Channel.CONFLATED)
            startPolling()
            loadAll(silent = true)
        } else {
            loadGeneration++
            timerJob?.cancel()
            historyJob?.cancel()
            pollJob?.cancel()
            requests.close()
            _uiState.update { it.copy(loading = false, historyLoading = false) }
        }
    }

    fun selectRange(range: HistoryRange) {
        historyLoadedAt = null
        _uiState.update { it.copy(selectedRange = range, customRange = null, telemetryAsc = emptyList(), errorMessage = null) }
        loadAll(silent = false)
    }

    fun selectCustomRange(from: Instant, to: Instant, label: String): String? {
        val now = nowProvider().minusSeconds(1).truncatedTo(ChronoUnit.MILLIS)
        val clampedTo = if (to.isAfter(now)) now else to.truncatedTo(ChronoUnit.MILLIS)
        val cleanFrom = from.truncatedTo(ChronoUnit.MILLIS)
        val oldestAllowed = shiftUtcMonths(nowProvider(), -6).plusSeconds(60)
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
        historyLoadedAt = null
        _uiState.update {
            it.copy(
                telemetryAsc = emptyList(),
                errorMessage = null,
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
        loadGeneration++
        historyJob?.cancel()
        liveLoadJob?.cancel()
        if (!isForeground) return
        if (!silent) _uiState.update { it.copy(historyLoading = true) }
        pendingSilent = pendingSilent && silent
        requests.trySend(Unit)
    }

    private suspend fun performLoad(silent: Boolean, generation: Long) {
            val currentState = _uiState.value
            val presetRange = currentState.selectedRange
            val custom = currentState.customRange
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

            val statusResult = readResult { repository.fetchNodeStatus(nodeId) }
            val liveResult = readResult { repository.fetchLatestNodeTelemetry(nodeId) }
            if (generation != loadGeneration || !isForeground) return
            val live = liveResult.getOrNull()
                ?.takeIf { runCatching { Instant.parse(it.receivedAt) }.isSuccess }
            val presence = statusResult.getOrNull()
            val now = nowProvider()
            val candidates = listOfNotNull(
                live?.let { it.intervalSec to it.receivedAt },
                presence?.let { p -> p.intervalSec?.let { it to p.receivedAt } },
            ).mapNotNull { (interval, timestamp) ->
                val at = timestamp?.let { runCatching { Instant.parse(it) }.getOrNull() }
                if (interval in 5..30 && at != null && !at.isAfter(now.plusSeconds(5)) &&
                    !at.isBefore(now.minusSeconds(60))) at to interval else null
            }
            intervalSeconds = candidates.maxByOrNull { it.first }?.second ?: 5
            _uiState.update { state ->
                state.copy(
                    loading = false,
                    presence = statusResult.getOrNull(),
                    intervalUnknownSince = if (state.intervalUnknownSince == Instant.MAX) {
                        listOfNotNull(live?.receivedAt, presence?.receivedAt).mapNotNull {
                            runCatching { Instant.parse(it) }.getOrNull()
                        }.maxOrNull() ?: Instant.MAX
                    } else state.intervalUnknownSince,
                    latestReadFailed = liveResult.isFailure,
                    latest = if (live != null && (state.latest == null ||
                        Instant.parse(live.receivedAt).isAfter(Instant.parse(state.latest.receivedAt)))) live else state.latest,
                    acknowledgedLedOn = if (live != null && state.ledResponseAt != null &&
                        Instant.parse(live.receivedAt).isAfter(state.ledResponseAt)) null else state.acknowledgedLedOn,
                    ledResponseAt = if (live != null && state.ledResponseAt != null &&
                        Instant.parse(live.receivedAt).isAfter(state.ledResponseAt)) null else state.ledResponseAt,
                    ledUncertain = state.ledUncertain && (live == null ||
                        (state.ledUncertaintyBaseline != null && !Instant.parse(live.receivedAt).isAfter(state.ledUncertaintyBaseline))),
                    acknowledgedAlarmSilenced = if (live != null && state.alarmResponseAt != null &&
                        Instant.parse(live.receivedAt).isAfter(state.alarmResponseAt) &&
                        (live.alarmSilenced != null || !live.alertActive)) null else state.acknowledgedAlarmSilenced,
                    alarmResponseAt = if (live != null && state.alarmResponseAt != null &&
                        Instant.parse(live.receivedAt).isAfter(state.alarmResponseAt) &&
                        (live.alarmSilenced != null || !live.alertActive)) null else state.alarmResponseAt,
                    acknowledgedFan = if (live != null && state.fanResponseAt != null && Instant.parse(live.receivedAt).isAfter(state.fanResponseAt)) null else state.acknowledgedFan,
                    fanResponseAt = if (live != null && state.fanResponseAt != null && Instant.parse(live.receivedAt).isAfter(state.fanResponseAt)) null else state.fanResponseAt,
                    fanUncertain = state.fanUncertain && (live == null || (state.fanUncertaintyBaseline != null && !Instant.parse(live.receivedAt).isAfter(state.fanUncertaintyBaseline))),
                )
            }
            val cachedAt = historyLoadedAt
            val reuseHistory = silent && cachedAt != null && nowProvider().isBefore(cachedAt.plusSeconds(60))
            if (!reuseHistory && historyJob?.isActive != true) {
                _uiState.update { it.copy(historyLoading = true) }
                historyJob = viewModelScope.launch {
                    val result = readResult { loadHistory(from, to, generation) }
                    if (generation != loadGeneration || !isForeground) return@launch
                    if (result.isSuccess) historyLoadedAt = nowProvider()
                    _uiState.update { state ->
                        state.copy(
                            telemetryAsc = result.getOrNull()?.first ?: state.telemetryAsc,
                            historyLoading = false,
                            errorMessage = when {
                                result.isFailure -> mapReadError(result.exceptionOrNull())
                                result.getOrNull()?.second == true -> "Dữ liệu lịch sử chưa đầy đủ: một số khoảng vượt quá giới hạn 500 mẫu."
                                else -> null
                            },
                        )
                    }
                }
            }
    }

    private suspend fun loadHistory(from: Instant, to: Instant, generation: Long): Pair<List<TelemetryDto>, Boolean> {
        val durationMs = java.time.Duration.between(from, to).toMillis()
        // shortcut: at most 24 windows; saturated windows are incomplete until server aggregation is available.
        val count = ((durationMs + 2_399_999L) / 2_400_000L).coerceIn(1, 24).toInt()
        val windows = coroutineScope {
            (0 until count).chunked(4).flatMap { batch ->
                batch.map { i ->
                    async {
                        coroutineContext.ensureActive()
                        if (generation != loadGeneration || !isForeground) throw CancellationException("Stale history request")
                        val start = from.plusMillis(durationMs * i / count)
                        val end = from.plusMillis(durationMs * (i + 1) / count)
                        if (start.isBefore(shiftUtcMonths(nowProvider(), -6).plusSeconds(60))) {
                            throw IllegalArgumentException("History range is outside retention")
                        }
                        repository.fetchNodeTelemetry(nodeId, start.toString(), end.toString(), 500)
                    }
                }.awaitAll()
            }
        }
        return withContext(historyDispatcher) {
            val context = coroutineContext
            val seen = HashSet<String>()
            val points = ArrayList<Pair<Instant, TelemetryDto>>()
            windows.forEach { window ->
                window.forEach { point ->
                    context.ensureActive()
                    if (seen.add(point.id)) points.add(Instant.parse(point.receivedAt) to point)
                }
            }
            points.sortWith { a, b ->
                context.ensureActive()
                a.first.compareTo(b.first)
            }
            points.map { it.second } to windows.any { it.size >= 500 }
        }
    }

    private suspend fun <T> readResult(block: suspend () -> T): Result<T> = try {
        val value = block()
        coroutineContext.ensureActive()
        Result.success(value)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun sendFanAuto() = acknowledgedCommand("setFanMode", false, "auto" to null) { repository.sendSetFanModeAuto(nodeId) }

    fun sendFanManual(on: Boolean) = acknowledgedCommand("setFanMode", false, "manual" to on) { repository.sendSetFanModeManual(nodeId, on) }

    fun sendLed(on: Boolean) = acknowledgedCommand("setLed", false) { repository.sendSetLed(nodeId, on) }

    fun silenceAlarm() = acknowledgedCommand("silenceAlarm", false) { repository.sendSilenceAlarm(nodeId) }

    fun sendPing() = acknowledgedCommand("ping", true) { repository.sendPing(nodeId) }

    fun updateFanMargins(values: FanMargins) {
        if (!values.valid() || values.cmd != "setFanMargins") {
            _uiState.update { it.copy(fanMarginsMessage = "Giá trị phải hữu hạn trong 0..20; mức duy trì không vượt mức bật.") }
            return
        }
        acknowledgedCommand("setFanMargins", false, marginsTarget = values) { repository.sendFanMargins(nodeId, values) }
    }

    fun updateThresholds(values: AlertThresholds) {
        if (!values.valid()) {
            _uiState.update { it.copy(thresholdMessage = "Giá trị không hợp lệ: nhiệt độ 0..100, độ ẩm 0..100, gas nguyên 0..4095; ngưỡng hồi phục phải nhỏ hơn cảnh báo.") }
            return
        }
        acknowledgedCommand("setAlertThresholds", true, thresholdTarget = values) { repository.sendThresholds(nodeId, values) }
    }

    private fun acknowledgedCommand(cmd: String, thresholdOperation: Boolean, fanTarget: Pair<String, Boolean?>? = null, marginsTarget: FanMargins? = null, thresholdTarget: AlertThresholds? = null, send: suspend () -> com.chanhgroup.granaryiot.data.model.CommandRecordDto) {
        if (_uiState.value.commandInFlight || _uiState.value.savingConfig) return
        val commandStartedAt = nowProvider()
        _uiState.update { it.copy(commandInFlight = true, commandSuccess = false,
            commandMessage = "Đang gửi và chờ ACK ($cmd)...",
            thresholdMessage = if (thresholdOperation) "Đang chờ ACK từ node..." else it.thresholdMessage) }
        viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(15_000L) {
                    val published = send()
                    var record = published
                    var firstPoll = true
                    while (true) {
                        if (record.requestId != published.requestId) throw IllegalStateException("requestId mismatch")
                        val ack = record.response
                        if (ack != null && ack.requestId == published.requestId && ack.cmd == cmd &&
                            ((record.status == "applied" && ack.ok) || (record.status == "rejected" && !ack.ok))) break
                        if (record.status == "failed") break
                        if (!firstPoll) delay(250L)
                        firstPoll = false
                        record = repository.fetchCommand(nodeId, published.requestId)
                    }
                    record
                }
                val ack = result?.response
                val applied = result?.status == "applied" && ack?.ok == true
                val returnedMargins = ack?.state?.fanMargins()
                // Firmware stores float32 and serializes decimal values.
                fun close(a: Double, b: Double) = kotlin.math.abs(a - b) <= 0.00001
                val marginsMatch = returnedMargins != null && marginsTarget != null &&
                    close(returnedMargins.fanAhOnGm3, marginsTarget.fanAhOnGm3) &&
                    close(returnedMargins.fanAhKeepGm3, marginsTarget.fanAhKeepGm3) &&
                    close(returnedMargins.fanCoolOnC, marginsTarget.fanCoolOnC) &&
                    close(returnedMargins.fanCoolKeepC, marginsTarget.fanCoolKeepC)
                val returnedThresholds = ack?.state?.thresholds()
                val thresholdsMatch = thresholdTarget == null || (returnedThresholds != null &&
                    close(returnedThresholds.tempHighC, thresholdTarget.tempHighC) &&
                    close(returnedThresholds.tempClearC, thresholdTarget.tempClearC) &&
                    close(returnedThresholds.humidityHighPct, thresholdTarget.humidityHighPct) &&
                    close(returnedThresholds.humidityClearPct, thresholdTarget.humidityClearPct) &&
                    returnedThresholds.gasHighRaw == thresholdTarget.gasHighRaw &&
                    returnedThresholds.gasClearRaw == thresholdTarget.gasClearRaw)
                val message = when {
                    result == null -> "Hết thời gian chờ ACK; trạng thái chưa xác định."
                    result.status == "rejected" -> "Node từ chối: ${ack?.error ?: "không rõ lý do"}."
                    !applied -> "Lệnh thất bại; chưa xác nhận áp dụng."
                    cmd == "setFanMode" && (ack?.state?.validFan() != true || (fanTarget != null && (ack.state.fanMode != fanTarget.first || (fanTarget.second != null && ack.state.fanOn != fanTarget.second)))) -> "ACK thành công nhưng trạng thái quạt không hợp lệ."
                    cmd == "setLed" && ack?.state?.ledOn == null -> "ACK thành công nhưng không có trạng thái LED."
                    cmd == "setFanMargins" && returnedMargins == null -> "ACK không báo đủ biên quạt; trạng thái không rõ."
                    cmd == "setFanMargins" && !marginsMatch -> "ACK báo biên quạt khác giá trị yêu cầu."
                    thresholdOperation && returnedThresholds == null -> "ACK thành công nhưng firmware không báo đủ ngưỡng; trạng thái không rõ."
                    !thresholdsMatch -> "ACK báo ngưỡng khác giá trị yêu cầu."
                    cmd == "silenceAlarm" -> "Node đã xác nhận tắt còi & đèn báo động."
                    else -> "Node đã xác nhận lệnh $cmd."
                }
                val responseAt = result?.respondedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
                _uiState.update { state ->
                    val latestAt = state.latest?.receivedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
                    val ledAt = if (applied && ack?.state?.ledOn != null) responseAt else null
                    val useLedAck = ledAt != null && (latestAt == null || !latestAt.isAfter(ledAt)) &&
                        (state.ledResponseAt == null || !state.ledResponseAt.isAfter(ledAt)) &&
                        (!state.ledUncertain || state.ledUncertaintyBaseline == null || ledAt.isAfter(state.ledUncertaintyBaseline))
                    val uncertain = cmd == "setLed" && (result == null || (applied && (ack?.state?.ledOn == null || responseAt == null)))
                    val fanValid = ack?.state?.validFan() == true && (fanTarget == null || (ack.state.fanMode == fanTarget.first && (fanTarget.second == null || ack.state.fanOn == fanTarget.second)))
                    val fanAt = if (applied && fanValid) responseAt else null
                    val useFanAck = fanAt != null && (latestAt == null || !latestAt.isAfter(fanAt)) &&
                        (state.fanResponseAt == null || !state.fanResponseAt.isAfter(fanAt)) &&
                        (!state.fanUncertain || state.fanUncertaintyBaseline == null || fanAt.isAfter(state.fanUncertaintyBaseline))
                    val fanUnknown = cmd == "setFanMode" && (result == null || (applied && (!fanValid || responseAt == null)))
                    state.copy(commandInFlight = false, loading = if (cmd == "setFanMode") false else state.loading,
                        acknowledgedFan = when { fanUnknown -> null; useFanAck -> ack?.state; else -> state.acknowledgedFan },
                        fanResponseAt = when { fanUnknown -> null; useFanAck -> fanAt; else -> state.fanResponseAt },
                        fanUncertain = when { fanUnknown -> true; useFanAck || (cmd == "setFanMode" && applied && fanValid && responseAt != null && latestAt != null && latestAt.isAfter(responseAt)) -> false; else -> state.fanUncertain },
                        fanUncertaintyBaseline = if (fanUnknown) latestAt ?: commandStartedAt else state.fanUncertaintyBaseline,
                        fanMargins = when {
                            applied && (cmd == "ping" || cmd == "setFanMargins") -> ack?.state?.fanMargins()
                            cmd == "setFanMargins" && result == null -> null
                            else -> state.fanMargins
                        },
                        fanMarginsMessage = when {
                            applied && cmd == "setFanMargins" && returnedMargins != null && !marginsMatch -> message
                            applied && (cmd == "ping" || cmd == "setFanMargins") && returnedMargins != null -> "Biên quạt được node xác nhận."
                            applied && (cmd == "ping" || cmd == "setFanMargins") -> "Firmware không báo đủ biên quạt; trạng thái không rõ."
                            cmd == "setFanMargins" -> message
                            else -> state.fanMarginsMessage
                        },
                        commandSuccess = applied && (cmd != "setFanMargins" || marginsMatch) && (cmd != "setFanMode" || (fanValid && responseAt != null)) && (cmd != "setLed" || (ack?.state?.ledOn != null && responseAt != null)) && (!thresholdOperation || (returnedThresholds != null && thresholdsMatch)),
                        commandMessage = if ((cmd == "setLed" || cmd == "setFanMode") && applied && responseAt == null) "ACK không có thời gian hợp lệ; trạng thái chưa xác định." else message,
                        acknowledgedLedOn = when { uncertain -> null; useLedAck -> ack?.state?.ledOn; else -> state.acknowledgedLedOn },
                        ledResponseAt = when { uncertain -> null; useLedAck -> ledAt; else -> state.ledResponseAt },
                        ledUncertain = when { uncertain -> true; useLedAck || (cmd == "setLed" && applied && responseAt != null && latestAt != null && latestAt.isAfter(responseAt)) -> false; else -> state.ledUncertain },
                        ledUncertaintyBaseline = if (uncertain) latestAt ?: commandStartedAt else state.ledUncertaintyBaseline,
                        acknowledgedAlarmSilenced = if (applied && ack?.state?.alarmSilenced != null) ack.state.alarmSilenced else if (applied && cmd == "silenceAlarm") true else state.acknowledgedAlarmSilenced,
                        alarmResponseAt = if (applied && (cmd == "silenceAlarm" || ack?.state?.alarmSilenced != null)) responseAt else state.alarmResponseAt,
                        thresholds = if (thresholdOperation) { if (applied) ack?.state?.thresholds() else null } else state.thresholds,
                        thresholdMessage = if (thresholdOperation) message else state.thresholdMessage)
                }
            } catch (err: kotlinx.coroutines.CancellationException) {
                throw err
            } catch (err: Exception) {
                _uiState.update { it.copy(commandInFlight = false, loading = if (cmd == "setFanMode") false else it.loading, commandSuccess = false,
                    acknowledgedFan = if (cmd == "setFanMode") null else it.acknowledgedFan,
                    fanResponseAt = if (cmd == "setFanMode") null else it.fanResponseAt,
                    fanUncertain = cmd == "setFanMode" || it.fanUncertain,
                    fanUncertaintyBaseline = if (cmd == "setFanMode") it.latest?.receivedAt?.let { time -> runCatching { Instant.parse(time) }.getOrNull() } ?: commandStartedAt else it.fanUncertaintyBaseline,
                    commandMessage = "Không thể xác nhận ACK: ${mapControlError(err)}",
                    acknowledgedLedOn = if (cmd == "setLed") null else it.acknowledgedLedOn,
                    ledResponseAt = if (cmd == "setLed") null else it.ledResponseAt,
                    ledUncertain = cmd == "setLed" || it.ledUncertain,
                    ledUncertaintyBaseline = if (cmd == "setLed") it.latest?.receivedAt?.let { time -> runCatching { Instant.parse(time) }.getOrNull() } ?: commandStartedAt else it.ledUncertaintyBaseline,
                    fanMargins = if (cmd == "setFanMargins") null else it.fanMargins,
                    fanMarginsMessage = if (cmd == "setFanMargins") "Không thể xác nhận biên quạt từ node." else it.fanMarginsMessage,
                    thresholds = if (thresholdOperation) null else it.thresholds,
                    thresholdMessage = if (thresholdOperation) "Không thể đọc ngưỡng từ node." else it.thresholdMessage) }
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
        if (_uiState.value.commandInFlight || _uiState.value.savingConfig) return
        val state = _uiState.value
        // Compare server observations only; the phone clock may be ahead of the server.
        val startedAt = listOfNotNull(state.latest?.receivedAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
            state.presence?.receivedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }, state.intervalAckAt,
            state.intervalUnknownSince).maxOrNull() ?: Instant.MAX
        _uiState.update { it.copy(savingConfig = true, configSuccess = false, configMessage = "Đang chờ ACK cấu hình...") }
        viewModelScope.launch {
            try {
                val record = withTimeoutOrNull(15_000L) {
                    val published = repository.sendIntervalConfig(nodeId, intervalSec)
                    require(published.requestId.isNotBlank())
                    var current = published
                    var firstPoll = true
                    while (true) {
                        require(current.requestId == published.requestId)
                        val ack = current.response
                        if (ack != null && ack.requestId == published.requestId && ack.type == "configAck" &&
                            ((current.status == "applied" && ack.ok) || (current.status == "rejected" && !ack.ok))) break
                        if (current.status == "failed") break
                        if (!firstPoll) delay(250L)
                        firstPoll = false
                        current = repository.fetchConfig(nodeId, published.requestId)
                    }
                    current
                }
                val ack = record?.response
                val at = record?.respondedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
                val applied = record?.status == "applied" && ack?.ok == true && ack.intervalSec in 5..30 && at != null
                val unknown = record == null || (record.status == "applied" && !applied)
                _uiState.update { state ->
                    state.copy(
                        intervalAck = if (applied) ack?.intervalSec else if (unknown) null else state.intervalAck,
                        intervalAckAt = if (applied) at else if (unknown) null else state.intervalAckAt,
                        intervalUnknownSince = if (unknown) startedAt else if (applied) null else state.intervalUnknownSince,
                        configSuccess = applied && ack?.intervalSec == intervalSec,
                        configMessage = when {
                            unknown -> "Không xác nhận được ACK; chu kỳ chưa xác định."
                            record?.status == "rejected" -> "Node từ chối: ${ack?.error ?: "không rõ lý do"}."
                            !applied -> "Gửi cấu hình thất bại; chưa xác nhận áp dụng."
                            ack?.intervalSec != intervalSec -> "Node xác nhận chu kỳ ${ack?.intervalSec}s, khác giá trị yêu cầu."
                            else -> "Node đã xác nhận chu kỳ ${ack?.intervalSec}s."
                        },
                    )
                }
            } catch (err: CancellationException) {
                throw err
            } catch (err: Exception) {
                _uiState.update { it.copy(intervalAck = null, intervalAckAt = null, intervalUnknownSince = startedAt,
                    configSuccess = false, configMessage = "Không xác nhận được ACK; chu kỳ chưa xác định. ${mapControlError(err)}") }
            } finally {
                _uiState.update { it.copy(savingConfig = false) }
            }
        }
    }

    private fun mapReadError(error: Throwable?): String = when (error) {
        is IllegalArgumentException -> "Khoảng thời gian truy vấn đã vượt quá giới hạn 6 tháng; vui lòng chọn lại."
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
        else -> "Lỗi mạng khi gửi lệnh; không thể xác định node đã nhận lệnh hay chưa."
    }

    override fun onCleared() {
        timerJob?.cancel()
        historyJob?.cancel()
        pollJob?.cancel()
        super.onCleared()
    }

    companion object {
        private fun shiftUtcMonths(instant: Instant, months: Long): Instant =
            ZonedDateTime.ofInstant(instant, ZoneOffset.UTC).plusMonths(months).toInstant()
    }
}
