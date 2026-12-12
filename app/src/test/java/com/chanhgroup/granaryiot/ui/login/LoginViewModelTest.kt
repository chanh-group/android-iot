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
    fun `validates inputs and maps 401 and 429 login failures`() = runTest {
        var nextStatus = 401
        val repo = object : FakeGranaryRepository() {
            override fun hasSavedToken() = false
            override suspend fun login(baseUrl: String, username: String, password: String): UserDto {
                throw ApiException(nextStatus, if (nextStatus == 429) "too_many_attempts" else "invalid_credentials")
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

        nextStatus = 429
        vm.login()
        advanceUntilIdle()
        assertEquals("Thử đăng nhập sai quá nhiều lần. Vui lòng đợi 15 phút.", vm.uiState.value.errorMessage)
    }

    @Test
    fun `restores existing session on init`() = runTest {
        val repo = object : FakeGranaryRepository() {
            override fun hasSavedToken() = true
            override suspend fun restoreSession() = UserDto("u1", "admin", "admin")
        }
        val vm = LoginViewModel(repo)
        advanceUntilIdle()
        assertEquals("admin", vm.uiState.value.loggedInUser?.username)
    }
}
