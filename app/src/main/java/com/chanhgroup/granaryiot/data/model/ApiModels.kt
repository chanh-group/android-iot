package com.chanhgroup.granaryiot.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ApiErrorResponse(
    val error: String = "unknown_error",
)

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
)

@Serializable
data class UserDto(
    val id: String,
    val username: String,
    val role: String,
)

@Serializable
data class LoginResponse(
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_at") val expiresAt: String,
    val user: UserDto,
)

@Serializable
data class NodeAccessDto(
    val id: String,
    val nodeId: String,
    val name: String,
    val description: String? = null,
    val isActive: Boolean = true,
)

@Serializable
data class NodePresenceDto(
    val nodeId: String,
    val online: Boolean? = null,
    val retained: Boolean? = null,
    val intervalSec: Int? = null,
    val fanMode: String? = null,
    val ip: String? = null,
    val firmware: String? = null,
    val uptimeMs: Long? = null,
    val reason: String? = null,
    val receivedAt: String? = null,
    val observed: Boolean = false,
    val statusMayBeStale: Boolean = true,
)

@Serializable
data class TelemetryDto(
    val id: String,
    val nodeId: String,
    val seq: Int,
    val uptimeMs: Long,
    val temperatureC: Double,
    val humidityPct: Double,
    val indoorAbsoluteHumidityGm3: Double? = null,
    val outdoorTemperatureC: Double? = null,
    val outdoorHumidityPct: Double? = null,
    val outdoorAbsoluteHumidityGm3: Double? = null,
    val fanOn: Boolean,
    val fanMode: String? = null,
    val fanStatus: String? = null,
    val ledOn: Boolean,
    val buzzerOn: Boolean,
    val alertActive: Boolean,
    val intervalSec: Int,
    val receivedAt: String,
)

@Serializable
data class AlertPayloadDto(
    val nodeId: String? = null,
    val alertId: String? = null,
    val type: String? = null,
    val severity: String? = null,
    val metric: String? = null,
    val value: Double? = null,
    val threshold: Double? = null,
    val sensor: String? = null,
    val error: String? = null,
    val uptimeMs: Long? = null,
)

@Serializable
data class NodeAlertDto(
    val id: String,
    val alertId: String,
    val type: String,
    val severity: String,
    val payload: AlertPayloadDto = AlertPayloadDto(),
    val receivedAt: String,
)

/**
 * Aggregated node summary for the Dashboard list, combining
 * `/api/access/me/nodes`, `/api/nodes/:nodeId/status`, and latest telemetry.
 */
data class NodeDashboardItem(
    val node: NodeAccessDto,
    val presence: NodePresenceDto? = null,
    val latestTelemetry: TelemetryDto? = null,
)

@Serializable
data class SetFanModeAutoRequest(
    val cmd: String = "setFanMode",
    val mode: String = "auto",
)

@Serializable
data class SetFanModeManualRequest(
    val cmd: String = "setFanMode",
    val mode: String = "manual",
    val on: Boolean,
)

@Serializable
data class SetFanRequest(
    val cmd: String = "setFan",
    val on: Boolean,
)

@Serializable
data class SetLedRequest(
    val cmd: String = "setLed",
    val on: Boolean,
)

@Serializable
data class PingCommandRequest(
    val cmd: String = "ping",
)

@Serializable
data class CommandRecordDto(
    val id: String,
    val nodeId: String,
    val requestId: String,
    val status: String,
)

@Serializable
data class UpdateIntervalConfigRequest(
    val intervalSec: Int,
)

@Serializable
data class ConfigRecordDto(
    val id: String,
    val nodeId: String,
    val requestId: String,
    val intervalSec: Int,
    val status: String,
)
