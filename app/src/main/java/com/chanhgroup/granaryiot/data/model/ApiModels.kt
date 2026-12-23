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
    val gasRaw: Int? = null,
    val gasWarmup: Boolean? = null,
    val gasAlertActive: Boolean? = null,
    val alarmSilenced: Boolean? = null,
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
data class SilenceAlarmRequest(
    val cmd: String = "silenceAlarm",
)

@Serializable
data class PingCommandRequest(
    val cmd: String = "ping",
)

@Serializable
data class FanMargins(
    val fanAhOnGm3: Double,
    val fanAhKeepGm3: Double,
    val fanCoolOnC: Double,
    val fanCoolKeepC: Double,
    val cmd: String = "setFanMargins",
) {
    fun valid(): Boolean = listOf(fanAhOnGm3, fanAhKeepGm3, fanCoolOnC, fanCoolKeepC).all { it.isFinite() && it in 0.0..20.0 } &&
        fanAhKeepGm3 <= fanAhOnGm3 && fanCoolKeepC <= fanCoolOnC
}

@Serializable
data class AlertThresholds(
    val tempHighC: Double,
    val tempClearC: Double,
    val humidityHighPct: Double,
    val humidityClearPct: Double,
    val gasHighRaw: Int,
    val gasClearRaw: Int,
    val cmd: String = "setAlertThresholds",
) {
    fun valid(): Boolean = validWithMinTemperature(0.0)

    internal fun validWithMinTemperature(minTemp: Double): Boolean = tempHighC.isFinite() && tempClearC.isFinite() &&
        tempHighC in minTemp..100.0 && tempClearC in minTemp..100.0 && tempClearC < tempHighC &&
        humidityHighPct.isFinite() && humidityClearPct.isFinite() &&
        humidityHighPct in 0.0..100.0 && humidityClearPct in 0.0..100.0 && humidityClearPct < humidityHighPct &&
        gasHighRaw in 0..4095 && gasClearRaw in 0..4095 && gasClearRaw < gasHighRaw
}

@Serializable
data class CommandStateDto(
    val ledOn: Boolean? = null,
    val tempHighC: Double? = null,
    val tempClearC: Double? = null,
    val humidityHighPct: Double? = null,
    val humidityClearPct: Double? = null,
    val gasHighRaw: Int? = null,
    val gasClearRaw: Int? = null,
    val fanOn: Boolean? = null,
    val fanMode: String? = null,
    val fanStatus: String? = null,
    val fanAhOnGm3: Double? = null,
    val fanAhKeepGm3: Double? = null,
    val fanCoolOnC: Double? = null,
    val fanCoolKeepC: Double? = null,
    val buzzerOn: Boolean? = null,
    val alertActive: Boolean? = null,
    val alarmSilenced: Boolean? = null,
) {
    fun fanMargins(): FanMargins? {
        return FanMargins(fanAhOnGm3 ?: return null, fanAhKeepGm3 ?: return null,
            fanCoolOnC ?: return null, fanCoolKeepC ?: return null).takeIf { it.valid() }
    }

    fun validFan(): Boolean = when (fanMode) {
        "manual" -> (fanOn == true && fanStatus == "on_manual") || (fanOn == false && fanStatus == "off_manual")
        "auto" -> when (fanStatus) {
            "on_humidity", "on_temperature" -> fanOn == true
            "idle", "blocked_outdoor_humid", "blocked_outdoor_warm", "blocked_sensor_fault" -> fanOn == false
            else -> false
        }
        else -> false
    }

    fun thresholds(): AlertThresholds? {
        val t = AlertThresholds(tempHighC ?: return null, tempClearC ?: return null,
            humidityHighPct ?: return null, humidityClearPct ?: return null,
            gasHighRaw ?: return null, gasClearRaw ?: return null)
        return t.takeIf { it.validWithMinTemperature(-40.0) }
    }
}

@Serializable
data class CommandAckDto(
    val requestId: String,
    val cmd: String? = null,
    val ok: Boolean,
    val error: String? = null,
    val state: CommandStateDto? = null,
)

@Serializable
data class CommandRecordDto(
    val id: String,
    val nodeId: String,
    val requestId: String,
    val status: String,
    val response: CommandAckDto? = null,
    val respondedAt: String? = null,
)

@Serializable
data class UpdateIntervalConfigRequest(
    val intervalSec: Int,
)

@Serializable
data class ConfigAckDto(
    val requestId: String,
    val type: String? = null,
    val ok: Boolean,
    val intervalSec: Int? = null,
    val error: String? = null,
)

@Serializable
data class ConfigRecordDto(
    val id: String,
    val nodeId: String,
    val requestId: String,
    val intervalSec: Int,
    val status: String,
    val response: ConfigAckDto? = null,
    val respondedAt: String? = null,
)
