package com.chanhgroup.granaryiot

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.core.storage.StoredSession

class FakeSessionStorage(
    private var baseUrl: String = "http://localhost:3000",
    private var token: String? = null,
    private var userId: String? = null,
    private var username: String? = null,
    private var role: String? = null,
    private var deviceId: String = "test-device-uuid-1",
) : SessionStorage {
    override fun getBaseUrl(): String = baseUrl
    override fun setBaseUrl(url: String) {
        baseUrl = url.trim().trimEnd('/')
    }

    override fun getToken(): String? = token
    override fun getOrCreateDeviceId(): String = deviceId
    override fun getSession(): StoredSession = StoredSession(baseUrl, token, userId, username, role)
    override fun saveAuth(token: String, userId: String, username: String, role: String) {
        this.token = token
        this.userId = userId
        this.username = username
        this.role = role
    }

    override fun clearAuth() {
        token = null
        userId = null
        username = null
        role = null
    }
}
