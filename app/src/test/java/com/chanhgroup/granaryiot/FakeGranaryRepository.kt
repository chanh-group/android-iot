package com.chanhgroup.granaryiot

import com.chanhgroup.granaryiot.data.model.AlertPayloadDto
import com.chanhgroup.granaryiot.data.model.CommandRecordDto
import com.chanhgroup.granaryiot.data.model.ConfigRecordDto
import com.chanhgroup.granaryiot.data.model.NodeAccessDto
import com.chanhgroup.granaryiot.data.model.NodeAlertDto
import com.chanhgroup.granaryiot.data.model.NodeDashboardItem
import com.chanhgroup.granaryiot.data.model.NodePresenceDto
import com.chanhgroup.granaryiot.data.model.TelemetryDto
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.repository.GranaryRepository

open class FakeGranaryRepository : GranaryRepository {
    override fun currentBaseUrl(): String = "http://10.0.2.2:3000"
    override fun recentBaseUrls(): List<String> = listOf("http://10.0.2.2:3000")
    override fun hasSavedToken(): Boolean = true
    override suspend fun login(baseUrl: String, username: String, password: String) =
        UserDto("u1", username, "user")

    override suspend fun restoreSession(): UserDto? = UserDto("u1", "operator", "user")
    override suspend fun logout() {}

    override suspend fun fetchMyNodes(): List<NodeAccessDto> = listOf(
        NodeAccessDto(id = "uuid-1", nodeId = "node-01", name = "Kho 1", description = "Tang 1", isActive = true),
    )

    override suspend fun fetchDashboardNodes(): List<NodeDashboardItem> = listOf(
        NodeDashboardItem(
            node = fetchMyNodes().first(),
            presence = fetchNodeStatus("node-01"),
            latestTelemetry = sampleTelemetry("node-01"),
        ),
    )

    override suspend fun fetchNodeStatus(nodeId: String): NodePresenceDto = NodePresenceDto(
        nodeId = nodeId,
        online = true,
        retained = true,
        intervalSec = 10,
        fanMode = "auto",
        ip = "192.168.1.57",
        firmware = "1.1.0",
        uptimeMs = 15000L,
        receivedAt = "2026-12-17T10:00:00.000Z",
        observed = true,
        statusMayBeStale = true,
    )

    override suspend fun fetchLatestNodeTelemetry(nodeId: String): TelemetryDto? = sampleTelemetry(nodeId)

    override suspend fun fetchNodeTelemetry(
        nodeId: String,
        fromUtc: String,
        toUtc: String,
        limit: Int,
    ): List<TelemetryDto> = listOf(sampleTelemetry(nodeId))

    override suspend fun fetchNodeAlerts(nodeId: String, limit: Int): List<NodeAlertDto> = listOf(
        NodeAlertDto(
            id = "a1",
            alertId = "$nodeId-boot-1",
            type = "humidity_high",
            severity = "warning",
            payload = AlertPayloadDto(
                nodeId = nodeId,
                metric = "humidityPct",
                value = 78.2,
                threshold = 75.0,
            ),
            receivedAt = "2026-12-17T10:00:00.000Z",
        ),
    )

    override suspend fun sendSetFanModeAuto(nodeId: String) =
        CommandRecordDto("c1", nodeId, "req-1", "published")

    override suspend fun sendSetFanModeManual(nodeId: String, on: Boolean) =
        CommandRecordDto("c2", nodeId, "req-2", "published")

    override suspend fun sendSetFan(nodeId: String, on: Boolean) =
        CommandRecordDto("c3", nodeId, "req-3", "published")

    override suspend fun sendSetLed(nodeId: String, on: Boolean) =
        CommandRecordDto("c4", nodeId, "req-4", "published")

    override suspend fun sendFanMargins(nodeId: String, margins: com.chanhgroup.granaryiot.data.model.FanMargins) =
        CommandRecordDto("c7", nodeId, "req-7", "published")

    override suspend fun sendThresholds(nodeId: String, thresholds: com.chanhgroup.granaryiot.data.model.AlertThresholds) =
        CommandRecordDto("c6", nodeId, "req-6", "published")

    override suspend fun fetchCommand(nodeId: String, requestId: String) =
        CommandRecordDto("c", nodeId, requestId, "published")

    override suspend fun sendPing(nodeId: String) =
        CommandRecordDto("c5", nodeId, "req-5", "published")

    override suspend fun fetchConfig(nodeId: String, requestId: String) =
        ConfigRecordDto("cfg1", nodeId, requestId, 15, "applied",
            com.chanhgroup.granaryiot.data.model.ConfigAckDto(requestId, "configAck", true, 15), "2026-12-17T12:00:00Z")

    override suspend fun sendIntervalConfig(nodeId: String, intervalSec: Int) =
        ConfigRecordDto("cfg1", nodeId, "req-cfg-1", intervalSec, "published")

    companion object {
        fun sampleTelemetry(nodeId: String) = TelemetryDto(
            id = "t1",
            nodeId = nodeId,
            seq = 1,
            uptimeMs = 123456L,
            temperatureC = 28.4,
            humidityPct = 68.5,
            indoorAbsoluteHumidityGm3 = 18.2,
            outdoorTemperatureC = 30.1,
            outdoorHumidityPct = 60.0,
            outdoorAbsoluteHumidityGm3 = 16.5,
            fanOn = false,
            fanMode = "auto",
            fanStatus = "idle",
            ledOn = true,
            buzzerOn = false,
            alertActive = false,
            intervalSec = 10,
            receivedAt = "2026-12-17T10:00:00.000Z",
        )
    }
}
