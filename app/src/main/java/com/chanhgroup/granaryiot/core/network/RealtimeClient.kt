package com.chanhgroup.granaryiot.core.network

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import com.chanhgroup.granaryiot.data.model.parseRealtimeEvent
import com.chanhgroup.granaryiot.data.remote.GranaryApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.math.min

enum class WsConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

interface RealtimeEventSource {
    val connectionState: StateFlow<WsConnectionState>
    val events: SharedFlow<RealtimeEvent>
    val resyncSignals: SharedFlow<Unit>
    fun connect()
    fun disconnect()
}

class OkHttpRealtimeClient(
    private val okHttpClient: OkHttpClient,
    private val sessionStorage: SessionStorage,
    private val json: Json = GranaryApiClient.defaultJson,
    private val onSessionInvalidated: () -> Unit = {},
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : RealtimeEventSource {

    private val _connectionState = MutableStateFlow(WsConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<WsConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<RealtimeEvent> = _events.asSharedFlow()

    private val _resyncSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val resyncSignals: SharedFlow<Unit> = _resyncSignals.asSharedFlow()

    private var activeSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var manualDisconnect = true
    private var attempt = 0
    private var hasConnectedOnce = false

    @Synchronized
    override fun connect() {
        val token = sessionStorage.getToken()
        if (token.isNullOrBlank()) {
            _connectionState.value = WsConnectionState.DISCONNECTED
            return
        }
        manualDisconnect = false
        if (activeSocket != null) return
        openSocket(token, isReconnect = false)
    }

    @Synchronized
    override fun disconnect() {
        manualDisconnect = true
        attempt = 0
        hasConnectedOnce = false
        reconnectJob?.cancel()
        reconnectJob = null
        activeSocket?.close(1000, "client_disconnect")
        activeSocket = null
        _connectionState.value = WsConnectionState.DISCONNECTED
    }

    @Synchronized
    private fun openSocket(token: String, isReconnect: Boolean) {
        if (manualDisconnect) return
        val wsUrl = toNativeWsUrl(sessionStorage.getBaseUrl())
        _connectionState.value =
            if (isReconnect) WsConnectionState.RECONNECTING else WsConnectionState.CONNECTING

        val request = Request.Builder()
            .url(wsUrl)
            .header("Authorization", "Bearer $token")
            .build()

        activeSocket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    synchronized(this@OkHttpRealtimeClient) {
                        if (activeSocket !== webSocket) return
                        val shouldResync = hasConnectedOnce
                        hasConnectedOnce = true
                        attempt = 0
                        _connectionState.value = WsConnectionState.CONNECTED
                        if (shouldResync) {
                            _resyncSignals.tryEmit(Unit)
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    parseRealtimeEvent(text, json)?.let { _events.tryEmit(it) }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    handleSocketDown(webSocket, code)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    handleSocketDown(webSocket, response?.code ?: 0)
                }
            },
        )
    }

    @Synchronized
    private fun handleSocketDown(socket: WebSocket, code: Int) {
        if (activeSocket !== socket) return
        activeSocket = null
        if (manualDisconnect) {
            _connectionState.value = WsConnectionState.DISCONNECTED
            return
        }
        if (code == 1008 || code == 401) {
            sessionStorage.clearAuth()
            _connectionState.value = WsConnectionState.DISCONNECTED
            onSessionInvalidated()
            return
        }
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        val delayMs = computeBackoffMs(attempt++)
        _connectionState.value = WsConnectionState.RECONNECTING
        reconnectJob = scope.launch {
            delay(delayMs)
            val token = sessionStorage.getToken()
            if (!manualDisconnect && !token.isNullOrBlank()) {
                openSocket(token, isReconnect = true)
            } else {
                _connectionState.value = WsConnectionState.DISCONNECTED
            }
        }
    }

    companion object {
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L

        fun computeBackoffMs(attempt: Int): Long {
            val shift = min(attempt.coerceAtLeast(0), 5)
            return min(MAX_BACKOFF_MS, BASE_BACKOFF_MS * (1L shl shift))
        }

        fun toNativeWsUrl(baseUrl: String): String {
            val clean = baseUrl.trim().trimEnd('/')
            val wsBase = when {
                clean.startsWith("https://") -> "wss://" + clean.removePrefix("https://")
                clean.startsWith("http://") -> "ws://" + clean.removePrefix("http://")
                else -> clean
            }
            return "$wsBase/ws/native"
        }
    }
}
