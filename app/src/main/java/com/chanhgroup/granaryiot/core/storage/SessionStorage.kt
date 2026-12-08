package com.chanhgroup.granaryiot.core.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.chanhgroup.granaryiot.BuildConfig
import java.util.UUID

data class StoredSession(
    val baseUrl: String,
    val token: String?,
    val userId: String?,
    val username: String?,
    val role: String?,
)

interface SessionStorage {
    fun getBaseUrl(): String
    fun setBaseUrl(url: String)
    fun getToken(): String?
    fun getOrCreateDeviceId(): String
    fun getSession(): StoredSession
    fun saveAuth(token: String, userId: String, username: String, role: String)
    fun clearAuth()
}

class EncryptedSessionStorage(context: Context) : SessionStorage {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override fun getBaseUrl(): String =
        normalizeBaseUrl(prefs.getString(KEY_BASE_URL, BuildConfig.DEFAULT_BASE_URL))

    override fun setBaseUrl(url: String) {
        prefs.edit().putString(KEY_BASE_URL, normalizeBaseUrl(url)).apply()
    }

    override fun getToken(): String? = prefs.getString(KEY_TOKEN, null)

    @Synchronized
    override fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    override fun getSession(): StoredSession = StoredSession(
        baseUrl = getBaseUrl(),
        token = getToken(),
        userId = prefs.getString(KEY_USER_ID, null),
        username = prefs.getString(KEY_USERNAME, null),
        role = prefs.getString(KEY_ROLE, null),
    )

    override fun saveAuth(token: String, userId: String, username: String, role: String) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_USER_ID, userId)
            .putString(KEY_USERNAME, username)
            .putString(KEY_ROLE, role)
            .apply()
    }

    override fun clearAuth() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_USERNAME)
            .remove(KEY_ROLE)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "granary_secure_session"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_TOKEN = "bearer_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        private const val KEY_ROLE = "user_role"
        private const val KEY_DEVICE_ID = "push_device_id"

        fun normalizeBaseUrl(raw: String?): String {
            val trimmed = raw?.trim()?.trimEnd('/').orEmpty()
            return trimmed.ifEmpty { BuildConfig.DEFAULT_BASE_URL }
        }
    }
}
