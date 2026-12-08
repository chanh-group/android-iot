package com.chanhgroup.granaryiot.ui.nodes

import com.chanhgroup.granaryiot.core.network.RealtimeEventSource
import com.chanhgroup.granaryiot.core.network.WsConnectionState
import com.chanhgroup.granaryiot.data.model.FreshnessStatus
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import com.chanhgroup.granaryiot.data.model.RealtimeReadingData
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
        val repo = object : GranaryRepository {
            override fun currentBaseUrl() = "http://10.0.2.2:3000"
            override fun hasSavedToken() = true
            override suspend fun login(baseUrl: String, username: String, password: String) =
                UserDto("u1", username, "user")

            override suspend fun restoreSession() = UserDto("u1", "operator", "user")
            override suspend fun logout() {}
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

        val fakeRealtime = object : RealtimeEventSource {
            override val connectionState = MutableStateFlow(WsConnectionState.CONNECTED)
            override val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
            override val resyncSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
            override fun connect() {}
            override fun disconnect() {}
        }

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
