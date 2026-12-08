package com.chanhgroup.granaryiot.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.data.model.AppUserSummaryDto
import com.chanhgroup.granaryiot.data.model.NodeSummaryDto
import com.chanhgroup.granaryiot.ui.theme.GranaryAmber
import com.chanhgroup.granaryiot.ui.theme.GranaryGreen
import com.chanhgroup.granaryiot.ui.theme.GranaryRed
import com.chanhgroup.granaryiot.ui.theme.GranarySlate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    viewModel: AdminViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateNodeDialog by remember { mutableStateOf(false) }
    var showCreateUserDialog by remember { mutableStateOf(false) }
    var grantTargetUser by remember { mutableStateOf<AppUserSummaryDto?>(null) }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Quản trị Hệ thống", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == 0) showCreateNodeDialog = true else showCreateUserDialog = true
                },
            ) {
                Icon(Icons.Default.Add, contentDescription = "Thêm mới")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Kho (${state.nodes.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Tài khoản (${state.users.size})") })
            }

            if (state.loading && state.nodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@Column
            }

            if (selectedTab == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.nodes, key = { it.nodeId }) { node ->
                        AdminNodeCard(
                            node = node,
                            busy = state.submitting,
                            onToggleActive = {
                                viewModel.updateNode(node.nodeId, null, null, !node.isActive)
                            },
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.usersEndpointUnavailable) {
                        item {
                            Text(
                                text = "Server hiện tại chưa bật API GET /api/users (chờ merge PR backend). Bạn vẫn có thể bấm + để tạo tài khoản mới.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GranaryAmber,
                            )
                        }
                    }
                    items(state.users, key = { it.id }) { user ->
                        AdminUserCard(
                            user = user,
                            busy = state.submitting,
                            onGrantClick = { grantTargetUser = user },
                            onRevoke = { nodeId -> viewModel.revokePermission(user.id, nodeId) },
                            onDisable = { viewModel.disableUser(user.id) },
                        )
                    }
                }
            }
        }
    }

    if (showCreateNodeDialog) {
        CreateNodeDialog(
            onDismiss = { showCreateNodeDialog = false },
            onConfirm = { nodeId, name, location ->
                showCreateNodeDialog = false
                viewModel.createNode(nodeId, name, location)
            },
        )
    }

    if (showCreateUserDialog) {
        CreateUserDialog(
            onDismiss = { showCreateUserDialog = false },
            onConfirm = { username, password ->
                showCreateUserDialog = false
                viewModel.createUser(username, password)
            },
        )
    }

    grantTargetUser?.let { target ->
        GrantPermissionDialog(
            username = target.username,
            nodes = state.nodes,
            onDismiss = { grantTargetUser = null },
            onConfirm = { nodeId, perm ->
                grantTargetUser = null
                viewModel.grantPermission(target.id, nodeId, perm)
            },
        )
    }
}

@Composable
private fun AdminNodeCard(
    node: NodeSummaryDto,
    busy: Boolean,
    onToggleActive: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(node.name ?: node.nodeId, fontWeight = FontWeight.Bold)
                Text(
                    text = listOfNotNull(node.nodeId, node.location).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = GranarySlate,
                )
                Text(
                    text = if (node.isActive) "Đang hoạt động" else "Đã tạm ngưng",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (node.isActive) GranaryGreen else GranaryRed,
                )
            }
            OutlinedButton(onClick = onToggleActive, enabled = !busy) {
                Text(if (node.isActive) "Tạm ngưng" else "Kích hoạt")
            }
        }
    }
}

@Composable
private fun AdminUserCard(
    user: AppUserSummaryDto,
    busy: Boolean,
    onGrantClick: () -> Unit,
    onRevoke: (String) -> Unit,
    onDisable: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(user.username, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = if (user.isActive) "Hoạt động" else "Đã khóa",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (user.isActive) GranaryGreen else GranaryRed,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (user.permissions.isEmpty()) {
                Text("Chưa được gán quyền kho nào.", style = MaterialTheme.typography.bodySmall, color = GranarySlate)
            } else {
                user.permissions.forEach { grant ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("• ${grant.nodeId}: ${grant.permission}", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { onRevoke(grant.nodeId) }, enabled = !busy) {
                            Text("Thu hồi", color = GranaryRed)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onGrantClick, enabled = !busy && user.isActive, modifier = Modifier.weight(1f)) {
                    Text("Cấp quyền kho")
                }
                if (user.isActive) {
                    OutlinedButton(onClick = onDisable, enabled = !busy) {
                        Text("Khóa", color = GranaryRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateNodeDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
) {
    var nodeId by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm kho mới") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = nodeId, onValueChange = { nodeId = it }, label = { Text("Mã kho (VD: kho_A_03)") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên hiển thị") }, singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Vị trí") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(nodeId, name, location) }) { Text("Tạo") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
    )
}

@Composable
private fun CreateUserDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo tài khoản con") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Tên đăng nhập") }, singleLine = true)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Mật khẩu (>= 8 ký tự)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
            }
        },
        confirmButton = { Button(onClick = { onConfirm(username, password) }) { Text("Tạo") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
    )
}

@Composable
private fun GrantPermissionDialog(
    username: String,
    nodes: List<NodeSummaryDto>,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var selectedNodeId by remember { mutableStateOf(nodes.firstOrNull()?.nodeId.orEmpty()) }
    var permission by remember { mutableStateOf("read") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cấp quyền cho $username") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = selectedNodeId,
                    onValueChange = { selectedNodeId = it },
                    label = { Text("Mã kho (nodeId)") },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = permission == "read", onClick = { permission = "read" }, label = { Text("read (Chỉ xem)") })
                    FilterChip(selected = permission == "write", onClick = { permission = "write" }, label = { Text("write (Xem + ACK + Ping)") })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (selectedNodeId.isNotBlank()) onConfirm(selectedNodeId.trim(), permission) },
                enabled = selectedNodeId.isNotBlank(),
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
    )
}
