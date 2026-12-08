package com.chanhgroup.granaryiot.core.network

import com.chanhgroup.granaryiot.FakeSessionStorage
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RealtimeClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    @Test
    fun `toNativeWsUrl converts http and https schemes`() {
        assertEquals("ws://10.0.2.2:3000/ws/native", OkHttpRealtimeClient.toNativeWsUrl("http://10.0.2.2:3000/"))
        assertEquals("wss://iot.example/ws/native", OkHttpRealtimeClient.toNativeWsUrl("https://iot.example"))
        assertEquals(1_000L, OkHttpRealtimeClient.computeBackoffMs(0))
        assertEquals(30_000L, OkHttpRealtimeClient.computeBackoffMs(10))
    }

    @Test
    fun `connects to native ws with bearer header and parses reading and alert events`() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        val storage = FakeSessionStorage(baseUrl = baseUrl, token = "tok_ws_43")
        val client = OkHttpRealtimeClient(OkHttpClient(), storage)

        server.enqueue(
            MockResponse().withWebSocketUpgrade(
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send(
                            """{"type":"reading","data":{"node_id":"kho_A_01","temperature":31.5,"humidity":82.0,"gas":700,"created_at":"2026-12-08T10:00:00.000Z"}}""",
                        )
                        webSocket.send(
                            """{"type":"alert","data":{"id":"a1","node_id":"kho_A_01","type":"humidity_high","status":"open","created_at":"2026-12-08T10:00:00.000Z"}}""",
                        )
                    }
                },
            ),
        )

        val collected = async { withTimeout(5_000) { client.events.take(2).toList() } }
        client.connect()
        val events = collected.await()
        assertEquals(2, events.size)
        assertTrue(events[0] is RealtimeEvent.Reading)
        assertEquals("kho_A_01", (events[0] as RealtimeEvent.Reading).data.nodeId)
        assertTrue(events[1] is RealtimeEvent.Alert)
        assertEquals("humidity_high", (events[1] as RealtimeEvent.Alert).data.type)

        val handshake = server.takeRequest()
        assertEquals("/ws/native", handshake.path)
        assertEquals("Bearer tok_ws_43", handshake.getHeader("Authorization"))

        client.disconnect()
        assertEquals(WsConnectionState.DISCONNECTED, client.connectionState.value)
    }
}
