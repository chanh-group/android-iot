package com.chanhgroup.granaryiot.data.repository

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.model.FreshnessStatus
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.data.model.ReadingDto
import com.chanhgroup.granaryiot.data.model.RealtimeReadingData
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.remote.GranaryApiClient

interface GranaryRepository {
    fun currentBaseUrl(): String
    fun hasSavedToken(): Boolean
    suspend fun login(baseUrl: String, username: String, password: String): UserDto
    suspend fun restoreSession(): UserDto?
    suspend fun logout()
    suspend fun fetchNodes(): List<NodeSummaryDto>
}

class DefaultGranaryRepository(
    private val apiClient: GranaryApiClient,
    private val sessionStorage: SessionStorage,
) : GranaryRepository {

    override fun currentBaseUrl(): String = sessionStorage.getBaseUrl()

    override fun hasSavedToken(): Boolean = !sessionStorage.getToken().isNullOrBlank()

    override suspend fun login(baseUrl: String, username: String, password: String): UserDto {
        sessionStorage.setBaseUrl(baseUrl)
        val normalizedUrl = sessionStorage.getBaseUrl()
        val response = apiClient.nativeLogin(normalizedUrl, username, password)
        sessionStorage.saveAuth(
            token = response.token,
            userId = response.user.id,
            username = response.user.username,
            role = response.user.role,
        )
        return response.user
    }

    override suspend fun restoreSession(): UserDto? {
        if (!hasSavedToken()) return null
        return runCatching { apiClient.me().user }
            .onFailure { sessionStorage.clearAuth() }
            .getOrNull()
    }

    override suspend fun logout() {
        runCatching { apiClient.nativeLogout() }
        sessionStorage.clearAuth()
    }

    override suspend fun fetchNodes(): List<NodeSummaryDto> = apiClient.getNodes().items
}

fun List<NodeSummaryDto>.applyRealtimeReading(reading: RealtimeReadingData): List<NodeSummaryDto> =
    map { node ->
        if (node.nodeId != reading.nodeId) {
            node
        } else {
            val previous = node.latest
            node.copy(
                lastSeenAt = reading.createdAt,
                freshness = FreshnessStatus.FRESH,
                latest = ReadingDto(
                    id = previous?.id ?: "ws",
                    nodeId = reading.nodeId,
                    temperature = reading.temperature,
                    humidity = reading.humidity,
                    gas = reading.gas,
                    fan = previous?.fan ?: 0,
                    buzzer = previous?.buzzer ?: 0,
                    mode = previous?.mode ?: "auto",
                    state = previous?.state ?: "NORMAL",
                    sensorOk = previous?.sensorOk ?: true,
                    rssi = previous?.rssi ?: 0.0,
                    uptime = previous?.uptime ?: 0.0,
                    receivedAt = reading.createdAt,
                ),
            )
        }
    }
