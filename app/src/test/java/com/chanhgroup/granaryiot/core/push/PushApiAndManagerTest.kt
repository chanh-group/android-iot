package com.chanhgroup.granaryiot.core.push

import com.chanhgroup.granaryiot.FakeSessionStorage
import com.chanhgroup.granaryiot.core.network.NativeAuthInterceptor
import com.chanhgroup.granaryiot.data.remote.GranaryApiClient
import com.chanhgroup.granaryiot.data.repository.DefaultGranaryRepository
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PushApiAndManagerTest {
    private lateinit var server: MockWebServer
    private lateinit var storage: FakeSessionStorage
    private lateinit var repository: DefaultGranaryRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        storage = FakeSessionStorage(baseUrl = baseUrl, token = "tok_push_43", deviceId = "dev-uuid-1")
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(NativeAuthInterceptor(storage) {})
            .build()
        repository = DefaultGranaryRepository(GranaryApiClient(okHttp, storage), storage)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `registers and unregisters push device using bearer auth without origin or cookie`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"registered"}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"unregistered"}"""))

        val manager = PushRegistrationManager(
            repository = repository,
            sessionStorage = storage,
            tokenProvider = object : FcmTokenProvider {
                override suspend fun fetchToken(): String = "fcm-token-sample"
            },
        )

        manager.syncCurrentToken()
        assertEquals(PushRegistrationState.REGISTERED, manager.state.value)

        val regReq = server.takeRequest()
        assertEquals("POST", regReq.method)
        assertEquals("/api/push/devices", regReq.path)
        assertEquals("Bearer tok_push_43", regReq.getHeader("Authorization"))
        assertNull(regReq.getHeader("Origin"))
        assertNull(regReq.getHeader("Cookie"))
        assertTrue(regReq.body.readUtf8().contains(""""device_id":"dev-uuid-1""""))

        manager.unregisterBeforeLogout()
        assertEquals(PushRegistrationState.IDLE, manager.state.value)

        val delReq = server.takeRequest()
        assertEquals("DELETE", delReq.method)
        assertEquals("/api/push/devices/dev-uuid-1", delReq.path)
        assertTrue(delReq.getHeader("Content-Type")?.startsWith("application/json") == true)
    }

    @Test
    fun `handles 404 when server push is disabled and missing firebase config gracefully`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"not_found"}"""))
        val managerDisabledServer = PushRegistrationManager(
            repository = repository,
            sessionStorage = storage,
            tokenProvider = object : FcmTokenProvider {
                override suspend fun fetchToken(): String = "fcm-token-sample"
            },
        )
        managerDisabledServer.syncCurrentToken()
        assertEquals(PushRegistrationState.SERVER_PUSH_DISABLED, managerDisabledServer.state.value)

        val managerNoFirebase = PushRegistrationManager(
            repository = repository,
            sessionStorage = storage,
            tokenProvider = object : FcmTokenProvider {
                override suspend fun fetchToken(): String? = null
            },
        )
        managerNoFirebase.syncCurrentToken()
        assertEquals(PushRegistrationState.FIREBASE_NOT_CONFIGURED, managerNoFirebase.state.value)
    }
}
