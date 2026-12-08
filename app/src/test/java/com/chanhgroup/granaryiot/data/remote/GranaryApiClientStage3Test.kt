package com.chanhgroup.granaryiot.data.remote

import com.chanhgroup.granaryiot.FakeSessionStorage
import com.chanhgroup.granaryiot.core.network.NativeAuthInterceptor
import com.chanhgroup.granaryiot.data.model.AlertStatus
import com.chanhgroup.granaryiot.data.model.CommandPublishStatus
import com.chanhgroup.granaryiot.data.model.CommandResult
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class GranaryApiClientStage3Test {
    private lateinit var server: MockWebServer
    private lateinit var apiClient: GranaryApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        val storage = FakeSessionStorage(baseUrl = baseUrl, token = "tok_stage3_43")
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(NativeAuthInterceptor(storage) {})
            .build()
        apiClient = GranaryApiClient(okHttp, storage)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `fetches latest and paginated readings with utc range and cursor`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"item":{"id":"200","nodeId":"kho_A_01","temperature":32.0,"humidity":75.0,"gas":700,"fan":0,"buzzer":0,"mode":"auto","state":"NORMAL","sensorOk":true,"rssi":-60,"uptime":500,"receivedAt":"2026-12-08T10:00:00.000Z"}}""",
            ),
        )
        val latest = apiClient.getNodeLatest("kho_A_01")
        assertEquals("200", latest.id)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"items":[{"id":"199","nodeId":"kho_A_01","temperature":31.5,"humidity":74.0,"gas":690,"fan":0,"buzzer":0,"mode":"auto","state":"NORMAL","sensorOk":true,"rssi":-60,"uptime":490,"receivedAt":"2026-12-08T09:59:50.000Z"}],"next_cursor":"cur_2"}""",
            ),
        )
        val page = apiClient.getNodeReadings(
            nodeId = "kho_A_01",
            fromUtc = "2026-12-08T09:00:00Z",
            toUtc = "2026-12-08T10:00:00Z",
            limit = 50,
            cursor = "cur_1",
        )
        assertEquals(1, page.items.size)
        assertEquals("cur_2", page.nextCursor)
        server.takeRequest()
        val histReq = server.takeRequest()
        assertTrue(histReq.path!!.contains("cursor=cur_1"))
        assertTrue(histReq.path!!.contains("limit=50"))
    }

    @Test
    fun `lists alerts, acks alert, and maps 409 conflict`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"items":[{"id":"a1","node_id":"kho_A_01","type":"humidity_high","value":85.0,"status":"open","created_at":"2026-12-08T10:00:00.000Z","acknowledged_at":null,"acknowledged_by":null,"resolved_at":null}],"next_cursor":null}""",
            ),
        )
        val alerts = apiClient.getAlerts(status = "open")
        assertEquals(1, alerts.items.size)
        assertEquals(AlertStatus.OPEN, alerts.items[0].status)
        assertNull(alerts.nextCursor)
        server.takeRequest()

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":"a1","node_id":"kho_A_01","type":"humidity_high","value":85.0,"status":"ack","created_at":"2026-12-08T10:00:00.000Z","acknowledged_at":"2026-12-08T10:01:00.000Z","acknowledged_by":"u1","resolved_at":null}""",
            ),
        )
        val acked = apiClient.ackAlert("a1")
        assertEquals(AlertStatus.ACK, acked.status)
        val ackReq = server.takeRequest()
        assertEquals("PATCH", ackReq.method)
        assertTrue(ackReq.getHeader("Content-Type")?.startsWith("application/json") == true)

        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error":"conflict"}"""))
        try {
            apiClient.ackAlert("a1")
            fail("Expected ApiException 409")
        } catch (ex: ApiException) {
            assertEquals(409, ex.statusCode)
        }
    }

    @Test
    fun `sends ping command and polls command status`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(202).setBody(
                """{"command":{"command_id":"550e8400-e29b-41d4-a716-446655440000","node_id":"kho_A_01","type":"ping","created_at":"2026-12-08T10:00:00.000Z","publish_status":"published","published_at":"2026-12-08T10:00:00.100Z","result":"pending","responded_at":null,"ack_deadline_at":"2026-12-08T10:00:30.000Z","error":null}}""",
            ),
        )
        val created = apiClient.sendPingCommand("kho_A_01")
        assertEquals(CommandPublishStatus.PUBLISHED, created.publishStatus)
        assertEquals(CommandResult.PENDING, created.result)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"command":{"command_id":"550e8400-e29b-41d4-a716-446655440000","node_id":"kho_A_01","type":"ping","created_at":"2026-12-08T10:00:00.000Z","publish_status":"published","published_at":"2026-12-08T10:00:00.100Z","result":"pong","responded_at":"2026-12-08T10:00:00.400Z","ack_deadline_at":"2026-12-08T10:00:30.000Z","error":null}}""",
            ),
        )
        val polled = apiClient.getCommandStatus("kho_A_01", created.commandId)
        assertEquals(CommandResult.PONG, polled.result)
    }
}
