package com.chanhgroup.granaryiot.data.repository

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.model.FanMargins
import com.chanhgroup.granaryiot.data.model.AlertThresholds
import com.chanhgroup.granaryiot.data.model.CommandRecordDto
import com.chanhgroup.granaryiot.data.model.ConfigRecordDto
import com.chanhgroup.granaryiot.data.model.NodeAccessDto
import com.chanhgroup.granaryiot.data.model.NodeAlertDto
import com.chanhgroup.granaryiot.data.model.NodeDashboardItem
import com.chanhgroup.granaryiot.data.model.NodePresenceDto
import com.chanhgroup.granaryiot.data.model.TelemetryDto
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.remote.GranaryApiClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Instant

interface GranaryRepository {
    fun currentBaseUrl(): String
    fun recentBaseUrls(): List<String>
    fun hasSavedToken(): Boolean
    suspend fun login(baseUrl: String, username: String, password: String): UserDto
    suspend fun restoreSession(): UserDto?
    suspend fun logout()
    suspend fun fetchMyNodes(): List<NodeAccessDto>
    suspend fun fetchDashboardNodes(): List<NodeDashboardItem>
    suspend fun fetchNodeStatus(nodeId: String): NodePresenceDto
    suspend fun fetchLatestNodeTelemetry(nodeId: String): TelemetryDto?
    suspend fun fetchNodeTelemetry(
        nodeId: String,
        fromUtc: String,
        toUtc: String,
        limit: Int = 500,
    ): List<TelemetryDto>

    suspend fun fetchNodeAlerts(nodeId: String, limit: Int = 100): List<NodeAlertDto>
    suspend fun sendSetFanModeAuto(nodeId: String): CommandRecordDto
    suspend fun sendSetFanModeManual(nodeId: String, on: Boolean): CommandRecordDto
    suspend fun sendSetFan(nodeId: String, on: Boolean): CommandRecordDto
    suspend fun sendSetLed(nodeId: String, on: Boolean): CommandRecordDto
    suspend fun sendSilenceAlarm(nodeId: String): CommandRecordDto = sendSetLed(nodeId, false)
    suspend fun sendFanMargins(nodeId: String, margins: FanMargins): CommandRecordDto
    suspend fun sendThresholds(nodeId: String, thresholds: AlertThresholds): CommandRecordDto
    suspend fun fetchCommand(nodeId: String, requestId: String): CommandRecordDto
    suspend fun sendPing(nodeId: String): CommandRecordDto
    suspend fun fetchConfig(nodeId: String, requestId: String): ConfigRecordDto
    suspend fun sendIntervalConfig(nodeId: String, intervalSec: Int): ConfigRecordDto
}

class DefaultGranaryRepository(
    private val apiClient: GranaryApiClient,
    private val sessionStorage: SessionStorage,
    private val nowProvider: () -> Instant = { Instant.now() },
) : GranaryRepository {

    override fun currentBaseUrl(): String = sessionStorage.getBaseUrl()

    override fun recentBaseUrls(): List<String> = sessionStorage.getRecentBaseUrls()

    override fun hasSavedToken(): Boolean = !sessionStorage.getToken().isNullOrBlank()

    override suspend fun login(baseUrl: String, username: String, password: String): UserDto {
        sessionStorage.setBaseUrl(baseUrl)
        val normalizedUrl = sessionStorage.getBaseUrl()
        val response = apiClient.login(normalizedUrl, username, password)
        sessionStorage.saveAuth(
            token = response.accessToken,
            userId = response.user.id,
            username = response.user.username,
            role = response.user.role,
        )
        return response.user
    }

    override suspend fun restoreSession(): UserDto? {
        if (!hasSavedToken()) return null
        return runCatching { apiClient.me() }
            .onFailure { sessionStorage.clearAuth() }
            .getOrNull()
    }

    override suspend fun logout() {
        runCatching { apiClient.logout() }
        sessionStorage.clearAuth()
    }

    override suspend fun fetchMyNodes(): List<NodeAccessDto> = apiClient.getMyNodes()

    override suspend fun fetchDashboardNodes(): List<NodeDashboardItem> = coroutineScope {
        val nodes = apiClient.getMyNodes()
        nodes.map { node ->
            async {
                val presenceDeferred = async { runCatching { apiClient.getNodeStatus(node.nodeId) }.getOrNull() }
                val telemetryDeferred = async {
                    runCatching { apiClient.getLatestNodeTelemetry(node.nodeId) }.getOrNull()
                }
                NodeDashboardItem(
                    node = node,
                    presence = presenceDeferred.await(),
                    latestTelemetry = telemetryDeferred.await(),
                )
            }
        }.awaitAll()
    }

    override suspend fun fetchNodeStatus(nodeId: String): NodePresenceDto =
        apiClient.getNodeStatus(nodeId)

    override suspend fun fetchLatestNodeTelemetry(nodeId: String): TelemetryDto? =
        apiClient.getLatestNodeTelemetry(nodeId)

    override suspend fun fetchNodeTelemetry(
        nodeId: String,
        fromUtc: String,
        toUtc: String,
        limit: Int,
    ): List<TelemetryDto> = apiClient.getNodeTelemetry(nodeId, fromUtc, toUtc, limit)

    override suspend fun fetchNodeAlerts(nodeId: String, limit: Int): List<NodeAlertDto> =
        apiClient.getNodeAlerts(nodeId, limit)

    override suspend fun sendSetFanModeAuto(nodeId: String): CommandRecordDto =
        apiClient.sendSetFanModeAuto(nodeId)

    override suspend fun sendSetFanModeManual(nodeId: String, on: Boolean): CommandRecordDto =
        apiClient.sendSetFanModeManual(nodeId, on)

    override suspend fun sendSetFan(nodeId: String, on: Boolean): CommandRecordDto =
        apiClient.sendSetFan(nodeId, on)

    override suspend fun sendSetLed(nodeId: String, on: Boolean): CommandRecordDto =
        apiClient.sendSetLed(nodeId, on)

    override suspend fun sendSilenceAlarm(nodeId: String): CommandRecordDto =
        apiClient.sendSilenceAlarm(nodeId)

    override suspend fun sendFanMargins(nodeId: String, margins: FanMargins): CommandRecordDto =
        apiClient.sendFanMargins(nodeId, margins)

    override suspend fun sendThresholds(nodeId: String, thresholds: AlertThresholds): CommandRecordDto =
        apiClient.sendThresholds(nodeId, thresholds)

    override suspend fun fetchCommand(nodeId: String, requestId: String): CommandRecordDto =
        apiClient.getCommand(nodeId, requestId)

    override suspend fun sendPing(nodeId: String): CommandRecordDto =
        apiClient.sendPing(nodeId)

    override suspend fun fetchConfig(nodeId: String, requestId: String): ConfigRecordDto =
        apiClient.getConfig(nodeId, requestId)

    override suspend fun sendIntervalConfig(nodeId: String, intervalSec: Int): ConfigRecordDto =
        apiClient.sendIntervalConfig(nodeId, intervalSec)
}
