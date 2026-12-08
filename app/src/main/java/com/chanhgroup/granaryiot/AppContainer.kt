package com.chanhgroup.granaryiot

import android.content.Context
import com.chanhgroup.granaryiot.core.network.NativeAuthInterceptor
import com.chanhgroup.granaryiot.core.network.OkHttpRealtimeClient
import com.chanhgroup.granaryiot.core.network.RealtimeEventSource
import com.chanhgroup.granaryiot.core.storage.EncryptedSessionStorage
import com.chanhgroup.granaryiot.core.storage.SessionStorage
import com.chanhgroup.granaryiot.data.remote.GranaryApiClient
import com.chanhgroup.granaryiot.data.repository.DefaultGranaryRepository
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    val sessionStorage: SessionStorage = EncryptedSessionStorage(context)

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .addInterceptor(
            NativeAuthInterceptor(
                sessionStorage = sessionStorage,
                onUnauthorized = { _sessionExpired.tryEmit(Unit) },
            ),
        )
        .build()

    private val apiClient = GranaryApiClient(
        okHttpClient = okHttpClient,
        sessionStorage = sessionStorage,
    )

    val repository: GranaryRepository = DefaultGranaryRepository(
        apiClient = apiClient,
        sessionStorage = sessionStorage,
    )

    val realtimeClient: RealtimeEventSource = OkHttpRealtimeClient(
        okHttpClient = okHttpClient,
        sessionStorage = sessionStorage,
        onSessionInvalidated = { _sessionExpired.tryEmit(Unit) },
    )
}
