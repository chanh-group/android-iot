package com.chanhgroup.granaryiot.core.network

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Enforces backend-iot's native Bearer contract:
 * - Attaches Authorization: Bearer <token> (except on /api/auth/native/login)
 * - Strips Origin and Cookie headers (mixed credentials are rejected with 403)
 * - Ensures Content-Type: application/json on every HTTP mutation
 * - Notifies session expiration when a protected endpoint responds with 401
 */
class NativeAuthInterceptor(
    private val sessionStorage: SessionStorage,
    private val onUnauthorized: () -> Unit,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        val isLoginRequest = path.endsWith("/api/auth/native/login")

        val builder = original.newBuilder()
            .removeHeader("Origin")
            .removeHeader("Cookie")

        if (!isLoginRequest) {
            val token = sessionStorage.getToken()
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
        } else {
            builder.removeHeader("Authorization")
        }

        if (original.method.uppercase() in MUTATION_METHODS && original.header("Content-Type") == null) {
            builder.header("Content-Type", "application/json")
        }

        val response = chain.proceed(builder.build())
        if (response.code == 401 && !isLoginRequest) {
            sessionStorage.clearAuth()
            onUnauthorized()
        }
        return response
    }

    companion object {
        private val MUTATION_METHODS = setOf("POST", "PATCH", "PUT", "DELETE")
    }
}
