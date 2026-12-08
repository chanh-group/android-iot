package com.chanhgroup.granaryiot.data.remote

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.model.ApiErrorResponse
import com.chanhgroup.granaryiot.data.model.MeResponse
import com.chanhgroup.granaryiot.data.model.NativeLoginRequest
import com.chanhgroup.granaryiot.data.model.NativeLoginResponse
import com.chanhgroup.granaryiot.data.model.NodesListResponse
import com.chanhgroup.granaryiot.data.model.StatusOkResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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
