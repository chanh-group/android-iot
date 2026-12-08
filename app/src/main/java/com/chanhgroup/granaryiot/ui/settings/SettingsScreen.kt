package com.chanhgroup.granaryiot.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chanhgroup.granaryiot.core.push.PushRegistrationManager
import com.chanhgroup.granaryiot.core.push.PushRegistrationState
import com.chanhgroup.granaryiot.core.storage.StoredSession
import com.chanhgroup.granaryiot.ui.theme.GranaryAmber
import com.chanhgroup.granaryiot.ui.theme.GranaryGreen
import com.chanhgroup.granaryiot.ui.theme.GranaryRed
import com.chanhgroup.granaryiot.ui.theme.GranarySlate
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    session: StoredSession,
    deviceId: String,
    pushRegistrationManager: PushRegistrationManager,
    onOpenAdmin: () -> Unit,
    onLogout: suspend () -> Unit,
) {
    val pushState by pushRegistrationManager.state.collectAsState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Tài khoản & Cài đặt", fontWeight = FontWeight.Bold) })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Thông tin phiên đăng nhập",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Tài khoản: ${session.username ?: "-"}", style = MaterialTheme.typography.bodyMedium)
                    Text("Vai trò: ${session.role ?: "-"}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Server: ${session.baseUrl}",
                        style = MaterialTheme.typography.bodySmall,
                        color = GranarySlate,
                    )
                    Text(
                        text = "Device ID: $deviceId",
                        style = MaterialTheme.typography.labelSmall,
                        color = GranarySlate,
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Thông báo đẩy (FCM Push)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val (pushLabel, pushColor) = when (pushState) {
                        PushRegistrationState.REGISTERED -> "Đã đăng ký nhận cảnh báo nền" to GranaryGreen
                        PushRegistrationState.SERVER_PUSH_DISABLED -> "Backend chưa bật cấu hình FCM" to GranaryAmber
                        PushRegistrationState.FIREBASE_NOT_CONFIGURED -> "Chưa cấu hình google-services.json" to GranarySlate
                        PushRegistrationState.FAILED -> "Đăng ký FCM thất bại" to GranaryRed
                        PushRegistrationState.IDLE -> "Chưa đồng bộ" to GranarySlate
                    }
                    Text(
                        text = pushLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = pushColor,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                busy = true
                                pushRegistrationManager.syncCurrentToken()
                                busy = false
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null)
                        Text("  Đồng bộ lại Push FCM")
                    }
                }
            }

            if (session.role == "admin") {
                OutlinedButton(
                    onClick = onOpenAdmin,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                    Text("  Quản trị Kho & Tài khoản (Admin)")
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        onLogout()
                        busy = false
                    }
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = GranaryRed),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Text("  Đăng xuất")
            }
        }
    }
}
