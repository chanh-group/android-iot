package com.chanhgroup.granaryiot.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chanhgroup.granaryiot.data.model.AppUserSummaryDto
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.data.remote.ApiException
import com.chanhgroup.granaryiot.data.repository.GranaryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminUiState(
    val loading: Boolean = true,
    val submitting: Boolean = false,
    val nodes: List<NodeSummaryDto> = emptyList(),
    val users: List<AppUserSummaryDto> = emptyList(),
    val usersEndpointUnavailable: Boolean = false,
    val snackbarMessage: String? = null,
)

class AdminViewModel(
    private val repository: GranaryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        loadAll()
    }

    fun refresh() {
        loadAll()
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true) }
            val nodesResult = runCatching { repository.fetchNodes() }
            val usersResult = runCatching { repository.fetchUsers() }
            val usersErr = usersResult.exceptionOrNull()
            val usersMissing = usersErr is ApiException && usersErr.statusCode == 404

            _uiState.update { state ->
                state.copy(
                    loading = false,
                    nodes = nodesResult.getOrElse { state.nodes },
                    users = usersResult.getOrElse { state.users },
                    usersEndpointUnavailable = usersMissing,
                    snackbarMessage = when {
                        nodesResult.isFailure -> "Không tải được danh sách kho."
                        usersResult.isFailure && !usersMissing -> "Không tải được danh sách tài khoản."
                        else -> state.snackbarMessage
                    },
                )
            }
        }
    }

    fun createNode(nodeId: String, name: String, location: String) {
        val cleanId = nodeId.trim()
        if (cleanId.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Mã kho (nodeId) không được để trống.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true) }
            runCatching {
                repository.createNode(
                    nodeId = cleanId,
                    name = name.trim().takeIf { it.isNotEmpty() },
                    location = location.trim().takeIf { it.isNotEmpty() },
                )
            }.onSuccess {
                _uiState.update { it.copy(submitting = false, snackbarMessage = "Đã tạo kho $cleanId.") }
                loadAll()
            }.onFailure { err ->
                val msg = if (err is ApiException && err.statusCode == 409) {
                    "Mã kho $cleanId đã tồn tại."
                } else {
                    "Tạo kho thất bại."
                }
                _uiState.update { it.copy(submitting = false, snackbarMessage = msg) }
            }
        }
    }

    fun updateNode(nodeId: String, name: String?, location: String?, isActive: Boolean?) {
        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true) }
            runCatching {
                repository.updateNode(
                    nodeId = nodeId,
                    name = name?.trim()?.takeIf { it.isNotEmpty() },
                    location = location?.trim()?.takeIf { it.isNotEmpty() },
                    isActive = isActive,
                )
            }.onSuccess {
                _uiState.update { it.copy(submitting = false, snackbarMessage = "Đã cập nhật kho $nodeId.") }
                loadAll()
            }.onFailure {
                _uiState.update { it.copy(submitting = false, snackbarMessage = "Cập nhật kho thất bại.") }
            }
        }
    }

    fun createUser(username: String, password: String) {
        val cleanUser = username.trim()
        if (cleanUser.length < 3 || password.length < 8) {
            _uiState.update {
                it.copy(snackbarMessage = "Tên đăng nhập (>=3) hoặc mật khẩu (>=8 ký tự) chưa hợp lệ.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true) }
            runCatching { repository.createUser(cleanUser, password) }
                .onSuccess { created ->
                    _uiState.update { state ->
                        val fallbackUser = AppUserSummaryDto(
                            id = created.id,
                            username = created.username,
                            isActive = true,
                            createdAt = "",
                            permissions = emptyList(),
                        )
                        val updatedUsers = if (state.users.any { it.id == created.id }) {
                            state.users
                        } else {
                            state.users + fallbackUser
                        }
                        state.copy(
                            submitting = false,
                            users = updatedUsers,
                            snackbarMessage = "Đã tạo tài khoản ${created.username}.",
                        )
                    }
                    if (!_uiState.value.usersEndpointUnavailable) {
                        loadAll()
                    }
                }
                .onFailure { err ->
                    val msg = if (err is ApiException && err.statusCode == 409) {
                        "Tên đăng nhập đã tồn tại."
                    } else {
                        "Tạo tài khoản thất bại."
                    }
                    _uiState.update { it.copy(submitting = false, snackbarMessage = msg) }
                }
        }
    }

    fun grantPermission(userId: String, nodeId: String, permission: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true) }
            runCatching { repository.grantNodePermission(userId, nodeId, permission) }
                .onSuccess {
                    _uiState.update {
                        it.copy(submitting = false, snackbarMessage = "Đã cấp quyền $permission trên $nodeId.")
                    }
                    loadAll()
                }
                .onFailure {
                    _uiState.update { it.copy(submitting = false, snackbarMessage = "Cấp quyền thất bại.") }
                }
        }
    }

    fun revokePermission(userId: String, nodeId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true) }
            runCatching { repository.revokeNodePermission(userId, nodeId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(submitting = false, snackbarMessage = "Đã thu hồi quyền trên $nodeId.")
                    }
                    loadAll()
                }
                .onFailure {
                    _uiState.update { it.copy(submitting = false, snackbarMessage = "Thu hồi quyền thất bại.") }
                }
        }
    }

    fun disableUser(userId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true) }
            runCatching { repository.disableUser(userId) }
                .onSuccess {
                    _uiState.update { it.copy(submitting = false, snackbarMessage = "Đã vô hiệu hóa tài khoản.") }
                    loadAll()
                }
                .onFailure {
                    _uiState.update { it.copy(submitting = false, snackbarMessage = "Vô hiệu hóa thất bại.") }
                }
        }
    }
}
