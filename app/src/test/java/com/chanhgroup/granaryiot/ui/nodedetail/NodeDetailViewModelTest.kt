package com.chanhgroup.granaryiot.ui.nodedetail

import com.chanhgroup.granaryiot.FakeGranaryRepository
import com.chanhgroup.granaryiot.ui.components.gasReading
import com.chanhgroup.granaryiot.ui.components.gasPointsConnect
import com.chanhgroup.granaryiot.ui.components.gasSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NodeDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `polls at confirmed interval and falls back after invalid or failed reads`() = runTest {
        val now = Instant.parse("2026-12-17T10:00:00Z")
        var interval = 30
        var fail = false
        var calls = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeStatus(nodeId: String): com.chanhgroup.granaryiot.data.model.NodePresenceDto {
                calls++
                if (fail) error("offline")
                return super.fetchNodeStatus(nodeId).copy(intervalSec = interval)
            }
            override suspend fun fetchLatestNodeTelemetry(nodeId: String) =
                if (fail) throw IllegalStateException("offline") else sampleTelemetry(nodeId).copy(intervalSec = interval)
        }
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { now }, historyDispatcher = dispatcher)
        runCurrent()
        advanceTimeBy(29_999); runCurrent(); assertEquals(1, calls)
        advanceTimeBy(1); runCurrent(); assertEquals(2, calls)
        interval = 4
        vm.refresh(); runCurrent()
        advanceTimeBy(5_000); runCurrent(); assertEquals(4, calls)
        interval = 10
        vm.refresh(); runCurrent()
        advanceTimeBy(10_000); runCurrent(); assertEquals(6, calls)
        fail = true
        vm.refresh(); runCurrent()
        advanceTimeBy(5_000); runCurrent(); assertEquals(8, calls)
        vm.setForeground(false)
    }

    @Test
    fun `slow failed read schedules fallback from completion`() = runTest {
        val now = Instant.parse("2026-12-17T10:00:00Z")
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeStatus(nodeId: String): com.chanhgroup.granaryiot.data.model.NodePresenceDto {
                calls++
                if (calls == 2) { gate.await(); error("offline") }
                return super.fetchNodeStatus(nodeId).copy(intervalSec = 30)
            }
            override suspend fun fetchLatestNodeTelemetry(nodeId: String) =
                if (calls == 2) throw IllegalStateException("offline") else sampleTelemetry(nodeId).copy(intervalSec = 30)
        }
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { now }, historyDispatcher = dispatcher)
        runCurrent()
        vm.refresh(); runCurrent()
        advanceTimeBy(30_000); runCurrent()
        assertEquals(2, calls)
        gate.complete(Unit); runCurrent()
        advanceTimeBy(4_999); runCurrent(); assertEquals(2, calls)
        advanceTimeBy(1); runCurrent(); assertEquals(3, calls)
        vm.setForeground(false)
    }

    @Test
    fun `slow cancelled load serializes resume and latest range wins`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var active = 0
        var maxActive = 0
        val ranges = mutableListOf<String>()
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeStatus(nodeId: String): com.chanhgroup.granaryiot.data.model.NodePresenceDto {
                active++
                maxActive = maxOf(maxActive, active)
                try {
                    if (ranges.isEmpty()) withContext(NonCancellable) { gate.await() }
                    return super.fetchNodeStatus(nodeId)
                } finally { active-- }
            }
            override suspend fun fetchNodeTelemetry(nodeId: String, fromUtc: String, toUtc: String, limit: Int): List<com.chanhgroup.granaryiot.data.model.TelemetryDto> {
                ranges.add(fromUtc)
                return super.fetchNodeTelemetry(nodeId, fromUtc, toUtc, limit)
            }
        }
        val now = Instant.parse("2026-12-17T10:00:00Z")
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { now }, historyDispatcher = dispatcher)
        runCurrent()
        vm.refresh()
        vm.selectRange(HistoryRange.SEVEN_DAYS)
        vm.setForeground(false)
        advanceTimeBy(20_000); runCurrent()
        vm.setForeground(true)
        vm.selectRange(HistoryRange.TWENTY_FOUR_HOURS)
        runCurrent()
        assertEquals(1, active)
        gate.complete(Unit); runCurrent()
        assertEquals(1, maxActive)
        assertEquals(24, ranges.size)
        assertEquals(now.minusSeconds(1 + 24 * 3600).toString(), ranges.first())
        vm.setForeground(false)
    }

    @Test
    fun `range change cancels slow live load and shows history loading until completion`() = runTest {
        val liveGate = CompletableDeferred<Unit>()
        val historyGate = CompletableDeferred<Unit>()
        var statusCalls = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeStatus(nodeId: String): com.chanhgroup.granaryiot.data.model.NodePresenceDto {
                statusCalls++
                if (statusCalls == 1) liveGate.await()
                return super.fetchNodeStatus(nodeId)
            }
            override suspend fun fetchNodeTelemetry(nodeId: String, fromUtc: String, toUtc: String, limit: Int): List<com.chanhgroup.granaryiot.data.model.TelemetryDto> {
                historyGate.await()
                return super.fetchNodeTelemetry(nodeId, fromUtc, toUtc, limit)
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        runCurrent()
        vm.selectRange(HistoryRange.SEVEN_DAYS)
        runCurrent()
        assertEquals(2, statusCalls)
        assertFalse(vm.uiState.value.loading)
        assertTrue(vm.uiState.value.historyLoading)
        assertTrue(vm.uiState.value.telemetryAsc.isEmpty())
        historyGate.complete(Unit)
        runCurrent()
        assertFalse(vm.uiState.value.historyLoading)
        vm.setForeground(false)
    }

    @Test
    fun `long history covers range with bounded windows and warns on saturation`() = runTest {
        val now = Instant.parse("2026-12-17T10:00:00Z")
        val windows = mutableListOf<Pair<Instant, Instant>>()
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeTelemetry(nodeId: String, fromUtc: String, toUtc: String, limit: Int): List<com.chanhgroup.granaryiot.data.model.TelemetryDto> {
                val from = Instant.parse(fromUtc)
                val to = Instant.parse(toUtc)
                windows.add(from to to)
                return (0 until 500).map { i ->
                    sampleTelemetry(nodeId).copy(id = "${windows.size}-$i", receivedAt = to.minusSeconds((500 - i).toLong()).toString())
                }
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { now }, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        runCurrent()
        windows.clear()
        vm.selectRange(HistoryRange.TWENTY_EIGHT_DAYS); runCurrent()
        assertEquals(24, windows.size)
        assertEquals(now.minusSeconds(1 + 28 * 86400L), windows.first().first)
        assertEquals(now.minusSeconds(1), windows.last().second)
        assertTrue(windows.zipWithNext().all { (a, b) -> a.second == b.first })
        assertEquals(12_000, vm.uiState.value.telemetryAsc.size)
        assertNotNull(vm.uiState.value.errorMessage)
        vm.setForeground(false)
    }

    @Test
    fun `history requests are bounded parallel and cancellation discards stale results`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var active = 0
        var maxActive = 0
        var started = 0
        var cancelled = 0
        var slow = false
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeTelemetry(nodeId: String, fromUtc: String, toUtc: String, limit: Int): List<com.chanhgroup.granaryiot.data.model.TelemetryDto> {
                if (!slow) return super.fetchNodeTelemetry(nodeId, fromUtc, toUtc, limit)
                started++
                active++
                maxActive = maxOf(maxActive, active)
                try {
                    gate.await()
                    return listOf(sampleTelemetry(nodeId).copy(id = "stale"))
                } finally {
                    active--
                    cancelled++
                }
            }
        }
        val now = Instant.parse("2026-12-17T10:00:00Z")
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { now }, autoPollIntervalMs = 0, historyDispatcher = dispatcher)
        runCurrent()
        slow = true
        vm.selectRange(HistoryRange.TWENTY_EIGHT_DAYS); runCurrent()
        assertEquals(4, started)
        assertEquals(4, maxActive)
        slow = false
        vm.selectRange(HistoryRange.ONE_HOUR); runCurrent()
        assertEquals(4, cancelled)
        assertEquals(0, active)
        assertTrue(vm.uiState.value.telemetryAsc.none { it.id == "stale" })
        gate.complete(Unit); runCurrent()
        assertEquals(4, started)
        vm.setForeground(false)
    }

    @Test
    fun `history deduplicates by first window and sorts timestamps`() = runTest {
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeTelemetry(nodeId: String, fromUtc: String, toUtc: String, limit: Int): List<com.chanhgroup.granaryiot.data.model.TelemetryDto> {
                val start = Instant.parse(fromUtc)
                val point = sampleTelemetry(nodeId)
                return listOf(
                    point.copy(id = "duplicate", receivedAt = start.plusSeconds(10).toString()),
                    point.copy(id = fromUtc, receivedAt = start.toString()),
                )
            }
        }
        val now = Instant.parse("2026-12-17T10:00:00Z")
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { now }, autoPollIntervalMs = 0, historyDispatcher = dispatcher)
        runCurrent()
        vm.selectRange(HistoryRange.TWENTY_FOUR_HOURS); runCurrent()
        val points = vm.uiState.value.telemetryAsc
        assertEquals(25, points.size)
        assertEquals(now.minusSeconds(1 + 24 * 3600).plusSeconds(10).toString(), points.single { it.id == "duplicate" }.receivedAt)
        assertEquals(points.map { Instant.parse(it.receivedAt) }.sorted(), points.map { Instant.parse(it.receivedAt) })
        assertNull(vm.uiState.value.errorMessage)
        vm.setForeground(false)
    }

    @Test
    fun `fan ACK during a load does not stop polling`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeStatus(nodeId: String): com.chanhgroup.granaryiot.data.model.NodePresenceDto {
                calls++
                if (calls == 1) gate.await()
                return super.fetchNodeStatus(nodeId)
            }
            override suspend fun fetchCommand(nodeId: String, requestId: String) =
                com.chanhgroup.granaryiot.data.model.CommandRecordDto("c", nodeId, requestId, "applied",
                    com.chanhgroup.granaryiot.data.model.CommandAckDto(requestId, "setFanMode", true, null,
                        com.chanhgroup.granaryiot.data.model.CommandStateDto(fanOn = true, fanMode = "manual", fanStatus = "on_manual")),
                    "2026-12-17T10:00:01Z")
        }
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { Instant.parse("2026-12-17T10:00:00Z") }, historyDispatcher = dispatcher)
        runCurrent()
        vm.sendFanManual(true); runCurrent()
        gate.complete(Unit); runCurrent()
        advanceTimeBy(10_000); runCurrent()
        assertTrue(calls >= 2)
        vm.setForeground(false)
    }

    @Test
    fun `slow history does not block live polling and retains spikes and gaps`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var liveCalls = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchLatestNodeTelemetry(nodeId: String): com.chanhgroup.granaryiot.data.model.TelemetryDto {
                liveCalls++
                return sampleTelemetry(nodeId)
            }
            override suspend fun fetchNodeTelemetry(nodeId: String, fromUtc: String, toUtc: String, limit: Int): List<com.chanhgroup.granaryiot.data.model.TelemetryDto> {
                gate.await()
                return (0 until 100).map { i -> sampleTelemetry(nodeId).copy(
                    id = "$i", receivedAt = Instant.parse(fromUtc).plusSeconds(i.toLong()).toString(),
                    temperatureC = if (i == 42) 99.0 else 20.0,
                    gasRaw = if (i == 43) null else 100, gasWarmup = false,
                ) }
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { Instant.parse("2026-12-17T10:00:00Z") }, historyDispatcher = dispatcher)
        runCurrent()
        assertNotNull(vm.uiState.value.latest)
        advanceTimeBy(10_000); runCurrent()
        assertTrue(liveCalls >= 2)
        gate.complete(Unit); runCurrent()
        assertTrue(vm.uiState.value.telemetryAsc.any { it.temperatureC == 99.0 })
        assertTrue(vm.uiState.value.telemetryAsc.any { it.gasRaw == null })
        vm.setForeground(false)
    }

    @Test
    fun `custom retention boundary uses current time and rejects ranges that age out`() = runTest {
        var now = Instant.parse("2026-12-17T12:00:00Z")
        val vm = NodeDetailViewModel("node-01", FakeGranaryRepository(), nowProvider = { now }, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        runCurrent()
        assertNotNull(vm.selectCustomRange(Instant.parse("2026-06-17T12:00:00Z"), Instant.parse("2026-06-18T12:00:00Z"), "edge"))
        assertNull(vm.selectCustomRange(Instant.parse("2026-06-17T12:01:00Z"), Instant.parse("2026-06-18T12:00:00Z"), "edge"))
        runCurrent()
        now = now.plusSeconds(120)
        vm.refresh(); runCurrent()
        assertNotNull(vm.uiState.value.errorMessage)
        vm.setForeground(false)
    }

    @Test
    fun `failed range change clears old history and reports failure`() = runTest {
        var fail = false
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeTelemetry(nodeId: String, fromUtc: String, toUtc: String, limit: Int): List<com.chanhgroup.granaryiot.data.model.TelemetryDto> {
                if (fail) error("offline")
                return super.fetchNodeTelemetry(nodeId, fromUtc, toUtc, limit)
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        runCurrent()
        assertTrue(vm.uiState.value.telemetryAsc.isNotEmpty())
        fail = true
        vm.selectRange(HistoryRange.SEVEN_DAYS); runCurrent()
        assertTrue(vm.uiState.value.telemetryAsc.isEmpty())
        assertNotNull(vm.uiState.value.errorMessage)
        vm.setForeground(false)
    }

    @Test
    fun `gas chart excludes missing warmup unknown and invalid values and preserves gaps`() {
        val sample = FakeGranaryRepository.sampleTelemetry("node-01")
        assertNull(gasReading(sample))
        assertNull(gasReading(sample.copy(gasRaw = 0)))
        assertNull(gasReading(sample.copy(gasRaw = 100, gasWarmup = true)))
        assertNull(gasReading(sample.copy(gasRaw = 4096, gasWarmup = false)))
        assertEquals(0.0, gasReading(sample.copy(gasRaw = 0, gasWarmup = false)))
        assertEquals(4095.0, gasReading(sample.copy(gasRaw = 4095, gasWarmup = false)))
        assertTrue(gasPointsConnect(0, 1))
        assertFalse(gasPointsConnect(0, 2))
        assertTrue(gasSummary(sample).contains("cảnh báo chưa rõ"))
        assertTrue(gasSummary(sample.copy(gasRaw = 100, gasWarmup = true, gasAlertActive = true)).contains("100 ADC • đang làm nóng • cảnh báo"))
    }

    @Test
    fun `loads status and telemetry, sends control commands, and validates intervalSec`() = runTest {
        val vm = NodeDetailViewModel(
            nodeId = "node-01",
            repository = object : FakeGranaryRepository() {
                override suspend fun fetchCommand(nodeId: String, requestId: String) =
                    com.chanhgroup.granaryiot.data.model.CommandRecordDto("c", nodeId, requestId, "applied",
                        com.chanhgroup.granaryiot.data.model.CommandAckDto(requestId, "setFanMode", true,
                            state = com.chanhgroup.granaryiot.data.model.CommandStateDto(fanOn = true, fanMode = "manual", fanStatus = "on_manual")), "2026-12-17T12:00:00Z")
            },
            historyDispatcher = dispatcher, autoPollIntervalMs = 0L,
        )
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.telemetryAsc.size)
        assertEquals(true, vm.uiState.value.presence?.online)

        vm.sendFanManual(true)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.commandInFlight)
        assertTrue(vm.uiState.value.commandSuccess)

        vm.updateIntervalSec(3)
        assertFalse(vm.uiState.value.configSuccess)
        assertTrue(vm.uiState.value.configMessage?.contains("5 đến 30") == true)

        vm.updateIntervalSec(15)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.configSuccess)
        assertTrue(vm.uiState.value.configMessage?.contains("15s") == true)
    }

    @Test
    fun `config ACK uses reported interval and timeout remains unknown until newer observation`() = runTest {
        val now = Instant.parse("2026-12-17T12:00:00Z")
        var live = FakeGranaryRepository.sampleTelemetry("node-01").copy(receivedAt = now.minusSeconds(10).toString(), intervalSec = 10)
        var timeout = false
        var sends = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchLatestNodeTelemetry(nodeId: String) = live
            override suspend fun fetchNodeStatus(nodeId: String) = super.fetchNodeStatus(nodeId).copy(receivedAt = now.minusSeconds(20).toString())
            override suspend fun sendIntervalConfig(nodeId: String, intervalSec: Int): com.chanhgroup.granaryiot.data.model.ConfigRecordDto {
                sends++
                return super.sendIntervalConfig(nodeId, intervalSec)
            }
            override suspend fun fetchConfig(nodeId: String, requestId: String): com.chanhgroup.granaryiot.data.model.ConfigRecordDto =
                if (timeout) super.sendIntervalConfig(nodeId, 20) else
                    super.fetchConfig(nodeId, requestId).copy(response = com.chanhgroup.granaryiot.data.model.ConfigAckDto(requestId, "configAck", true, 12), respondedAt = now.toString())
        }
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { now }, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        runCurrent()
        vm.updateIntervalSec(15); vm.updateIntervalSec(20); runCurrent()
        assertEquals(1, sends)
        assertEquals(12, vm.uiState.value.appliedIntervalSec)
        assertFalse(vm.uiState.value.configSuccess)
        live = live.copy(receivedAt = now.plusSeconds(1).toString(), intervalSec = 18)
        vm.refresh(); runCurrent()
        assertEquals(18, vm.uiState.value.appliedIntervalSec)
        timeout = true
        vm.updateIntervalSec(20); runCurrent()
        advanceTimeBy(15_001); runCurrent()
        assertFalse(vm.uiState.value.savingConfig)
        assertNull(vm.uiState.value.appliedIntervalSec)
        live = live.copy(receivedAt = now.plusSeconds(2).toString(), intervalSec = 20)
        vm.refresh(); runCurrent()
        assertEquals(20, vm.uiState.value.appliedIntervalSec)
    }

    @Test
    fun `interval timeout recovers from newer server observation despite phone clock skew`() = runTest {
        val serverTime = Instant.parse("2026-12-17T12:00:00Z")
        var live = FakeGranaryRepository.sampleTelemetry("node-01").copy(receivedAt = serverTime.toString(), intervalSec = 10)
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchLatestNodeTelemetry(nodeId: String) = live
            override suspend fun fetchNodeStatus(nodeId: String) = super.fetchNodeStatus(nodeId).copy(receivedAt = serverTime.minusSeconds(1).toString())
            override suspend fun fetchConfig(nodeId: String, requestId: String) = super.sendIntervalConfig(nodeId, 20)
        }
        val vm = NodeDetailViewModel("node-01", repo, nowProvider = { serverTime.plusSeconds(3600) }, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        runCurrent()
        vm.updateIntervalSec(20); runCurrent()
        advanceTimeBy(15_001); runCurrent()
        assertNull(vm.uiState.value.appliedIntervalSec)
        live = live.copy(receivedAt = serverTime.minusSeconds(1).toString(), intervalSec = 15)
        vm.refresh(); runCurrent()
        assertNull(vm.uiState.value.appliedIntervalSec)
        live = live.copy(receivedAt = serverTime.plusSeconds(1).toString(), intervalSec = 20)
        vm.refresh(); runCurrent()
        assertEquals(20, vm.uiState.value.appliedIntervalSec)
    }

    @Test
    fun `fan ACK ordering rejection timeout and invalid state`() = runTest {
        var live = FakeGranaryRepository.sampleTelemetry("node-01").copy(receivedAt = "2026-12-17T11:59:00Z")
        var status = "applied"
        var ackId = "req-2"
        var fan = com.chanhgroup.granaryiot.data.model.CommandStateDto(fanOn = true, fanMode = "manual", fanStatus = "on_manual")
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchLatestNodeTelemetry(nodeId: String) = live
            override suspend fun fetchCommand(nodeId: String, requestId: String) =
                com.chanhgroup.granaryiot.data.model.CommandRecordDto("c", nodeId, requestId, status,
                    com.chanhgroup.granaryiot.data.model.CommandAckDto(ackId, "setFanMode", status == "applied", "sensor_unavailable", fan), "2026-12-17T11:59:10Z")
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        advanceUntilIdle()
        vm.sendFanManual(true); advanceUntilIdle()
        assertTrue(vm.uiState.value.commandSuccess)
        assertEquals(true, vm.uiState.value.acknowledgedFan?.fanOn)
        live = live.copy(receivedAt = "2026-12-17T11:59:05Z")
        vm.refresh(); advanceUntilIdle()
        assertEquals(true, vm.uiState.value.acknowledgedFan?.fanOn)
        status = "rejected"
        vm.sendFanManual(true); advanceUntilIdle()
        assertFalse(vm.uiState.value.commandSuccess)
        assertTrue(vm.uiState.value.commandMessage!!.contains("sensor_unavailable"))
        assertEquals(true, vm.uiState.value.acknowledgedFan?.fanOn)
        status = "applied"; ackId = "wrong"
        vm.sendFanManual(true); advanceUntilIdle()
        assertTrue(vm.uiState.value.fanUncertain)
        assertFalse(vm.uiState.value.commandSuccess)
        vm.refresh(); advanceUntilIdle()
        assertTrue(vm.uiState.value.fanUncertain)
        live = live.copy(receivedAt = "2026-12-17T11:59:11Z")
        vm.refresh(); advanceUntilIdle()
        assertFalse(vm.uiState.value.fanUncertain)
        ackId = "req-2"; fan = fan.copy(fanStatus = "unknown")
        vm.sendFanManual(true); advanceUntilIdle()
        assertFalse(vm.uiState.value.commandSuccess)
        assertTrue(vm.uiState.value.fanUncertain)
    }

    @Test
    fun `threshold validation and correlated ACKs control displayed state`() = runTest {
        val values = com.chanhgroup.granaryiot.data.model.AlertThresholds(35.0, 34.0, 75.0, 72.0, 500, 400)
        assertTrue(values.valid())
        assertFalse(values.copy(tempHighC = Double.NaN).valid())
        assertFalse(values.copy(humidityClearPct = 75.0).valid())
        assertFalse(values.copy(gasHighRaw = 4096).valid())
        assertTrue(values.copy(tempHighC = 100.0, tempClearC = 0.0, humidityHighPct = 100.0, humidityClearPct = 0.0, gasHighRaw = 4095, gasClearRaw = 0).valid())
        assertFalse(values.copy(tempClearC = -1.0).valid())
        assertFalse(values.copy(tempHighC = 100.1).valid())
        assertFalse(values.copy(tempClearC = 35.0).valid())
        assertFalse(values.copy(humidityClearPct = -1.0).valid())
        assertFalse(values.copy(humidityHighPct = 100.1).valid())
        assertFalse(values.copy(gasClearRaw = -1).valid())
        assertFalse(values.copy(gasClearRaw = 500).valid())
        val legacy = com.chanhgroup.granaryiot.data.model.CommandStateDto(tempHighC = 2.5, tempClearC = -5.0, humidityHighPct = 75.5, humidityClearPct = 72.0, gasHighRaw = 500, gasClearRaw = 400)
        assertEquals(-5.0, legacy.thresholds()!!.tempClearC, 0.0)
        assertFalse(legacy.thresholds()!!.valid())
        assertNull(legacy.copy(gasHighRaw = 4096).thresholds())
        var sent = 0
        var status = "applied"
        var ackId = "req-6"
        var gasHigh = 500
        val repo = object : FakeGranaryRepository() {
            override suspend fun sendThresholds(nodeId: String, thresholds: com.chanhgroup.granaryiot.data.model.AlertThresholds): com.chanhgroup.granaryiot.data.model.CommandRecordDto {
                sent++
                return super.sendThresholds(nodeId, thresholds)
            }
            override suspend fun fetchCommand(nodeId: String, requestId: String): com.chanhgroup.granaryiot.data.model.CommandRecordDto {
                val state = com.chanhgroup.granaryiot.data.model.CommandStateDto(true, 35.0, 34.0, 75.0, 72.0, gasHigh, 400)
                return com.chanhgroup.granaryiot.data.model.CommandRecordDto("c", nodeId, requestId, status,
                    com.chanhgroup.granaryiot.data.model.CommandAckDto(ackId, "setAlertThresholds", status == "applied", "unsupported_command", state))
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        advanceUntilIdle()
        vm.updateThresholds(values.copy(gasClearRaw = 500))
        assertEquals(0, sent)
        vm.updateThresholds(values)
        advanceUntilIdle()
        assertEquals(values, vm.uiState.value.thresholds)
        assertNull(vm.uiState.value.acknowledgedLedOn)
        gasHigh = 501
        vm.updateThresholds(values)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.commandSuccess)
        assertEquals(501, vm.uiState.value.thresholds!!.gasHighRaw)
        assertTrue(vm.uiState.value.thresholdMessage!!.contains("khác"))
        gasHigh = 500
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.uiState.value.acknowledgedLedOn)
        status = "rejected"
        vm.updateThresholds(values)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.commandSuccess)
        assertTrue(vm.uiState.value.commandMessage!!.contains("từ chối"))
        ackId = "other"
        vm.updateThresholds(values)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.commandMessage!!.contains("Hết thời gian"))
    }

    @Test
    fun `fan margins require valid input and confirmed ACK`() = runTest {
        val values = com.chanhgroup.granaryiot.data.model.FanMargins(1.1, 0.1, 2.2, 1.0)
        assertTrue(values.valid())
        assertTrue(values.copy(fanAhOnGm3 = 0.1).valid())
        assertFalse(values.copy(fanAhOnGm3 = Double.NaN).valid())
        assertFalse(values.copy(fanCoolOnC = Double.POSITIVE_INFINITY).valid())
        assertFalse(values.copy(fanAhKeepGm3 = -0.1).valid())
        assertFalse(values.copy(fanCoolOnC = 20.1).valid())
        assertFalse(values.copy(fanCoolKeepC = 2.3).valid())
        var sent = 0
        var cmd = "ping"
        var includeMargins = false
        var returned = values
        var ackMatches = true
        var status = "applied"
        val repo = object : FakeGranaryRepository() {
            override suspend fun sendFanMargins(nodeId: String, margins: com.chanhgroup.granaryiot.data.model.FanMargins): com.chanhgroup.granaryiot.data.model.CommandRecordDto {
                sent++
                cmd = "setFanMargins"
                return super.sendFanMargins(nodeId, margins)
            }
            override suspend fun sendPing(nodeId: String): com.chanhgroup.granaryiot.data.model.CommandRecordDto { cmd = "ping"; return super.sendPing(nodeId) }
            override suspend fun fetchCommand(nodeId: String, requestId: String): com.chanhgroup.granaryiot.data.model.CommandRecordDto {
                val state = if (includeMargins) com.chanhgroup.granaryiot.data.model.CommandStateDto(fanAhOnGm3 = returned.fanAhOnGm3, fanAhKeepGm3 = returned.fanAhKeepGm3, fanCoolOnC = returned.fanCoolOnC, fanCoolKeepC = returned.fanCoolKeepC) else com.chanhgroup.granaryiot.data.model.CommandStateDto()
                return com.chanhgroup.granaryiot.data.model.CommandRecordDto("c", nodeId, requestId, status, com.chanhgroup.granaryiot.data.model.CommandAckDto(requestId, if (ackMatches) cmd else "other", status == "applied", "unsupported_command", state))
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        advanceUntilIdle()
        assertNull(vm.uiState.value.fanMargins)
        vm.sendPing(); advanceUntilIdle()
        assertNull(vm.uiState.value.fanMargins)
        vm.updateFanMargins(values.copy(fanAhKeepGm3 = 3.0)); assertEquals(0, sent)
        includeMargins = true
        vm.sendPing(); advanceUntilIdle()
        assertEquals(values, vm.uiState.value.fanMargins)
        status = "rejected"
        vm.updateFanMargins(values); advanceUntilIdle()
        assertEquals(values, vm.uiState.value.fanMargins)
        status = "applied"; includeMargins = false
        vm.updateFanMargins(values); advanceUntilIdle()
        assertNull(vm.uiState.value.fanMargins)
        assertFalse(vm.uiState.value.commandSuccess)
        includeMargins = true
        vm.updateFanMargins(values); advanceUntilIdle()
        assertEquals(values, vm.uiState.value.fanMargins)
        assertTrue(vm.uiState.value.commandSuccess)
        returned = values.copy(fanAhOnGm3 = 1.1f.toDouble(), fanAhKeepGm3 = 0.1f.toDouble(), fanCoolOnC = 2.2f.toDouble())
        vm.updateFanMargins(values); advanceUntilIdle()
        assertTrue(vm.uiState.value.commandSuccess)
        assertEquals(returned, vm.uiState.value.fanMargins)
        for (different in listOf(values.copy(fanAhOnGm3 = 1.2), values.copy(fanAhKeepGm3 = 0.2),
            values.copy(fanCoolOnC = 2.3), values.copy(fanCoolKeepC = 1.1))) {
            returned = different
            vm.updateFanMargins(values); advanceUntilIdle()
            assertFalse(vm.uiState.value.commandSuccess)
            assertEquals(different, vm.uiState.value.fanMargins)
            assertTrue(vm.uiState.value.commandMessage!!.contains("khác"))
            assertEquals(vm.uiState.value.commandMessage, vm.uiState.value.fanMarginsMessage)
        }
        ackMatches = false
        vm.updateFanMargins(values); advanceUntilIdle()
        assertFalse(vm.uiState.value.commandSuccess)
        assertNull(vm.uiState.value.fanMargins)
        assertTrue(vm.uiState.value.fanMarginsMessage!!.contains("chưa xác định"))
        ackMatches = true
        vm.sendPing(); advanceUntilIdle()
        assertEquals(returned, vm.uiState.value.fanMargins)
    }

    @Test
    fun `LED ACK is superseded only by newer telemetry and stale ping cannot override it`() = runTest {
        var live = FakeGranaryRepository.sampleTelemetry("node-01").copy(receivedAt = "2026-12-17T11:59:00Z", ledOn = false)
        var command = "setLed"
        var responseAt = "2026-12-17T11:59:10Z"
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchLatestNodeTelemetry(nodeId: String) = live
            override suspend fun fetchCommand(nodeId: String, requestId: String) =
                com.chanhgroup.granaryiot.data.model.CommandRecordDto("c", nodeId, requestId, "applied",
                    com.chanhgroup.granaryiot.data.model.CommandAckDto(requestId, command, true, state = com.chanhgroup.granaryiot.data.model.CommandStateDto(ledOn = true)), responseAt)
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        advanceUntilIdle()
        vm.sendLed(true)
        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.acknowledgedLedOn)
        live = live.copy(receivedAt = "2026-12-17T11:59:05Z")
        vm.refresh(); advanceUntilIdle()
        assertEquals(true, vm.uiState.value.acknowledgedLedOn)
        live = live.copy(receivedAt = "2026-12-17T11:59:11Z")
        vm.refresh(); advanceUntilIdle()
        assertNull(vm.uiState.value.acknowledgedLedOn)
        assertEquals(false, vm.uiState.value.latest?.ledOn)
        command = "ping"
        vm.sendPing(); advanceUntilIdle()
        assertNull(vm.uiState.value.acknowledgedLedOn)
        responseAt = "2026-12-17T11:59:12Z"
        vm.sendPing(); advanceUntilIdle()
        assertEquals(true, vm.uiState.value.acknowledgedLedOn)
    }

    @Test
    fun `LED timeout remains uncertain until newer telemetry arrives`() = runTest {
        var live = FakeGranaryRepository.sampleTelemetry("node-01").copy(receivedAt = "2026-12-17T11:59:00Z")
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchLatestNodeTelemetry(nodeId: String) = live
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        advanceUntilIdle()
        vm.sendLed(false); advanceUntilIdle()
        assertTrue(vm.uiState.value.ledUncertain)
        assertTrue(vm.uiState.value.commandMessage!!.contains("Hết thời gian"))
        vm.refresh(); advanceUntilIdle()
        assertTrue(vm.uiState.value.ledUncertain)
        live = live.copy(receivedAt = "2026-12-17T11:59:01Z", ledOn = false)
        vm.refresh(); advanceUntilIdle()
        assertFalse(vm.uiState.value.ledUncertain)
        assertEquals(false, vm.uiState.value.latest?.ledOn)
    }

    @Test
    fun `uncertainty without baseline ignores telemetry before command`() = runTest {
        val now = Instant.parse("2026-12-17T12:00:00Z")
        for (fan in listOf(false, true)) {
            var live: com.chanhgroup.granaryiot.data.model.TelemetryDto? = null
            val repo = object : FakeGranaryRepository() {
                override suspend fun fetchLatestNodeTelemetry(nodeId: String) = live
            }
            val vm = NodeDetailViewModel("node-01", repo, nowProvider = { now }, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
            advanceUntilIdle()
            if (fan) vm.sendFanManual(true) else vm.sendLed(true)
            advanceUntilIdle()
            fun uncertain() = if (fan) vm.uiState.value.fanUncertain else vm.uiState.value.ledUncertain
            assertTrue(uncertain())
            live = FakeGranaryRepository.sampleTelemetry("node-01").copy(receivedAt = now.minusSeconds(1).toString())
            vm.refresh(); advanceUntilIdle(); assertTrue(uncertain())
            live = live.copy(receivedAt = now.plusSeconds(1).toString())
            vm.refresh(); advanceUntilIdle(); assertFalse(uncertain())
        }
    }

    @Test
    fun `ACK polling starts immediately and retries at 250ms`() = runTest {
        var polls = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchCommand(nodeId: String, requestId: String): com.chanhgroup.granaryiot.data.model.CommandRecordDto {
                polls++
                return if (polls == 1) super.fetchCommand(nodeId, requestId) else
                    com.chanhgroup.granaryiot.data.model.CommandRecordDto("c", nodeId, requestId, "applied",
                        com.chanhgroup.granaryiot.data.model.CommandAckDto(requestId, "setLed", true, state = com.chanhgroup.granaryiot.data.model.CommandStateDto(ledOn = true)), "2026-12-17T11:59:10Z")
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        runCurrent()
        vm.sendLed(true)
        runCurrent()
        assertEquals(1, polls)
        assertTrue(vm.uiState.value.commandInFlight)
        advanceTimeBy(250)
        runCurrent()
        assertEquals(2, polls)
        assertTrue(vm.uiState.value.commandSuccess)
    }

    @Test
    fun `command timeout includes initial post and leaves actuator uncertain`() = runTest {
        val repo = object : FakeGranaryRepository() {
            override suspend fun sendSetLed(nodeId: String, on: Boolean): com.chanhgroup.granaryiot.data.model.CommandRecordDto {
                return CompletableDeferred<com.chanhgroup.granaryiot.data.model.CommandRecordDto>().await()
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        advanceUntilIdle()
        vm.sendLed(true)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.commandInFlight)
        assertFalse(vm.uiState.value.commandSuccess)
        assertTrue(vm.uiState.value.ledUncertain)
        assertNull(vm.uiState.value.acknowledgedLedOn)
    }

    @Test
    fun `latest read failure retains old telemetry marked uncertain`() = runTest {
        var failed = false
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchLatestNodeTelemetry(nodeId: String): com.chanhgroup.granaryiot.data.model.TelemetryDto? {
                if (failed) throw java.io.IOException()
                return super.fetchLatestNodeTelemetry(nodeId)
            }
        }
        val vm = NodeDetailViewModel("node-01", repo, historyDispatcher = dispatcher, autoPollIntervalMs = 0)
        advanceUntilIdle()
        failed = true
        vm.refresh(); advanceUntilIdle()
        assertNotNull(vm.uiState.value.latest)
        assertTrue(vm.uiState.value.latestReadFailed)
    }

    @Test
    fun `validates custom date range against 6-month retention and 1-month span`() = runTest {
        val fixedNow = Instant.parse("2026-12-17T12:00:00Z")
        val vm = NodeDetailViewModel(
            nodeId = "node-01",
            repository = FakeGranaryRepository(),
            nowProvider = { fixedNow },
            historyDispatcher = dispatcher, autoPollIntervalMs = 0L,
        )
        advanceUntilIdle()

        // Older than 6 months -> rejected
        val tooOld = vm.selectCustomRange(
            from = Instant.parse("2026-05-01T00:00:00Z"),
            to = Instant.parse("2026-05-15T00:00:00Z"),
            label = "01/05–15/05",
        )
        assertNotNull(tooOld)

        // Longer than 1 calendar month -> rejected
        val tooLong = vm.selectCustomRange(
            from = Instant.parse("2026-10-01T00:00:00Z"),
            to = Instant.parse("2026-11-15T00:00:00Z"),
            label = "01/10–15/11",
        )
        assertNotNull(tooLong)

        // Valid 10-day range within last 6 months -> accepted
        val validErr = vm.selectCustomRange(
            from = Instant.parse("2026-12-01T00:00:00Z"),
            to = Instant.parse("2026-12-10T23:59:59Z"),
            label = "01/12–10/12",
        )
        advanceUntilIdle()
        assertNull(validErr)
        assertEquals("01/12–10/12", vm.uiState.value.customRange?.label)
    }
}
