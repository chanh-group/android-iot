package com.chanhgroup.granaryiot.core.network

import com.chanhgroup.granaryiot.FakeSessionStorage
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NativeAuthInterceptorTest {
    private lateinit var server: MockWebServer
    private lateinit var storage: FakeSessionStorage
    private var unauthorizedCalls = 0
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        storage = FakeSessionStorage(
            baseUrl = server.url("/").toString().trimEnd('/'),
            token = "test_opaque_bearer_token_43_chars_long_1234",
        )
        unauthorizedCalls = 0
        client = OkHttpClient.Builder()
            .addInterceptor(NativeAuthInterceptor(storage) { unauthorizedCalls++ })
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `strips origin and cookie and attaches bearer and json content type on mutations`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        val request = Request.Builder()
            .url(server.url("/api/alerts/a1/ack"))
            .header("Origin", "http://evil.example")
            .header("Cookie", "session=bad")
            .patch("".toRequestBody(null))
            .build()

        client.newCall(request).execute().close()
        val recorded = server.takeRequest()

        assertEquals("Bearer test_opaque_bearer_token_43_chars_long_1234", recorded.getHeader("Authorization"))
        assertNull(recorded.getHeader("Origin"))
        assertNull(recorded.getHeader("Cookie"))
        assertTrue(recorded.getHeader("Content-Type")?.startsWith("application/json") == true)
    }

    @Test
    fun `omits authorization on native login and clears auth on 401`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        val loginReq = Request.Builder()
            .url(server.url("/api/auth/native/login"))
            .post("{}".toRequestBody(null))
            .build()
        client.newCall(loginReq).execute().close()
        assertNull(server.takeRequest().getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(401).setBody("{\"error\":\"unauthorized\"}"))
        val meReq = Request.Builder().url(server.url("/api/auth/me")).get().build()
        client.newCall(meReq).execute().close()

        assertNull(storage.getToken())
        assertEquals(1, unauthorizedCalls)
    }
}
