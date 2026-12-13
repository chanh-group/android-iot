package com.chanhgroup.granaryiot

import com.chanhgroup.granaryiot.core.network.RealtimeEventSource
import com.chanhgroup.granaryiot.core.network.WsConnectionState
import com.chanhgroup.granaryiot.data.model.AlertDto
import com.chanhgroup.granaryiot.data.model.AlertStatus
import com.chanhgroup.granaryiot.data.model.AlertsPageResponse
import com.chanhgroup.granaryiot.data.model.AppUserSummaryDto
import com.chanhgroup.granaryiot.data.model.CommandDto
import com.chanhgroup.granaryiot.data.model.CommandPublishStatus
import com.chanhgroup.granaryiot.data.model.CommandResult
import com.chanhgroup.granaryiot.data.model.ControlCommandDto
import com.chanhgroup.granaryiot.data.model.NodeItemDto
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.data.model.NodeThresholdsDto
import com.chanhgroup.granaryiot.data.model.ReadingDto
import com.chanhgroup.granaryiot.data.model.ReadingsPageResponse
import com.chanhgroup.granaryiot.data.model.RealtimeEvent
import com.chanhgroup.granaryiot.data.model.ThresholdValuesDto
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

open class FakeGranaryRepository : GranaryRepository {
    override fun currentBaseUrl(): String = "http://10.0.2.2:3000"
    override fun recentBaseUrls(): List<String> = listOf("http://10.0.2.2:3000")
    override fun hasSavedToken(): Boolean = true
    override suspend fun login(baseUrl: String, username: String, password: String) =
        UserDto("u1", username, "user")

    override suspend fun restoreSession(): UserDto? = UserDto("u1", "operator", "user")
    override suspend fun logout() {}
    override suspend fun fetchNodes(): List<NodeSummaryDto> = emptyList()

    override suspend fun fetchNodeLatest(nodeId: String): ReadingDto = ReadingDto(
        id = "1",
        nodeId = nodeId,
        temperature = 30.0,
        humidity = 70.0,
        gas = 500.0,
        fan = 0,
        buzzer = 0,
        mode = "auto",
        state = "NORMAL",
        sensorOk = true,
        rssi = -60.0,
        uptime = 100.0,
        receivedAt = "2026-12-08T10:00:00.000Z",
    )

    override suspend fun fetchNodeReadings(
        nodeId: String,
        fromUtc: String,
        toUtc: String,
        limit: Int,
        cursor: String?,
    ): ReadingsPageResponse = ReadingsPageResponse(emptyList(), null)

    override suspend fun fetchAlerts(
        nodeId: String?,
        status: String?,
        limit: Int,
        cursor: String?,
    ): AlertsPageResponse = AlertsPageResponse(emptyList(), null)

    override suspend fun ackAlert(alertId: String): AlertDto = AlertDto(
        id = alertId,
        nodeId = "kho_A_01",
        type = "humidity_high",
        value = 84.0,
        status = AlertStatus.ACK,
        createdAt = "2026-12-08T10:00:00.000Z",
        acknowledgedAt = "2026-12-08T10:01:00.000Z",
        acknowledgedBy = "u1",
    )

    override suspend fun sendPingCommand(nodeId: String): CommandDto = CommandDto(
        commandId = "cmd-1",
        nodeId = nodeId,
        type = "ping",
        createdAt = "2026-12-08T10:00:00.000Z",
        publishStatus = CommandPublishStatus.PUBLISHED,
        result = CommandResult.PENDING,
        ackDeadlineAt = "2026-12-08T10:00:30.000Z",
    )

    override suspend fun fetchCommandStatus(nodeId: String, commandId: String): CommandDto =
        sendPingCommand(nodeId).copy(commandId = commandId, result = CommandResult.PONG)

    override suspend fun sendControlCommand(
        nodeId: String,
        mode: String,
        fan: Int?,
        buzzer: Int?,
    ): ControlCommandDto = ControlCommandDto(
        commandId = "ctrl-1",
        nodeId = nodeId,
        mode = mode,
        fan = fan,
        buzzer = buzzer,
        createdAt = "2026-12-13T10:00:00.000Z",
        publishStatus = CommandPublishStatus.PUBLISHED,
        result = "pending",
        ackDeadlineAt = "2026-12-13T10:00:30.000Z",
    )

    override suspend fun fetchControlCommandStatus(
        nodeId: String,
        commandId: String,
    ): ControlCommandDto = sendControlCommand(nodeId, "manual", 1, null).copy(
        commandId = commandId,
        result = "applied",
        appliedMode = "manual",
        appliedFan = 1,
        appliedBuzzer = 0,
    )

    override suspend fun fetchNodeThresholds(nodeId: String): NodeThresholdsDto = NodeThresholdsDto(
        nodeId = nodeId,
        desired = ThresholdValuesDto(),
        appliedVersion = null,
        appliedAt = null,
        syncStatus = "default",
    )

    override suspend fun updateNodeThresholds(
        nodeId: String,
        humOn: Double,
        humOff: Double,
        tempAlarm: Double,
        gasAlarm: Int,
    ): NodeThresholdsDto = NodeThresholdsDto(
        nodeId = nodeId,
        desired = ThresholdValuesDto(
            version = 1,
            humOn = humOn,
            humOff = humOff,
            tempAlarm = tempAlarm,
            gasAlarm = gasAlarm,
        ),
        appliedVersion = null,
        appliedAt = null,
        syncStatus = "pending",
    )

    override suspend fun registerPushDevice(deviceId: String, fcmToken: String) {}
    override suspend fun unregisterPushDevice(deviceId: String) {}
    override suspend fun createNode(nodeId: String, name: String?, location: String?) =
        NodeItemDto(nodeId = nodeId, name = name, location = location, isActive = true)

    override suspend fun updateNode(nodeId: String, name: String?, location: String?, isActive: Boolean?) =
        NodeItemDto(nodeId = nodeId, name = name, location = location, isActive = isActive ?: true)

    override suspend fun fetchUsers(): List<AppUserSummaryDto> = emptyList()
    override suspend fun createUser(username: String, password: String) = UserDto("u-new", username, "user")
    override suspend fun grantNodePermission(userId: String, nodeId: String, permission: String) {}
    override suspend fun revokeNodePermission(userId: String, nodeId: String) {}
    override suspend fun disableUser(userId: String) {}
}

class FakeRealtimeSource : RealtimeEventSource {
    override val connectionState = MutableStateFlow(WsConnectionState.CONNECTED)
    override val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 16)
    override val resyncSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override fun connect() {}
    override fun disconnect() {}
}
