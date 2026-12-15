package com.chanhgroup.granaryiot

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chanhgroup.granaryiot.core.push.AlertNotificationHelper
import com.chanhgroup.granaryiot.ui.admin.AdminScreen
import com.chanhgroup.granaryiot.ui.admin.AdminViewModel
import com.chanhgroup.granaryiot.ui.alerts.AlertsScreen
import com.chanhgroup.granaryiot.ui.alerts.AlertsViewModel
import com.chanhgroup.granaryiot.ui.login.LoginScreen
import com.chanhgroup.granaryiot.ui.login.LoginViewModel
import com.chanhgroup.granaryiot.ui.nodedetail.NodeDetailScreen
import com.chanhgroup.granaryiot.ui.nodedetail.NodeDetailViewModel
import com.chanhgroup.granaryiot.ui.nodes.NodesScreen
import com.chanhgroup.granaryiot.ui.nodes.NodesViewModel
import com.chanhgroup.granaryiot.ui.settings.SettingsScreen
import com.chanhgroup.granaryiot.ui.theme.GranaryIoTTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingAlertDeepLink = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (hasAlertDeepLink(intent)) {
            pendingAlertDeepLink.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = AppContainer.getInstance(applicationContext)
        if (hasAlertDeepLink(intent)) {
            pendingAlertDeepLink.value = true
        }

        setContent {
            GranaryIoTTheme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val isAlertsRoute = currentRoute?.startsWith("alerts") == true
                val showBottomBar =
                    currentRoute == "nodes" || isAlertsRoute || currentRoute == "settings"
                val lifecycleOwner = LocalLifecycleOwner.current
                val appScope = rememberCoroutineScope()
                var requestedNotificationPermission by remember { mutableStateOf(false) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { }

                val performLogout: suspend () -> Unit = {
                    container.pushRegistrationManager.unregisterBeforeLogout()
                    container.realtimeClient.disconnect()
                    container.repository.logout()
                    navController.navigate("login") {
                        popUpTo(0) { inclusive = true }
                    }
                }

                DisposableEffect(lifecycleOwner, currentRoute) {
                    val observer = LifecycleEventObserver { _, event ->
                        val authenticated = currentRoute != null && currentRoute != "login"
                        when (event) {
                            Lifecycle.Event.ON_START -> {
                                if (authenticated && container.repository.hasSavedToken()) {
                                    container.realtimeClient.connect()
                                }
                            }
                            Lifecycle.Event.ON_STOP -> {
                                container.realtimeClient.disconnect()
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(Unit) {
                    container.sessionExpired.collect {
                        container.realtimeClient.disconnect()
                        navController.navigate("login") {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }

                LaunchedEffect(pendingAlertDeepLink.value, currentRoute) {
                    if (pendingAlertDeepLink.value && currentRoute != null && currentRoute != "login") {
                        pendingAlertDeepLink.value = false
                        navController.navigate("alerts") {
                            popUpTo("nodes") { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                }

                Scaffold(
                    bottomBar = {
                        if (showBottomBar) {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = currentRoute == "nodes",
                                    onClick = {
                                        if (currentRoute != "nodes") {
                                            navController.navigate("nodes") {
                                                popUpTo("nodes") { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    icon = { Icon(Icons.Default.Sensors, contentDescription = null) },
                                    label = { Text("Kho") },
                                )
                                NavigationBarItem(
                                    selected = isAlertsRoute,
                                    onClick = {
                                        if (!isAlertsRoute) {
                                            navController.navigate("alerts") {
                                                popUpTo("nodes") { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    icon = { Icon(Icons.Default.Warning, contentDescription = null) },
                                    label = { Text("Cảnh báo") },
                                )
                                NavigationBarItem(
                                    selected = currentRoute == "settings",
                                    onClick = {
                                        if (currentRoute != "settings") {
                                            navController.navigate("settings") {
                                                popUpTo("nodes") { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    label = { Text("Cài đặt") },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        NavHost(navController = navController, startDestination = "login") {
                            composable("login") {
                                val loginViewModel = remember { LoginViewModel(container.repository) }
                                LoginScreen(
                                    viewModel = loginViewModel,
                                    onLoginSuccess = {
                                        appScope.launch {
                                            container.pushRegistrationManager.syncCurrentToken()
                                        }
                                        if (!requestedNotificationPermission &&
                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(
                                                this@MainActivity,
                                                Manifest.permission.POST_NOTIFICATIONS,
                                            ) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            requestedNotificationPermission = true
                                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        val nextRoute = if (pendingAlertDeepLink.value) {
                                            pendingAlertDeepLink.value = false
                                            "alerts"
                                        } else {
                                            "nodes"
                                        }
                                        navController.navigate(nextRoute) {
                                            popUpTo("login") { inclusive = true }
                                        }
                                    },
                                )
                            }
                            composable("nodes") {
                                val session = container.sessionStorage.getSession()
                                val nodesViewModel = remember {
                                    NodesViewModel(
                                        repository = container.repository,
                                        realtimeClient = container.realtimeClient,
                                    )
                                }
                                NodesScreen(
                                    username = session.username ?: "user",
                                    viewModel = nodesViewModel,
                                    onNodeClick = { nodeId ->
                                        navController.navigate("node_detail/${Uri.encode(nodeId)}")
                                    },
                                    onOpenAlerts = {
                                        navController.navigate("alerts") {
                                            popUpTo("nodes") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    },
                                    onLoggedOut = {
                                        appScope.launch { performLogout() }
                                    },
                                )
                            }
                            composable(
                                route = "alerts?nodeId={nodeId}",
                                arguments = listOf(
                                    navArgument("nodeId") {
                                        type = NavType.StringType
                                        nullable = true
                                        defaultValue = null
                                    },
                                ),
                            ) { entry ->
                                val rawNodeId = entry.arguments?.getString("nodeId")
                                val initialNodeId = rawNodeId?.let(Uri::decode)
                                val alertsViewModel = remember(initialNodeId) {
                                    AlertsViewModel(
                                        repository = container.repository,
                                        realtimeClient = container.realtimeClient,
                                        initialNodeId = initialNodeId,
                                    )
                                }
                                AlertsScreen(viewModel = alertsViewModel)
                            }
                            composable("settings") {
                                SettingsScreen(
                                    session = container.sessionStorage.getSession(),
                                    deviceId = container.sessionStorage.getOrCreateDeviceId(),
                                    pushRegistrationManager = container.pushRegistrationManager,
                                    onOpenAdmin = {
                                        navController.navigate("admin")
                                    },
                                    onLogout = performLogout,
                                )
                            }
                            composable("admin") {
                                val adminViewModel = remember {
                                    AdminViewModel(repository = container.repository)
                                }
                                AdminScreen(
                                    viewModel = adminViewModel,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable(
                                route = "node_detail/{nodeId}",
                                arguments = listOf(navArgument("nodeId") { type = NavType.StringType }),
                            ) { entry ->
                                val rawNodeId = entry.arguments?.getString("nodeId") ?: return@composable
                                val nodeId = Uri.decode(rawNodeId)
                                val detailViewModel = remember(nodeId) {
                                    NodeDetailViewModel(
                                        nodeId = nodeId,
                                        repository = container.repository,
                                        realtimeClient = container.realtimeClient,
                                    )
                                }
                                NodeDetailScreen(
                                    viewModel = detailViewModel,
                                    onViewNodeAlerts = { targetNodeId ->
                                        navController.navigate("alerts?nodeId=${Uri.encode(targetNodeId)}") {
                                            popUpTo("nodes") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun hasAlertDeepLink(intent: Intent?): Boolean =
        intent?.hasExtra(AlertNotificationHelper.EXTRA_ALERT_ID) == true ||
            intent?.hasExtra(AlertNotificationHelper.EXTRA_NODE_ID) == true
}
