package com.chanhgroup.granaryiot.data.remote

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.model.FanMargins
import com.chanhgroup.granaryiot.data.model.AlertThresholds
import com.chanhgroup.granaryiot.data.model.ApiErrorResponse
import com.chanhgroup.granaryiot.data.model.CommandRecordDto
import com.chanhgroup.granaryiot.data.model.ConfigRecordDto
import com.chanhgroup.granaryiot.data.model.LoginRequest
import com.chanhgroup.granaryiot.data.model.LoginResponse
import com.chanhgroup.granaryiot.data.model.NodeAccessDto
import com.chanhgroup.granaryiot.data.model.NodeAlertDto
import com.chanhgroup.granaryiot.data.model.NodePresenceDto
import com.chanhgroup.granaryiot.data.model.PingCommandRequest
import com.chanhgroup.granaryiot.data.model.SetFanModeAutoRequest
import com.chanhgroup.granaryiot.data.model.SetFanModeManualRequest
import com.chanhgroup.granaryiot.data.model.SetFanRequest
import com.chanhgroup.granaryiot.data.model.SetLedRequest
import com.chanhgroup.granaryiot.data.model.SilenceAlarmRequest
import com.chanhgroup.granaryiot.data.model.TelemetryDto
import com.chanhgroup.granaryiot.data.model.UpdateIntervalConfigRequest
import com.chanhgroup.granaryiot.data.model.UserDto
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

class ApiException(
    val statusCode: Int,
    val errorCode: String,
    message: String = "HTTP $statusCode ($errorCode)",
) : IOException(message)

class GranaryApiClient(
    private val okHttpClient: OkHttpClient,
    private val sessionStorage: SessionStorage,
    private val json: Json = defaultJson,
) {
    suspend fun login(baseUrl: String, username: String, password: String): LoginResponse {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val body = json.encodeToString(LoginRequest(username = username, password = password))
        val request = Request.Builder()
            .url("$cleanBase/api/auth/login")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun me(): UserDto {
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/auth/me")
            .get()
            .build()
        return execute(request)
    }

    suspend fun logout() {
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/auth/logout")
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        executeNoContent(request)
    }

    suspend fun getMyNodes(): List<NodeAccessDto> {
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/access/me/nodes")
            .get()
            .build()
        return execute(request)
    }

    suspend fun getNodeStatus(nodeId: String): NodePresenceDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("status")
            .build()
        return execute(Request.Builder().url(url).get().build())
    }

    suspend fun getLatestNodeTelemetry(nodeId: String): TelemetryDto? {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl().newBuilder()
            .addPathSegment(nodeId).addPathSegment("telemetry").addPathSegment("latest").build()
        return execute(Request.Builder().url(url).get().build())
    }

    suspend fun getNodeTelemetry(
        nodeId: String,
        fromUtc: String,
        toUtc: String,
        limit: Int = 500,
    ): List<TelemetryDto> {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("telemetry")
            .addQueryParameter("from", fromUtc)
            .addQueryParameter("to", toUtc)
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("order", "latest")
            .build()
        return execute(Request.Builder().url(url).get().build())
    }

    suspend fun getNodeAlerts(nodeId: String, limit: Int = 100): List<NodeAlertDto> {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("alerts")
            .addQueryParameter("limit", limit.toString())
            .build()
        return execute(Request.Builder().url(url).get().build())
    }

    suspend fun sendSetFanModeAuto(nodeId: String): CommandRecordDto =
        postCommand(nodeId, json.encodeToString(SetFanModeAutoRequest()))

    suspend fun sendSetFanModeManual(nodeId: String, on: Boolean): CommandRecordDto =
        postCommand(nodeId, json.encodeToString(SetFanModeManualRequest(on = on)))

    suspend fun sendSetFan(nodeId: String, on: Boolean): CommandRecordDto =
        postCommand(nodeId, json.encodeToString(SetFanRequest(on = on)))

    suspend fun sendSetLed(nodeId: String, on: Boolean): CommandRecordDto =
        postCommand(nodeId, json.encodeToString(SetLedRequest(on = on)))

    suspend fun sendSilenceAlarm(nodeId: String): CommandRecordDto =
        postCommand(nodeId, json.encodeToString(SilenceAlarmRequest()))

    suspend fun sendFanMargins(nodeId: String, margins: FanMargins): CommandRecordDto =
        postCommand(nodeId, json.encodeToString(margins))

    suspend fun sendThresholds(nodeId: String, thresholds: AlertThresholds): CommandRecordDto =
        postCommand(nodeId, json.encodeToString(thresholds))

    suspend fun getCommand(nodeId: String, requestId: String): CommandRecordDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl().newBuilder()
            .addPathSegment(nodeId).addPathSegment("commands").addPathSegment(requestId).build()
        return execute(Request.Builder().url(url).get().build())
    }

    suspend fun getConfig(nodeId: String, requestId: String): ConfigRecordDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl().newBuilder()
            .addPathSegment(nodeId).addPathSegment("config").addPathSegment(requestId).build()
        return execute(Request.Builder().url(url).get().build())
    }

    suspend fun sendPing(nodeId: String): CommandRecordDto =
        postCommand(nodeId, json.encodeToString(PingCommandRequest()))

    suspend fun sendIntervalConfig(nodeId: String, intervalSec: Int): ConfigRecordDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("config")
            .build()
        val body = json.encodeToString(UpdateIntervalConfigRequest(intervalSec = intervalSec))
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    private suspend fun postCommand(nodeId: String, jsonBody: String): CommandRecordDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("commands")
            .build()
        val request = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    private suspend inline fun <reified T> execute(request: Request): T = executeCall(request) { response ->
        val rawBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            val errorCode = runCatching {
                json.decodeFromString<ApiErrorResponse>(rawBody).error
            }.getOrDefault("http_${response.code}")
            throw ApiException(statusCode = response.code, errorCode = errorCode)
        }
        json.decodeFromString(rawBody)
    }

    private suspend fun executeNoContent(request: Request) = executeCall(request) { response ->
        if (!response.isSuccessful) {
            val rawBody = response.body?.string().orEmpty()
            val errorCode = runCatching {
                json.decodeFromString<ApiErrorResponse>(rawBody).error
            }.getOrDefault("http_${response.code}")
            throw ApiException(statusCode = response.code, errorCode = errorCode)
        }
    }

    private suspend fun <T> executeCall(request: Request, process: (Response) -> T): T =
        suspendCancellableCoroutine { continuation ->
            val call = okHttpClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    continuation.resumeWith(runCatching { response.use(process) })
                }
            })
        }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val defaultJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
}
