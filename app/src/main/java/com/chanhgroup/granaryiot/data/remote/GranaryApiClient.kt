package com.chanhgroup.granaryiot.data.remote

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.model.AlertDto
import com.chanhgroup.granaryiot.data.model.AlertsPageResponse
import com.chanhgroup.granaryiot.data.model.ApiErrorResponse
import com.chanhgroup.granaryiot.data.model.CommandDto
import com.chanhgroup.granaryiot.data.model.CommandResponse
import com.chanhgroup.granaryiot.data.model.ControlCommandDto
import com.chanhgroup.granaryiot.data.model.ControlCommandRequest
import com.chanhgroup.granaryiot.data.model.ControlCommandResponse
import com.chanhgroup.granaryiot.data.model.CreateNodeRequest
import com.chanhgroup.granaryiot.data.model.CreateUserRequest
import com.chanhgroup.granaryiot.data.model.CreateUserResponse
import com.chanhgroup.granaryiot.data.model.GrantNodePermissionRequest
import com.chanhgroup.granaryiot.data.model.LatestReadingResponse
import com.chanhgroup.granaryiot.data.model.MeResponse
import com.chanhgroup.granaryiot.data.model.NativeLoginRequest
import com.chanhgroup.granaryiot.data.model.NativeLoginResponse
import com.chanhgroup.granaryiot.data.model.NodeItemDto
import com.chanhgroup.granaryiot.data.model.NodeItemResponse
import com.chanhgroup.granaryiot.data.model.NodeThresholdsDto
import com.chanhgroup.granaryiot.data.model.NodesListResponse
import com.chanhgroup.granaryiot.data.model.PingCommandRequest
import com.chanhgroup.granaryiot.data.model.PushDeviceRegisterRequest
import com.chanhgroup.granaryiot.data.model.PushDeviceStatusResponse
import com.chanhgroup.granaryiot.data.model.ReadingDto
import com.chanhgroup.granaryiot.data.model.ReadingsPageResponse
import com.chanhgroup.granaryiot.data.model.StatusOkResponse
import com.chanhgroup.granaryiot.data.model.UpdateNodeRequest
import com.chanhgroup.granaryiot.data.model.UpdateThresholdsRequest
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.model.UsersListResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
    suspend fun nativeLogin(baseUrl: String, username: String, password: String): NativeLoginResponse {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val body = json.encodeToString(NativeLoginRequest(username = username, password = password))
        val request = Request.Builder()
            .url("$cleanBase/api/auth/native/login")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun me(): MeResponse {
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/auth/me")
            .get()
            .build()
        return execute(request)
    }

    suspend fun nativeLogout(): StatusOkResponse {
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/auth/native/logout")
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun getNodes(): NodesListResponse {
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/nodes")
            .get()
            .build()
        return execute(request)
    }

    suspend fun getNodeLatest(nodeId: String): ReadingDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("latest")
            .build()
        return execute<LatestReadingResponse>(Request.Builder().url(url).get().build()).item
    }

    suspend fun getNodeReadings(
        nodeId: String,
        fromUtc: String,
        toUtc: String,
        limit: Int = 200,
        cursor: String? = null,
    ): ReadingsPageResponse {
        val urlBuilder = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("readings")
            .addQueryParameter("from", fromUtc)
            .addQueryParameter("to", toUtc)
            .addQueryParameter("limit", limit.toString())
        if (!cursor.isNullOrBlank()) {
            urlBuilder.addQueryParameter("cursor", cursor)
        }
        return execute(Request.Builder().url(urlBuilder.build()).get().build())
    }

    suspend fun getAlerts(
        nodeId: String? = null,
        status: String? = null,
        limit: Int = 30,
        cursor: String? = null,
    ): AlertsPageResponse {
        val urlBuilder = "${sessionStorage.getBaseUrl()}/api/alerts".toHttpUrl()
            .newBuilder()
            .addQueryParameter("limit", limit.toString())
        if (!nodeId.isNullOrBlank()) {
            urlBuilder.addQueryParameter("node_id", nodeId)
        }
        if (!status.isNullOrBlank()) {
            urlBuilder.addQueryParameter("status", status)
        }
        if (!cursor.isNullOrBlank()) {
            urlBuilder.addQueryParameter("cursor", cursor)
        }
        return execute(Request.Builder().url(urlBuilder.build()).get().build())
    }

    suspend fun ackAlert(alertId: String): AlertDto {
        val url = "${sessionStorage.getBaseUrl()}/api/alerts".toHttpUrl()
            .newBuilder()
            .addPathSegment(alertId)
            .addPathSegment("ack")
            .build()
        val request = Request.Builder()
            .url(url)
            .patch("".toRequestBody(null))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun sendPingCommand(nodeId: String): CommandDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("commands")
            .build()
        val body = json.encodeToString(PingCommandRequest())
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute<CommandResponse>(request).command
    }

    suspend fun getCommandStatus(nodeId: String, commandId: String): CommandDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("commands")
            .addPathSegment(commandId)
            .build()
        return execute<CommandResponse>(Request.Builder().url(url).get().build()).command
    }

    suspend fun registerPushDevice(deviceId: String, fcmToken: String): PushDeviceStatusResponse {
        val body = json.encodeToString(PushDeviceRegisterRequest(deviceId = deviceId, token = fcmToken))
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/push/devices")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun unregisterPushDevice(deviceId: String): PushDeviceStatusResponse {
        val url = "${sessionStorage.getBaseUrl()}/api/push/devices".toHttpUrl()
            .newBuilder()
            .addPathSegment(deviceId)
            .build()
        val request = Request.Builder()
            .url(url)
            .delete("".toRequestBody(null))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun createNode(nodeId: String, name: String?, location: String?): NodeItemDto {
        val body = json.encodeToString(CreateNodeRequest(nodeId = nodeId, name = name, location = location))
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/nodes")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute<NodeItemResponse>(request).item
    }

    suspend fun updateNode(
        nodeId: String,
        name: String?,
        location: String?,
        isActive: Boolean?,
    ): NodeItemDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .build()
        val body = json.encodeToString(UpdateNodeRequest(name = name, location = location, isActive = isActive))
        val request = Request.Builder()
            .url(url)
            .patch(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute<NodeItemResponse>(request).item
    }

    suspend fun getUsers(): UsersListResponse {
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/users")
            .get()
            .build()
        return execute(request)
    }

    suspend fun createUser(username: String, password: String): UserDto {
        val body = json.encodeToString(CreateUserRequest(username = username, password = password))
        val request = Request.Builder()
            .url("${sessionStorage.getBaseUrl()}/api/users")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute<CreateUserResponse>(request).user
    }

    suspend fun grantNodePermission(userId: String, nodeId: String, permission: String): StatusOkResponse {
        val url = "${sessionStorage.getBaseUrl()}/api/users".toHttpUrl()
            .newBuilder()
            .addPathSegment(userId)
            .addPathSegment("nodes")
            .addPathSegment(nodeId)
            .addPathSegment("permission")
            .build()
        val body = json.encodeToString(GrantNodePermissionRequest(permission = permission))
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun revokeNodePermission(userId: String, nodeId: String): StatusOkResponse {
        val url = "${sessionStorage.getBaseUrl()}/api/users".toHttpUrl()
            .newBuilder()
            .addPathSegment(userId)
            .addPathSegment("nodes")
            .addPathSegment(nodeId)
            .addPathSegment("permission")
            .addPathSegment("revoke")
            .build()
        val request = Request.Builder()
            .url(url)
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun disableUser(userId: String): StatusOkResponse {
        val url = "${sessionStorage.getBaseUrl()}/api/users".toHttpUrl()
            .newBuilder()
            .addPathSegment(userId)
            .addPathSegment("disable")
            .build()
        val request = Request.Builder()
            .url(url)
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    suspend fun sendControlCommand(
        nodeId: String,
        mode: String,
        fan: Int? = null,
        buzzer: Int? = null,
    ): ControlCommandDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("control")
            .build()
        val body = json.encodeToString(ControlCommandRequest(mode = mode, fan = fan, buzzer = buzzer))
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute<ControlCommandResponse>(request).command
    }

    suspend fun getControlCommandStatus(nodeId: String, commandId: String): ControlCommandDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("control")
            .addPathSegment(commandId)
            .build()
        return execute<ControlCommandResponse>(Request.Builder().url(url).get().build()).command
    }

    suspend fun getNodeThresholds(nodeId: String): NodeThresholdsDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("thresholds")
            .build()
        return execute(Request.Builder().url(url).get().build())
    }

    suspend fun updateNodeThresholds(
        nodeId: String,
        humOn: Double,
        humOff: Double,
        tempAlarm: Double,
        gasAlarm: Int,
    ): NodeThresholdsDto {
        val url = "${sessionStorage.getBaseUrl()}/api/nodes".toHttpUrl()
            .newBuilder()
            .addPathSegment(nodeId)
            .addPathSegment("thresholds")
            .build()
        val body = json.encodeToString(
            UpdateThresholdsRequest(
                humOn = humOn,
                humOff = humOff,
                tempAlarm = tempAlarm,
                gasAlarm = gasAlarm,
            ),
        )
        val request = Request.Builder()
            .url(url)
            .put(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .build()
        return execute(request)
    }

    private suspend inline fun <reified T> execute(request: Request): T = withContext(Dispatchers.IO) {
        okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val parsedError = runCatching {
                    json.decodeFromString<ApiErrorResponse>(raw).error
                }.getOrDefault("http_${response.code}")
                throw ApiException(statusCode = response.code, errorCode = parsedError)
            }
            json.decodeFromString<T>(raw)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = false
        }
    }
}
