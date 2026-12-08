package com.chanhgroup.granaryiot.ui.nodes

import com.chanhgroup.granaryiot.FakeGranaryRepository
import com.chanhgroup.granaryiot.FakeRealtimeSource
import com.chanhgroup.granaryiot.data.model.FreshnessStatus
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import com.chanhgroup.granaryiot.data.model.RealtimeReadingData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
    fun `updates node metrics from realtime reading and resyncs on reconnect`() = runTest {
        var fetchCount = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodes(): List<NodeSummaryDto> {
                fetchCount++
                return listOf(
                    NodeSummaryDto(
                        nodeId = "kho_A_01",
                        name = "Kho 1",
                        location = "Tang 1",
                        isActive = true,
                        freshness = FreshnessStatus.STALE,
                    ),
                )
            }
        }

        val fakeRealtime = FakeRealtimeSource()
        val vm = NodesViewModel(repo, fakeRealtime)
        advanceUntilIdle()
        assertEquals(1, fetchCount)
        assertEquals(FreshnessStatus.STALE, vm.uiState.value.nodes.first().freshness)

        fakeRealtime.events.tryEmit(
            RealtimeEvent.Reading(
                RealtimeReadingData(
                    nodeId = "kho_A_01",
                    temperature = 33.4,
                    humidity = 81.2,
                    gas = 900.0,
                    createdAt = "2026-12-08T12:00:00.000Z",
                ),
            ),
        )
        advanceUntilIdle()

        val updated = vm.uiState.value.nodes.first()
        assertEquals(FreshnessStatus.FRESH, updated.freshness)
        assertEquals(81.2, updated.latest?.humidity ?: 0.0, 0.01)

        fakeRealtime.resyncSignals.tryEmit(Unit)
        advanceUntilIdle()
        assertEquals(2, fetchCount)
    }
}
