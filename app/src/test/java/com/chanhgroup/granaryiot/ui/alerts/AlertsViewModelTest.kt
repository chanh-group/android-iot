package com.chanhgroup.granaryiot.ui.alerts

import com.chanhgroup.granaryiot.FakeGranaryRepository
import com.chanhgroup.granaryiot.FakeRealtimeSource
import com.chanhgroup.granaryiot.data.model.AlertDto
import com.chanhgroup.granaryiot.data.model.AlertStatus
import com.chanhgroup.granaryiot.data.model.AlertsPageResponse
import com.chanhgroup.granaryiot.data.model.RealtimeAlertData
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import com.chanhgroup.granaryiot.data.remote.ApiException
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
class AlertsViewModelTest {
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
    fun `acks open alert, handles 409 conflict by reloading, and reloads on ws alert`() = runTest {
        var fetchCalls = 0
        var shouldConflict = false
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchAlerts(
                nodeId: String?,
                status: String?,
                limit: Int,
                cursor: String?,
            ): AlertsPageResponse {
                fetchCalls++
                return AlertsPageResponse(
                    items = listOf(
                        AlertDto(
                            id = "a1",
                            nodeId = "kho_A_01",
                            type = "humidity_high",
                            value = 86.0,
                            status = if (shouldConflict) AlertStatus.RESOLVED else AlertStatus.OPEN,
                            createdAt = "2026-12-08T10:00:00.000Z",
                        ),
                    ),
                    nextCursor = null,
                )
            }

            override suspend fun ackAlert(alertId: String): AlertDto {
                if (shouldConflict) {
                    throw ApiException(409, "conflict")
                }
                return super.ackAlert(alertId)
            }
        }
        val realtime = FakeRealtimeSource()
        val vm = AlertsViewModel(repo, realtime)
        advanceUntilIdle()
        assertEquals(1, fetchCalls)
        assertEquals(AlertStatus.OPEN, vm.uiState.value.items.first().status)

        vm.ackAlert("a1")
        advanceUntilIdle()
        assertEquals(AlertStatus.ACK, vm.uiState.value.items.first().status)

        shouldConflict = true
        vm.ackAlert("a1")
        advanceUntilIdle()
        assertEquals(2, fetchCalls)
        assertEquals(AlertStatus.RESOLVED, vm.uiState.value.items.first().status)

        realtime.events.tryEmit(
            RealtimeEvent.Alert(
                RealtimeAlertData(
                    id = "a2",
                    nodeId = "kho_A_01",
                    type = "humidity_high",
                    status = "open",
                    createdAt = "2026-12-08T10:05:00.000Z",
                ),
            ),
        )
        advanceUntilIdle()
        assertEquals(3, fetchCalls)

        vm.selectNodeFilter("kho_A_01")
        advanceUntilIdle()
        assertEquals("kho_A_01", vm.uiState.value.selectedNodeId)
        assertEquals(4, fetchCalls)
    }
}
