package com.chanhgroup.granaryiot.ui.nodes

import com.chanhgroup.granaryiot.FakeGranaryRepository
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NodesViewModelTest {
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
    fun `failed refresh clears previously known status`() = runTest {
        var failed = false
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchDashboardNodes(): List<com.chanhgroup.granaryiot.data.model.NodeDashboardItem> {
                if (failed) throw java.io.IOException()
                return super.fetchDashboardNodes()
            }
        }
        val vm = NodesViewModel(repo, 0)
        advanceUntilIdle()
        failed = true
        vm.refresh(); advanceUntilIdle()
        assertEquals(null, vm.uiState.value.nodes.single().latestTelemetry)
        assertEquals(null, vm.uiState.value.nodes.single().presence)
    }

    @Test
    fun `polls at minimum fresh confirmed interval and falls back for unknown nodes`() = runTest {
        val now = Instant.parse("2026-12-17T10:00:00Z")
        var calls = 0
        var mode = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchDashboardNodes(): List<com.chanhgroup.granaryiot.data.model.NodeDashboardItem> {
                calls++
                val sample = super.fetchDashboardNodes().single()
                val fresh = sample.copy(
                    presence = sample.presence!!.copy(intervalSec = 30, receivedAt = now.minusSeconds(1).toString()),
                    latestTelemetry = sample.latestTelemetry!!.copy(intervalSec = 20, receivedAt = now.toString()),
                )
                return when (mode) {
                    0 -> listOf(fresh, fresh.copy(latestTelemetry = fresh.latestTelemetry!!.copy(intervalSec = 12)))
                    1 -> listOf(fresh)
                    2 -> listOf(fresh, fresh.copy(presence = null, latestTelemetry = null))
                    3 -> listOf(fresh.copy(presence = fresh.presence!!.copy(receivedAt = now.minusSeconds(61).toString()), latestTelemetry = fresh.latestTelemetry!!.copy(receivedAt = "invalid")))
                    4 -> listOf(fresh.copy(presence = fresh.presence!!.copy(intervalSec = 31), latestTelemetry = fresh.latestTelemetry!!.copy(intervalSec = 4)))
                    else -> emptyList()
                }
            }
        }
        val vm = NodesViewModel(repo, nowMs = { testScheduler.currentTime }, nowProvider = { now })
        runCurrent()
        advanceTimeBy(11_999); runCurrent(); assertEquals(1, calls)
        mode = 1
        advanceTimeBy(1); runCurrent(); assertEquals(2, calls)
        advanceTimeBy(19_999); runCurrent(); assertEquals(2, calls)
        mode = 2
        advanceTimeBy(1); runCurrent(); assertEquals(3, calls)
        for (nextMode in 3..5) {
            mode = nextMode
            advanceTimeBy(4_999); runCurrent(); assertEquals(nextMode, calls)
            advanceTimeBy(1); runCurrent(); assertEquals(nextMode + 1, calls)
        }
        advanceTimeBy(5_000); runCurrent(); assertEquals(7, calls)
        vm.setForeground(false)
    }

    @Test
    fun `slow requests coalesce refreshes and foreground waits for cancelled load`() = runTest {
        var calls = 0
        var active = 0
        var maxActive = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchDashboardNodes(): List<com.chanhgroup.granaryiot.data.model.NodeDashboardItem> {
                calls++
                active++
                maxActive = maxOf(maxActive, active)
                try {
                    withContext(NonCancellable) { delay(8_000) }
                    return super.fetchDashboardNodes()
                } finally { active-- }
            }
        }
        val vm = NodesViewModel(repo, nowMs = { testScheduler.currentTime })
        runCurrent()
        vm.refresh(); vm.refresh(); vm.refresh()
        advanceTimeBy(8_000); runCurrent(); assertEquals(2, calls)
        vm.setForeground(false)
        vm.setForeground(true)
        runCurrent(); assertEquals(2, calls)
        advanceTimeBy(8_000); runCurrent(); assertEquals(3, calls)
        assertEquals(1, maxActive)
        vm.setForeground(false)
        advanceTimeBy(8_000); runCurrent()
        assertEquals(3, calls)
        assertFalse(vm.uiState.value.loading)
        assertFalse(vm.uiState.value.refreshing)
        assertEquals(null, vm.uiState.value.errorMessage)
    }

    @Test
    fun `loads dashboard nodes with presence and latest telemetry`() = runTest {
        val vm = NodesViewModel(
            repository = FakeGranaryRepository(),
            autoPollIntervalMs = 0L,
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.loading)
        assertEquals(1, state.nodes.size)
        assertEquals("node-01", state.nodes[0].node.nodeId)
        assertEquals(true, state.nodes[0].presence?.online)
        assertEquals(68.5, state.nodes[0].latestTelemetry?.humidityPct ?: 0.0, 0.01)
    }
}
