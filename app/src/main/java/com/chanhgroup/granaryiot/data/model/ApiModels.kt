package com.chanhgroup.granaryiot.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    val id: String,
    val username: String,
    val role: String,
)

@Serializable
data class NativeLoginRequest(
    val username: String,
    val password: String,
)

@Serializable
data class NativeLoginResponse(
    val user: UserDto,
    val token: String,
)

@Serializable
data class MeResponse(
    val user: UserDto,
)

@Serializable
data class StatusOkResponse(
    val status: String,
)

@Serializable
data class ApiErrorResponse(
    val error: String,
)

@Serializable
enum class FreshnessStatus {
    @SerialName("fresh")
    FRESH,

    @SerialName("stale")
    STALE,

    @SerialName("unknown")
    UNKNOWN,

    @SerialName("no_telemetry")
    NO_TELEMETRY,
}

@Serializable
data class ReadingDto(
    val id: String,
    val nodeId: String,
    val temperature: Double,
    val humidity: Double,
    val gas: Double,
    val fan: Int,
    val buzzer: Int,
    val mode: String,
    val state: String,
    val sensorOk: Boolean,
    val rssi: Double,
    val uptime: Double,
    val mq2Ready: Boolean? = null,
    val gasHigh: Boolean? = null,
    val temperatureHigh: Boolean? = null,
    val receivedAt: String,
)

@Serializable
data class NodeSummaryDto(
    val nodeId: String,
    val name: String? = null,
    val location: String? = null,
    val isActive: Boolean,
    val lastSeenAt: String? = null,
    val connectionStatus: String? = null,
    val latest: ReadingDto? = null,
    val freshness: FreshnessStatus,
)

@Serializable
data class NodesListResponse(
    val items: List<NodeSummaryDto>,
)

@Serializable
data class LatestReadingResponse(
    val item: ReadingDto,
)

@Serializable
data class ReadingsPageResponse(
    val items: List<ReadingDto>,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
enum class AlertStatus {
    @SerialName("open")
    OPEN,

    @SerialName("ack")
    ACK,

    @SerialName("resolved")
    RESOLVED,
}

@Serializable
data class AlertDto(
    val id: String,
    @SerialName("node_id") val nodeId: String,
    val type: String,
    val value: Double,
    val status: AlertStatus,
    @SerialName("created_at") val createdAt: String,
    @SerialName("acknowledged_at") val acknowledgedAt: String? = null,
    @SerialName("acknowledged_by") val acknowledgedBy: String? = null,
    @SerialName("resolved_at") val resolvedAt: String? = null,
)

@Serializable
data class AlertsPageResponse(
    val items: List<AlertDto>,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
enum class CommandPublishStatus {
    @SerialName("pending")
    PENDING,

    @SerialName("published")
    PUBLISHED,

    @SerialName("publish_failed")
    PUBLISH_FAILED,

    @SerialName("publish_unknown")
    PUBLISH_UNKNOWN,
}

@Serializable
enum class CommandResult {
    @SerialName("pending")
    PENDING,

    @SerialName("pong")
    PONG,

    @SerialName("unknown")
    UNKNOWN,
}

@Serializable
data class PingCommandRequest(
    val type: String = "ping",
)

@Serializable
data class CommandDto(
    @SerialName("command_id") val commandId: String,
    @SerialName("node_id") val nodeId: String,
    val type: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("publish_status") val publishStatus: CommandPublishStatus,
    @SerialName("published_at") val publishedAt: String? = null,
    val result: CommandResult,
    @SerialName("responded_at") val respondedAt: String? = null,
    @SerialName("ack_deadline_at") val ackDeadlineAt: String,
    val error: String? = null,
)

@Serializable
data class CommandResponse(
    val command: CommandDto,
)

@Serializable
data class PushDeviceRegisterRequest(
    @SerialName("device_id") val deviceId: String,
    val token: String,
)

@Serializable
data class PushDeviceStatusResponse(
    val status: String,
)

@Serializable
data class CreateNodeRequest(
    val nodeId: String,
    val name: String? = null,
    val location: String? = null,
)

@Serializable
data class UpdateNodeRequest(
    val name: String? = null,
    val location: String? = null,
    val isActive: Boolean? = null,
)

@Serializable
data class NodeItemDto(
    val nodeId: String,
    val name: String? = null,
    val location: String? = null,
    val isActive: Boolean,
    val lastSeenAt: String? = null,
)

@Serializable
data class NodeItemResponse(
    val item: NodeItemDto,
)

@Serializable
data class CreateUserRequest(
    val username: String,
    val password: String,
)

@Serializable
data class CreateUserResponse(
    val user: UserDto,
)

@Serializable
data class NodeGrantSummaryDto(
    val nodeId: String,
    val permission: String,
)

@Serializable
data class AppUserSummaryDto(
    val id: String,
    val username: String,
    val isActive: Boolean,
    val createdAt: String,
    val permissions: List<NodeGrantSummaryDto> = emptyList(),
)

@Serializable
data class UsersListResponse(
    val items: List<AppUserSummaryDto>,
)

@Serializable
data class GrantNodePermissionRequest(
    val permission: String,
)

@Serializable
data class ControlCommandRequest(
    val mode: String,
    val fan: Int? = null,
    val buzzer: Int? = null,
)

@Serializable
data class ControlCommandDto(
    @SerialName("command_id") val commandId: String,
    @SerialName("node_id") val nodeId: String,
    val mode: String,
    val fan: Int? = null,
    val buzzer: Int? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("publish_status") val publishStatus: CommandPublishStatus,
    @SerialName("published_at") val publishedAt: String? = null,
    val result: String,
    val reason: String? = null,
    @SerialName("applied_mode") val appliedMode: String? = null,
    @SerialName("applied_fan") val appliedFan: Int? = null,
    @SerialName("applied_buzzer") val appliedBuzzer: Int? = null,
    @SerialName("responded_at") val respondedAt: String? = null,
    @SerialName("ack_deadline_at") val ackDeadlineAt: String,
    val error: String? = null,
)

@Serializable
data class ControlCommandResponse(
    val command: ControlCommandDto,
)

@Serializable
data class ThresholdValuesDto(
    val version: Int = 0,
    @SerialName("hum_on") val humOn: Double = 80.0,
    @SerialName("hum_off") val humOff: Double = 70.0,
    @SerialName("temp_alarm") val tempAlarm: Double = 45.0,
    @SerialName("gas_alarm") val gasAlarm: Int = 1500,
)

@Serializable
data class NodeThresholdsDto(
    @SerialName("node_id") val nodeId: String,
    val desired: ThresholdValuesDto,
    @SerialName("applied_version") val appliedVersion: Int? = null,
    @SerialName("applied_at") val appliedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String,
)

@Serializable
data class UpdateThresholdsRequest(
    @SerialName("hum_on") val humOn: Double,
    @SerialName("hum_off") val humOff: Double,
    @SerialName("temp_alarm") val tempAlarm: Double,
    @SerialName("gas_alarm") val gasAlarm: Int,
)
