package com.chanhgroup.granaryiot.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.data.model.UserDto
import com.chanhgroup.granaryiot.data.remote.ApiException
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val serverUrl: String = "",
    val recentServerUrls: List<String> = emptyList(),
    val username: String = "",
    val password: String = "",
    val checkingSession: Boolean = true,
    val loading: Boolean = false,
    val errorMessage: String? = null,
    val loggedInUser: UserDto? = null,
)

class LoginViewModel(
    private val repository: GranaryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LoginUiState(
            serverUrl = repository.currentBaseUrl(),
            recentServerUrls = repository.recentBaseUrls(),
        ),
    )
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        restoreExistingSession()
    }

    private fun restoreExistingSession() {
        if (!repository.hasSavedToken()) {
            _uiState.update { it.copy(checkingSession = false) }
            return
        }
        viewModelScope.launch {
            val user = repository.restoreSession()
            if (user != null && user.role != "user") {
                repository.logout()
                _uiState.update {
                    it.copy(
                        checkingSession = false,
                        errorMessage = "Tài khoản Admin quản trị trên web rbac-iot. Vui lòng đăng nhập bằng tài khoản User.",
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    checkingSession = false,
                    loggedInUser = user,
                )
            }
        }
    }

    fun onServerUrlChange(value: String) {
        _uiState.update { it.copy(serverUrl = value, errorMessage = null) }
    }

    fun onUsernameChange(value: String) {
        _uiState.update { it.copy(username = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun login() {
        val state = _uiState.value
        val username = state.username.trim()
        val password = state.password
        val baseUrl = state.serverUrl.trim()

        if (username.isEmpty() || password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Vui lòng nhập đầy đủ tài khoản và mật khẩu.") }
            return
        }
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            _uiState.update { it.copy(errorMessage = "Server URL phải bắt đầu bằng http:// hoặc https://") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, errorMessage = null) }
            runCatching { repository.login(baseUrl, username, password) }
                .onSuccess { user ->
                    if (user.role != "user") {
                        repository.logout()
                        _uiState.update {
                            it.copy(
                                loading = false,
                                password = "",
                                errorMessage = "Tài khoản Admin quản trị trên web rbac-iot. Vui lòng đăng nhập bằng tài khoản User được cấp quyền kho.",
                            )
                        }
                        return@onSuccess
                    }
                    _uiState.update {
                        it.copy(
                            loading = false,
                            password = "",
                            recentServerUrls = repository.recentBaseUrls(),
                            loggedInUser = user,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(loading = false, errorMessage = mapLoginError(error))
                    }
                }
        }
    }

    private fun mapLoginError(error: Throwable): String = when (error) {
        is ApiException -> when (error.statusCode) {
            401 -> "Sai tên đăng nhập hoặc mật khẩu."
            403 -> "Tài khoản không có quyền truy cập ứng dụng."
            503 -> "Dịch vụ đăng nhập tạm thời không khả dụng."
            else -> "Đăng nhập thất bại (HTTP ${error.statusCode})."
        }
        else -> "Không kết nối được tới máy chủ. Kiểm tra Server URL hoặc mạng."
    }
}
