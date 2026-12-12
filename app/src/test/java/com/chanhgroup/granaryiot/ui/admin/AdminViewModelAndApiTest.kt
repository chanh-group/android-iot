package com.chanhgroup.granaryiot.ui.admin

import com.chanhgroup.granaryiot.FakeGranaryRepository
import com.chanhgroup.granaryiot.FakeSessionStorage
import com.chanhgroup.granaryiot.core.network.NativeAuthInterceptor
import com.chanhgroup.granaryiot.data.remote.ApiException
import com.chanhgroup.granaryiot.data.remote.GranaryApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModelAndApiTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var apiClient: GranaryApiClient

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        val storage = FakeSessionStorage(baseUrl = baseUrl, token = "admin_tok_43")
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(NativeAuthInterceptor(storage) {})
            .build()
        apiClient = GranaryApiClient(okHttp, storage)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        server.shutdown()
    }

    @Test
    fun `calls admin node and user endpoints with bearer auth and json`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """{"item":{"nodeId":"kho_A_03","name":"Kho 3","location":"Tang 2","isActive":true,"lastSeenAt":null}}""",
            ),
        )
        val createdNode = apiClient.createNode("kho_A_03", "Kho 3", "Tang 2")
        assertEquals("kho_A_03", createdNode.nodeId)
        server.takeRequest()

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"items":[{"id":"u1","username":"operator","isActive":true,"createdAt":"2026-12-08T10:00:00.000Z","permissions":[{"nodeId":"kho_A_01","permission":"write"}]}]}""",
            ),
        )
        val users = apiClient.getUsers().items
        assertEquals(1, users.size)
        assertEquals("write", users[0].permissions[0].permission)
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok"}"""))
        val grantRes = apiClient.grantNodePermission("u1", "kho_A_03", "read")
        assertEquals("ok", grantRes.status)
        val grantReq = server.takeRequest()
        assertEquals("/api/users/u1/nodes/kho_A_03/permission", grantReq.path)
        assertTrue(grantReq.body.readUtf8().contains(""""permission":"read""""))
    }

    @Test
    fun `admin viewmodel handles 404 users endpoint and still creates users locally`() = runTest {
        val repo = object : FakeGranaryRepository() {
            override suspend fun fetchUsers() = throw ApiException(404, "not_found")
        }
        val vm = AdminViewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.usersEndpointUnavailable)

        vm.createUser("staff1", "StrongPass#2026")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.users.size)
        assertEquals("staff1", vm.uiState.value.users.first().username)
    }

    @Test
    fun `maps 409 conflict when creating duplicate node and tests update, revoke, disable APIs`() = runTest {
        val repo = object : FakeGranaryRepository() {
            override suspend fun createNode(nodeId: String, name: String?, location: String?) =
                throw ApiException(409, "conflict")
        }
        val vm = AdminViewModel(repo)
        advanceUntilIdle()
        vm.createNode("kho_A_01", "Kho 1", "Tang 1")
        advanceUntilIdle()
        assertEquals("Mã kho kho_A_01 đã tồn tại.", vm.uiState.value.snackbarMessage)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"item":{"nodeId":"kho_A_01","name":"Kho 1 Updated","location":"Tang 1","isActive":false,"lastSeenAt":null}}""",
            ),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok"}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok"}"""))

        val updated = apiClient.updateNode("kho_A_01", "Kho 1 Updated", "Tang 1", false)
        assertEquals(false, updated.isActive)
        assertEquals("ok", apiClient.revokeNodePermission("u1", "kho_A_01").status)
        assertEquals("ok", apiClient.disableUser("u1").status)
    }
}
