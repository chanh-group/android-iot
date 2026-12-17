package com.chanhgroup.granaryiot.ui.login

import com.chanhgroup.granaryiot.FakeGranaryRepository
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.remote.ApiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `validates inputs, maps 401 failure, and rejects admin role on mobile`() = runTest {
        var throwUnauthorized = true
        val repo = object : FakeGranaryRepository() {
            override fun hasSavedToken() = false
            override suspend fun login(baseUrl: String, username: String, password: String): UserDto {
                if (throwUnauthorized) {
                    throw ApiException(401, "INVALID_CREDENTIALS")
                }
                return UserDto("a1", username, "admin")
            }
        }
        val vm = LoginViewModel(repo)
        advanceUntilIdle()
        assertNull(vm.uiState.value.loggedInUser)

        vm.login()
        assertNotNull(vm.uiState.value.errorMessage)

        vm.onServerUrlChange("ftp://bad-url")
        vm.onUsernameChange("operator")
        vm.onPasswordChange("secret123")
        vm.login()
        assertEquals("Server URL phải bắt đầu bằng http:// hoặc https://", vm.uiState.value.errorMessage)

        vm.onServerUrlChange("http://10.0.2.2:3000")
        vm.login()
        advanceUntilIdle()
        assertEquals("Sai tên đăng nhập hoặc mật khẩu.", vm.uiState.value.errorMessage)

        throwUnauthorized = false
        vm.onUsernameChange("admin")
        vm.onPasswordChange("admin123")
        vm.login()
        advanceUntilIdle()
        assertNull(vm.uiState.value.loggedInUser)
        assertTrue(vm.uiState.value.errorMessage?.contains("rbac-iot") == true)
    }

    @Test
    fun `restores existing user session on init`() = runTest {
        val repo = object : FakeGranaryRepository() {
            override fun hasSavedToken() = true
            override suspend fun restoreSession() = UserDto("u1", "operator", "user")
        }
        val vm = LoginViewModel(repo)
        advanceUntilIdle()
        assertEquals("operator", vm.uiState.value.loggedInUser?.username)
    }
}
