package com.chanhgroup.granaryiot.data.remote

import com.chanhgroup.granaryiot.FakeSessionStorage
import com.chanhgroup.granaryiot.core.network.NativeAuthInterceptor
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class GranaryApiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var storage: FakeSessionStorage
    private lateinit var apiClient: GranaryApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        storage = FakeSessionStorage(baseUrl = baseUrl, token = "tok_1234567890123456789012345678901234567890")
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
    fun `parses iot-new login, my nodes, status, telemetry, commands, and config`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "token_type": "Bearer",
                  "access_token": "tok_abc123",
                  "expires_at": "2026-12-18T10:00:00.000Z",
                  "user": {"id": "u1", "username": "operator", "role": "user"}
                }
                """.trimIndent(),
            ),
        )
        val login = apiClient.login(storage.getBaseUrl(), "operator", "pass")
        assertEquals("operator", login.user.username)
        assertEquals("tok_abc123", login.accessToken)
        assertEquals("/api/auth/login", server.takeRequest().path)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"id":"uuid-1","nodeId":"node-01","name":"Kho 1","description":"Tang 1","isActive":true}]""",
            ),
        )
        val nodes = apiClient.getMyNodes()
        assertEquals(1, nodes.size)
        assertEquals("node-01", nodes[0].nodeId)
        assertEquals("/api/access/me/nodes", server.takeRequest().path)

        server.enqueue(
            MockResponse().setResponseCode(202).setBody(
                """{"id":"c1","nodeId":"uuid-1","requestId":"req-1","status":"published"}""",
            ),
        )
        val cmd = apiClient.sendSetFanModeManual("node-01", true)
        assertEquals("published", cmd.status)
        val cmdReq = server.takeRequest()
        assertEquals("/api/nodes/node-01/commands", cmdReq.path)
        assertTrue(cmdReq.body.readUtf8().contains("\"cmd\":\"setFanMode\""))

        server.enqueue(
            MockResponse().setResponseCode(202).setBody(
                """{"id":"cfg1","nodeId":"uuid-1","requestId":"req-2","intervalSec":15,"status":"published"}""",
            ),
        )
        val cfg = apiClient.sendIntervalConfig("node-01", 15)
        assertEquals(15, cfg.intervalSec)
        assertEquals("/api/nodes/node-01/config", server.takeRequest().path)
    }

    @Test
    fun `throws ApiException with parsed iot-new error code on 401`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody("""{"error":"INVALID_CREDENTIALS"}"""),
        )
        try {
            apiClient.login(storage.getBaseUrl(), "user", "wrong")
            fail("Expected ApiException")
        } catch (ex: ApiException) {
            assertEquals(401, ex.statusCode)
            assertEquals("INVALID_CREDENTIALS", ex.errorCode)
        }
    }
}
