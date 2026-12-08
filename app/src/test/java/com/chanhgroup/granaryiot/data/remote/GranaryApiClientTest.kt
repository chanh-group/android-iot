package com.chanhgroup.granaryiot.data.remote

import com.chanhgroup.granaryiot.FakeSessionStorage
import com.chanhgroup.granaryiot.core.network.NativeAuthInterceptor
import com.chanhgroup.granaryiot.data.model.FreshnessStatus
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        storage = FakeSessionStorage(baseUrl = baseUrl, token = "token_123")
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
    fun `parses native login and nodes list including null latest`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"user":{"id":"u1","username":"operator","role":"user"},"token":"tok_abc"}""",
            ),
        )
        val login = apiClient.nativeLogin(storage.getBaseUrl(), "operator", "pass")
        assertEquals("operator", login.user.username)
        assertEquals("tok_abc", login.token)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "items": [
                    {
                      "nodeId": "kho_A_01",
                      "name": "Kho 1",
                      "location": "Tang 1",
                      "isActive": true,
                      "lastSeenAt": "2026-12-08T10:00:00.000Z",
                      "freshness": "fresh",
                      "latest": {
                        "id": "102",
                        "nodeId": "kho_A_01",
                        "temperature": 32.5,
                        "humidity": 78.2,
                        "gas": 820,
                        "fan": 0,
                        "buzzer": 0,
                        "mode": "auto",
                        "state": "NORMAL",
                        "sensorOk": true,
                        "rssi": -61,
                        "uptime": 3600,
                        "receivedAt": "2026-12-08T10:00:00.000Z"
                      }
                    },
                    {
                      "nodeId": "kho_A_02",
                      "name": null,
                      "location": null,
                      "isActive": true,
                      "lastSeenAt": null,
                      "freshness": "no_telemetry",
                      "latest": null
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )

        val nodes = apiClient.getNodes().items
        assertEquals(2, nodes.size)
        assertEquals(FreshnessStatus.FRESH, nodes[0].freshness)
        assertEquals(78.2, nodes[0].latest?.humidity ?: 0.0, 0.01)
        assertEquals(FreshnessStatus.NO_TELEMETRY, nodes[1].freshness)
        assertNull(nodes[1].latest)
    }

    @Test
    fun `throws ApiException with parsed backend error code on 429`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(429).setBody("""{"error":"too_many_attempts"}"""),
        )
        try {
            apiClient.nativeLogin(storage.getBaseUrl(), "admin", "wrong")
            fail("Expected ApiException")
        } catch (ex: ApiException) {
            assertEquals(429, ex.statusCode)
            assertEquals("too_many_attempts", ex.errorCode)
        }
    }
}
