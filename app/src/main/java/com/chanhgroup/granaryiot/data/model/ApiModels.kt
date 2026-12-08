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
    val receivedAt: String,
)

@Serializable
data class NodeSummaryDto(
    val nodeId: String,
    val name: String? = null,
    val location: String? = null,
    val isActive: Boolean,
    val lastSeenAt: String? = null,
    val latest: ReadingDto? = null,
    val freshness: FreshnessStatus,
)

@Serializable
data class NodesListResponse(
    val items: List<NodeSummaryDto>,
)
