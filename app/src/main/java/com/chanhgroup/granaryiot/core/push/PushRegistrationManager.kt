package com.chanhgroup.granaryiot.core.push

import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.remote.ApiException
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PushRegistrationState {
    IDLE,
    REGISTERED,
    SERVER_PUSH_DISABLED,
    FIREBASE_NOT_CONFIGURED,
    FAILED,
}

interface FcmTokenProvider {
    suspend fun fetchToken(): String?
}

class PushRegistrationManager(
    private val repository: GranaryRepository,
    private val sessionStorage: SessionStorage,
    private val tokenProvider: FcmTokenProvider,
) {
    private val _state = MutableStateFlow(PushRegistrationState.IDLE)
    val state: StateFlow<PushRegistrationState> = _state.asStateFlow()

    suspend fun syncCurrentToken() {
        if (!repository.hasSavedToken()) {
            _state.value = PushRegistrationState.IDLE
            return
        }
        val token = runCatching { tokenProvider.fetchToken() }.getOrNull()
        if (token.isNullOrBlank()) {
            _state.value = PushRegistrationState.FIREBASE_NOT_CONFIGURED
            return
        }
        registerWithToken(token)
    }

    suspend fun registerWithToken(fcmToken: String) {
        if (!repository.hasSavedToken() || fcmToken.isBlank()) return
        val deviceId = sessionStorage.getOrCreateDeviceId()
        runCatching {
            repository.registerPushDevice(deviceId = deviceId, fcmToken = fcmToken)
        }.onSuccess {
            _state.value = PushRegistrationState.REGISTERED
        }.onFailure { err ->
            _state.value = if (err is ApiException && err.statusCode == 404) {
                PushRegistrationState.SERVER_PUSH_DISABLED
            } else {
                PushRegistrationState.FAILED
            }
        }
    }

    suspend fun unregisterBeforeLogout() {
        if (repository.hasSavedToken()) {
            val deviceId = sessionStorage.getOrCreateDeviceId()
            runCatching { repository.unregisterPushDevice(deviceId) }
        }
        _state.value = PushRegistrationState.IDLE
    }
}
