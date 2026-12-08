package com.chanhgroup.granaryiot.ui.nodedetail

import com.chanhgroup.granaryiot.FakeGranaryRepository
import com.chanhgroup.granaryiot.FakeRealtimeSource
import com.chanhgroup.granaryiot.data.model.CommandDto
import com.chanhgroup.granaryiot.data.model.CommandPublishStatus
import com.chanhgroup.granaryiot.data.model.CommandResult
import com.chanhgroup.granaryiot.data.model.ReadingsPageResponse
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
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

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
    fun `loads detail, appends realtime reading, and polls ping until pong`() = runTest {
        var pollCount = 0
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchNodeReadings(
                nodeId: String,
                fromUtc: String,
                toUtc: String,
                limit: Int,
                cursor: String?,
            ): ReadingsPageResponse = ReadingsPageResponse(
                items = listOf(fetchNodeLatest(nodeId)),
                nextCursor = null,
            )

            override suspend fun fetchCommandStatus(nodeId: String, commandId: String): CommandDto {
                pollCount++
                return CommandDto(
                    commandId = commandId,
                    nodeId = nodeId,
                    type = "ping",
                    createdAt = "2026-12-08T10:00:00.000Z",
                    publishStatus = CommandPublishStatus.PUBLISHED,
                    result = if (pollCount >= 2) CommandResult.PONG else CommandResult.PENDING,
                    respondedAt = if (pollCount >= 2) "2026-12-08T10:00:02.000Z" else null,
                    ackDeadlineAt = "2026-12-08T10:00:30.000Z",
                )
            }
        }
        val realtime = FakeRealtimeSource()
        val vm = NodeDetailViewModel("kho_A_01", repo, realtime, pollIntervalMs = 10L)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.readings.size)

        realtime.events.tryEmit(
            RealtimeEvent.Reading(
                RealtimeReadingData(
                    nodeId = "kho_A_01",
                    temperature = 34.0,
                    humidity = 83.0,
                    gas = 900.0,
                    createdAt = "2026-12-08T10:01:00.000Z",
                ),
            ),
        )
        advanceUntilIdle()
        assertEquals(83.0, vm.uiState.value.latest?.humidity ?: 0.0, 0.01)
        assertEquals(2, vm.uiState.value.readings.size)

        vm.sendPing()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.pingInFlight)
        assertEquals(CommandResult.PONG, vm.uiState.value.activeCommand?.result)
        assertEquals(2, pollCount)
    }
}
