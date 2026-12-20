package com.chanhgroup.granaryiot

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chanhgroup.granaryiot.core.storage.ThemeMode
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

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = AppContainer.getInstance(applicationContext)

        setContent {
            var themeMode by remember { mutableStateOf(container.sessionStorage.getThemeMode()) }
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            GranaryIoTTheme(darkTheme = darkTheme) {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val isAlertsRoute = currentRoute?.startsWith("alerts") == true
                val showBottomBar = currentRoute == "nodes" || isAlertsRoute || currentRoute == "settings"

                LaunchedEffect(Unit) {
                    container.sessionExpired.collect {
                        navController.navigate("login") {
                            popUpTo(0) { inclusive = true }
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
                                        navController.navigate("nodes") {
                                            popUpTo("nodes") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    },
                                    icon = { Icon(Icons.Default.Sensors, contentDescription = "Kho") },
                                    label = { Text("Kho") },
                                )
                                NavigationBarItem(
                                    selected = isAlertsRoute,
                                    onClick = {
                                        navController.navigate("alerts") {
                                            popUpTo("nodes") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    },
                                    icon = { Icon(Icons.Default.Warning, contentDescription = "Cảnh báo") },
                                    label = { Text("Cảnh báo") },
                                )
                                NavigationBarItem(
                                    selected = currentRoute == "settings",
                                    onClick = {
                                        navController.navigate("settings") {
                                            popUpTo("nodes") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = "Cài đặt") },
                                    label = { Text("Cài đặt") },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        NavHost(
                            navController = navController,
                            startDestination = "login",
                        ) {
                            composable("login") {
                                val vm = remember { LoginViewModel(container.repository) }
                                LoginScreen(
                                    viewModel = vm,
                                    onLoginSuccess = {
                                        navController.navigate("nodes") {
                                            popUpTo("login") { inclusive = true }
                                        }
                                    },
                                )
                            }
                            composable("nodes") {
                                val vm: NodesViewModel = viewModel(factory = viewModelFactory {
                                    initializer { NodesViewModel(container.repository) }
                                })
                                val lifecycleOwner = LocalLifecycleOwner.current
                                DisposableEffect(lifecycleOwner, vm) {
                                    val observer = LifecycleEventObserver { _, event ->
                                        when (event) {
                                            Lifecycle.Event.ON_START -> vm.setForeground(true)
                                            Lifecycle.Event.ON_STOP -> vm.setForeground(false)
                                            else -> Unit
                                        }
                                    }
                                    lifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose {
                                        lifecycleOwner.lifecycle.removeObserver(observer)
                                        vm.setForeground(false)
                                    }
                                }
                                val username = container.sessionStorage.getSession().username ?: "user"
                                NodesScreen(
                                    username = username,
                                    viewModel = vm,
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
                                        navController.navigate("login") {
                                            popUpTo(0) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }
                            composable(
                                route = "node_detail/{nodeId}",
                                arguments = listOf(navArgument("nodeId") { type = NavType.StringType }),
                            ) { entry ->
                                val nodeId = entry.arguments?.getString("nodeId").orEmpty()
                                val vm: NodeDetailViewModel = viewModel(viewModelStoreOwner = entry, factory = viewModelFactory {
                                    initializer { NodeDetailViewModel(nodeId = nodeId, repository = container.repository) }
                                })
                                val lifecycleOwner = LocalLifecycleOwner.current
                                DisposableEffect(lifecycleOwner, vm) {
                                    val observer = LifecycleEventObserver { _, event ->
                                        when (event) {
                                            Lifecycle.Event.ON_START -> vm.setForeground(true)
                                            Lifecycle.Event.ON_STOP -> vm.setForeground(false)
                                            else -> Unit
                                        }
                                    }
                                    lifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose {
                                        lifecycleOwner.lifecycle.removeObserver(observer)
                                        vm.setForeground(false)
                                    }
                                }
                                NodeDetailScreen(
                                    viewModel = vm,
                                    onViewNodeAlerts = { targetNodeId ->
                                        navController.navigate("alerts?nodeId=${Uri.encode(targetNodeId)}") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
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
                                val filterNodeId = entry.arguments?.getString("nodeId")
                                val vm = remember(filterNodeId) {
                                    AlertsViewModel(
                                        repository = container.repository,
                                        initialNodeId = filterNodeId,
                                    )
                                }
                                AlertsScreen(viewModel = vm)
                            }
                            composable("settings") {
                                val session = container.sessionStorage.getSession()
                                SettingsScreen(
                                    session = session,
                                    themeMode = themeMode,
                                    onSelectThemeMode = { selected ->
                                        themeMode = selected
                                        container.sessionStorage.setThemeMode(selected)
                                    },
                                    onLogout = {
                                        container.repository.logout()
                                        navController.navigate("login") {
                                            popUpTo(0) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
