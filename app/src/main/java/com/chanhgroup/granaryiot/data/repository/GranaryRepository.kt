package com.chanhgroup.granaryiot.data.repository

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.model.AlertDto
import com.chanhgroup.granaryiot.data.model.AlertsPageResponse
import com.chanhgroup.granaryiot.data.model.AppUserSummaryDto
import com.chanhgroup.granaryiot.data.model.CommandDto
import com.chanhgroup.granaryiot.data.model.ControlCommandDto
import com.chanhgroup.granaryiot.data.model.FreshnessStatus
import com.chanhgroup.granaryiot.data.model.NodeItemDto
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.data.model.NodeThresholdsDto
import com.chanhgroup.granaryiot.data.model.ReadingDto
import com.chanhgroup.granaryiot.data.model.ReadingsPageResponse
import com.chanhgroup.granaryiot.data.model.RealtimeReadingData
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.remote.GranaryApiClient

interface GranaryRepository {
    fun currentBaseUrl(): String
    fun recentBaseUrls(): List<String>
    fun hasSavedToken(): Boolean
    suspend fun login(baseUrl: String, username: String, password: String): UserDto
    suspend fun restoreSession(): UserDto?
    suspend fun logout()
    suspend fun fetchNodes(): List<NodeSummaryDto>
    suspend fun fetchNodeLatest(nodeId: String): ReadingDto
    suspend fun fetchNodeReadings(
        nodeId: String,
        fromUtc: String,
        toUtc: String,
        limit: Int = 200,
        cursor: String? = null,
    ): ReadingsPageResponse

    suspend fun fetchAlerts(
        nodeId: String? = null,
        status: String? = null,
        limit: Int = 30,
        cursor: String? = null,
    ): AlertsPageResponse

    suspend fun ackAlert(alertId: String): AlertDto
    suspend fun sendPingCommand(nodeId: String): CommandDto
    suspend fun fetchCommandStatus(nodeId: String, commandId: String): CommandDto
    suspend fun registerPushDevice(deviceId: String, fcmToken: String)
    suspend fun unregisterPushDevice(deviceId: String)
    suspend fun createNode(nodeId: String, name: String?, location: String?): NodeItemDto
    suspend fun updateNode(nodeId: String, name: String?, location: String?, isActive: Boolean?): NodeItemDto
    suspend fun fetchUsers(): List<AppUserSummaryDto>
    suspend fun createUser(username: String, password: String): UserDto
    suspend fun grantNodePermission(userId: String, nodeId: String, permission: String)
    suspend fun revokeNodePermission(userId: String, nodeId: String)
    suspend fun disableUser(userId: String)
    suspend fun sendControlCommand(
        nodeId: String,
        mode: String,
        fan: Int? = null,
        buzzer: Int? = null,
    ): ControlCommandDto

    suspend fun fetchControlCommandStatus(nodeId: String, commandId: String): ControlCommandDto
    suspend fun fetchNodeThresholds(nodeId: String): NodeThresholdsDto
    suspend fun updateNodeThresholds(
        nodeId: String,
        humOn: Double,
        humOff: Double,
        tempAlarm: Double,
        gasAlarm: Int,
    ): NodeThresholdsDto
}

class DefaultGranaryRepository(
    private val apiClient: GranaryApiClient,
    private val sessionStorage: SessionStorage,
) : GranaryRepository {

    override fun currentBaseUrl(): String = sessionStorage.getBaseUrl()

    override fun recentBaseUrls(): List<String> = sessionStorage.getRecentBaseUrls()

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

    override suspend fun fetchNodeLatest(nodeId: String): ReadingDto = apiClient.getNodeLatest(nodeId)

    override suspend fun fetchNodeReadings(
        nodeId: String,
        fromUtc: String,
        toUtc: String,
        limit: Int,
        cursor: String?,
    ): ReadingsPageResponse = apiClient.getNodeReadings(nodeId, fromUtc, toUtc, limit, cursor)

    override suspend fun fetchAlerts(
        nodeId: String?,
        status: String?,
        limit: Int,
        cursor: String?,
    ): AlertsPageResponse = apiClient.getAlerts(nodeId, status, limit, cursor)

    override suspend fun ackAlert(alertId: String): AlertDto = apiClient.ackAlert(alertId)

    override suspend fun sendPingCommand(nodeId: String): CommandDto = apiClient.sendPingCommand(nodeId)

    override suspend fun fetchCommandStatus(nodeId: String, commandId: String): CommandDto =
        apiClient.getCommandStatus(nodeId, commandId)

    override suspend fun registerPushDevice(deviceId: String, fcmToken: String) {
        apiClient.registerPushDevice(deviceId, fcmToken)
    }

    override suspend fun unregisterPushDevice(deviceId: String) {
        apiClient.unregisterPushDevice(deviceId)
    }

    override suspend fun createNode(nodeId: String, name: String?, location: String?): NodeItemDto =
        apiClient.createNode(nodeId, name, location)

    override suspend fun updateNode(
        nodeId: String,
        name: String?,
        location: String?,
        isActive: Boolean?,
    ): NodeItemDto = apiClient.updateNode(nodeId, name, location, isActive)

    override suspend fun fetchUsers(): List<AppUserSummaryDto> = apiClient.getUsers().items

    override suspend fun createUser(username: String, password: String): UserDto =
        apiClient.createUser(username, password)

    override suspend fun grantNodePermission(userId: String, nodeId: String, permission: String) {
        apiClient.grantNodePermission(userId, nodeId, permission)
    }

    override suspend fun revokeNodePermission(userId: String, nodeId: String) {
        apiClient.revokeNodePermission(userId, nodeId)
    }

    override suspend fun disableUser(userId: String) {
        apiClient.disableUser(userId)
    }

    override suspend fun sendControlCommand(
        nodeId: String,
        mode: String,
        fan: Int?,
        buzzer: Int?,
    ): ControlCommandDto = apiClient.sendControlCommand(nodeId, mode, fan, buzzer)

    override suspend fun fetchControlCommandStatus(nodeId: String, commandId: String): ControlCommandDto =
        apiClient.getControlCommandStatus(nodeId, commandId)

    override suspend fun fetchNodeThresholds(nodeId: String): NodeThresholdsDto =
        apiClient.getNodeThresholds(nodeId)

    override suspend fun updateNodeThresholds(
        nodeId: String,
        humOn: Double,
        humOff: Double,
        tempAlarm: Double,
        gasAlarm: Int,
    ): NodeThresholdsDto = apiClient.updateNodeThresholds(nodeId, humOn, humOff, tempAlarm, gasAlarm)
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
