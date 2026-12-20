package com.chanhgroup.granaryiot.data.remote

import com.chanhgroup.granaryiot.FakeSessionStorage
import com.chanhgroup.granaryiot.core.network.NativeAuthInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
    fun `retrieves correlated config ACK`() = runTest {
        server.enqueue(MockResponse().setBody("""{"id":"cfg","nodeId":"uuid","requestId":"req","intervalSec":15,"status":"applied","respondedAt":"2026-12-17T11:59:05Z","response":{"type":"configAck","requestId":"req","ok":true,"intervalSec":12}}"""))
        val config = apiClient.getConfig("node-01", "req")
        assertEquals(12, config.response?.intervalSec)
        assertEquals("2026-12-17T11:59:05Z", config.respondedAt)
        assertEquals("/api/nodes/node-01/config/req", server.takeRequest().path)
    }

    @Test
    fun `posts all thresholds and retrieves correlated ACK`() = runTest {
        val values = com.chanhgroup.granaryiot.data.model.AlertThresholds(35.0, 34.0, 75.0, 72.0, 500, 400)
        server.enqueue(MockResponse().setBody("""{"id":"c","nodeId":"uuid","requestId":"req","status":"published"}"""))
        apiClient.sendThresholds("node-01", values)
        val post = server.takeRequest()
        val body = post.body.readUtf8()
        assertEquals("POST", post.method)
        listOf("setAlertThresholds", "tempHighC", "tempClearC", "humidityHighPct", "humidityClearPct", "gasHighRaw", "gasClearRaw").forEach { assertTrue(body.contains(it)) }
        server.enqueue(MockResponse().setBody("""{"id":"c","nodeId":"uuid","requestId":"req","status":"applied","respondedAt":"2026-12-17T11:59:05Z","response":{"requestId":"req","cmd":"setLed","ok":true,"state":{"ledOn":true}}}"""))
        val command = apiClient.getCommand("node-01", "req")
        assertEquals(true, command.response?.state?.ledOn)
        assertEquals("2026-12-17T11:59:05Z", command.respondedAt)
        assertEquals("/api/nodes/node-01/commands/req", server.takeRequest().path)
    }

    @Test
    fun `fan margins command and ACK use exact decimal fields`() = runTest {
        val values = com.chanhgroup.granaryiot.data.model.FanMargins(1.1, 0.1, 2.2, 1.0)
        server.enqueue(MockResponse().setBody("""{"id":"c","nodeId":"n","requestId":"req","status":"published"}"""))
        apiClient.sendFanMargins("node-01", values)
        val post = server.takeRequest()
        assertEquals("/api/nodes/node-01/commands", post.path)
        val body = kotlinx.serialization.json.Json.parseToJsonElement(post.body.readUtf8())
        assertEquals(kotlinx.serialization.json.Json.parseToJsonElement("""{"cmd":"setFanMargins","fanAhOnGm3":1.1,"fanAhKeepGm3":0.1,"fanCoolOnC":2.2,"fanCoolKeepC":1.0}"""), body)
        server.enqueue(MockResponse().setBody("""{"id":"c","nodeId":"n","requestId":"req","status":"applied","response":{"requestId":"req","cmd":"ping","ok":true,"state":{"fanAhOnGm3":1.1,"fanAhKeepGm3":0.1,"fanCoolOnC":2.2,"fanCoolKeepC":1.0}}}"""))
        assertEquals(values, apiClient.getCommand("node-01", "req").response?.state?.fanMargins())
    }

    @Test
    fun `telemetry decodes old and gas responses`() = runTest {
        val base = """{"id":"t1","nodeId":"n1","seq":1,"uptimeMs":1,"temperatureC":25.0,"humidityPct":60.0,"fanOn":false,"ledOn":false,"buzzerOn":false,"alertActive":false,"intervalSec":10,"receivedAt":"2026-12-17T12:00:00Z""""
        server.enqueue(MockResponse().setBody("$base}"))
        val old = apiClient.getLatestNodeTelemetry("n1")!!
        assertEquals(null, old.gasRaw)
        assertEquals(null, old.gasWarmup)
        assertEquals(null, old.gasAlertActive)
        server.enqueue(MockResponse().setBody("$base,\"gasRaw\":4095,\"gasWarmup\":false,\"gasAlertActive\":true}"))
        val current = apiClient.getLatestNodeTelemetry("n1")!!
        assertEquals(4095, current.gasRaw)
        assertEquals(false, current.gasWarmup)
        assertEquals(true, current.gasAlertActive)
    }

    @Test
    fun `history requests newest samples`() = runTest {
        server.enqueue(MockResponse().setBody("[]"))
        apiClient.getNodeTelemetry("node-01", "2026-12-17T00:00:00Z", "2026-12-17T01:00:00Z")
        assertEquals("latest", server.takeRequest().requestUrl?.queryParameter("order"))
    }

    @Test
    fun `latest telemetry supports null and reports authorization failure`() = runTest {
        server.enqueue(MockResponse().setBody("null"))
        assertEquals(null, apiClient.getLatestNodeTelemetry("node/01"))
        assertEquals("/api/nodes/node%2F01/telemetry/latest", server.takeRequest().path)
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":"forbidden"}"""))
        try {
            apiClient.getLatestNodeTelemetry("node-01")
            fail("Expected ApiException")
        } catch (ex: ApiException) {
            assertEquals(403, ex.statusCode)
        }
    }

    @Test
    fun `cancelling requests cancels the underlying call`() = runBlocking {
        for (logout in listOf(false, true)) {
            val cancelled = CountDownLatch(1)
            val client = OkHttpClient.Builder().eventListener(object : EventListener() {
                override fun canceled(call: Call) { cancelled.countDown() }
            }).build()
            val api = GranaryApiClient(client, storage)
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            val job = launch(Dispatchers.IO) {
                if (logout) api.logout() else api.getMyNodes()
            }
            assertTrue("request was not received", server.takeRequest(5, TimeUnit.SECONDS) != null)
            job.cancelAndJoin()
            assertTrue("call was not cancelled", cancelled.await(5, TimeUnit.SECONDS))
        }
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
