package com.chanhgroup.granaryiot.ui.nodedetail

import com.chanhgroup.granaryiot.FakeGranaryRepository
import com.chanhgroup.granaryiot.FakeRealtimeSource
import com.chanhgroup.granaryiot.FakeSessionStorage
import com.chanhgroup.granaryiot.core.network.NativeAuthInterceptor
import com.chanhgroup.granaryiot.data.model.CommandPublishStatus
import com.chanhgroup.granaryiot.data.model.ControlCommandDto
import com.chanhgroup.granaryiot.data.remote.GranaryApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ControlAndThresholdsTest {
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
    fun `apiClient parses control and thresholds endpoints with required headers`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val storage = FakeSessionStorage(baseUrl = baseUrl, token = "test-token")
            val okHttp = OkHttpClient.Builder()
                .addInterceptor(NativeAuthInterceptor(storage) {})
                .build()
            val api = GranaryApiClient(okHttp, storage)

            server.enqueue(
                MockResponse().setResponseCode(202).setBody(
                    """
                    {
                      "command": {
                        "command_id": "cmd-ctrl-1",
                        "node_id": "kho_A_01",
                        "mode": "manual",
                        "fan": 1,
                        "buzzer": null,
                        "created_at": "2026-12-13T10:00:00.000Z",
                        "publish_status": "published",
                        "result": "pending",
                        "ack_deadline_at": "2026-12-13T10:00:30.000Z"
                      }
                    }
                    """.trimIndent(),
                ),
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "node_id": "kho_A_01",
                      "desired": {
                        "version": 2,
                        "hum_on": 78,
                        "hum_off": 68,
                        "temp_alarm": 44,
                        "gas_alarm": 1400
                      },
                      "applied_version": 2,
                      "applied_at": "2026-12-13T10:01:00.000Z",
                      "sync_status": "applied"
                    }
                    """.trimIndent(),
                ),
            )

            val created = api.sendControlCommand("kho_A_01", "manual", fan = 1, buzzer = null)
            assertEquals("cmd-ctrl-1", created.commandId)
            assertEquals("pending", created.result)

            val req1 = server.takeRequest()
            assertEquals("POST", req1.method)
            assertEquals("/api/nodes/kho_A_01/control", req1.path)
            assertTrue(req1.getHeader("Content-Type")?.startsWith("application/json") == true)

            val updated = api.updateNodeThresholds("kho_A_01", 78.0, 68.0, 44.0, 1400)
            assertEquals(2, updated.desired.version)
            assertEquals("applied", updated.syncStatus)

            val req2 = server.takeRequest()
            assertEquals("PUT", req2.method)
            assertEquals("/api/nodes/kho_A_01/thresholds", req2.path)
            assertTrue(req2.getHeader("Content-Type")?.startsWith("application/json") == true)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `viewModel sendControl polls and displays safety interlock message`() = runTest {
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchControlCommandStatus(
                nodeId: String,
                commandId: String,
            ): ControlCommandDto = ControlCommandDto(
                commandId = commandId,
                nodeId = nodeId,
                mode = "manual",
                fan = 1,
                buzzer = 0,
                createdAt = "2026-12-13T10:00:00.000Z",
                publishStatus = CommandPublishStatus.PUBLISHED,
                result = "rejected",
                reason = "gas_alarm_interlock",
                appliedMode = "manual",
                appliedFan = 0,
                appliedBuzzer = 1,
                respondedAt = "2026-12-13T10:00:01.000Z",
                ackDeadlineAt = "2026-12-13T10:00:30.000Z",
            )
        }
        val vm = NodeDetailViewModel(
            nodeId = "kho_A_01",
            repository = repo,
            realtimeClient = FakeRealtimeSource(),
            pollIntervalMs = 10L,
        )
        advanceUntilIdle()

        vm.sendControl(mode = "manual", fan = 1, buzzer = 0)
        advanceTimeBy(50L)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.controlInFlight)
        assertEquals("rejected", state.activeControlCommand?.result)
        assertTrue(state.controlMessage?.contains("khóa an toàn") == true)
    }

    @Test
    fun `viewModel updateThresholds validates hysteresis and saves valid thresholds`() = runTest {
        val vm = NodeDetailViewModel(
            nodeId = "kho_A_01",
            repository = FakeGranaryRepository(),
            realtimeClient = FakeRealtimeSource(),
            pollIntervalMs = 10L,
        )
        advanceUntilIdle()

        vm.updateThresholds(humOn = 70.0, humOff = 75.0, tempAlarm = 45.0, gasAlarm = 1500)
        assertTrue(vm.uiState.value.thresholdsMessage?.contains("không hợp lệ") == true)

        vm.updateThresholds(humOn = 78.0, humOff = 68.0, tempAlarm = 44.0, gasAlarm = 1400)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.thresholds?.desired?.version)
        assertTrue(vm.uiState.value.thresholdsMessage?.contains("v1") == true)
    }
}
