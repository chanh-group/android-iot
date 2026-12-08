package com.chanhgroup.granaryiot

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chanhgroup.granaryiot.ui.alerts.AlertsScreen
import com.chanhgroup.granaryiot.ui.alerts.AlertsViewModel
import com.chanhgroup.granaryiot.ui.login.LoginScreen
import com.chanhgroup.granaryiot.ui.login.LoginViewModel
import com.chanhgroup.granaryiot.ui.nodedetail.NodeDetailScreen
import com.chanhgroup.granaryiot.ui.nodedetail.NodeDetailViewModel
import com.chanhgroup.granaryiot.ui.nodes.NodesScreen
import com.chanhgroup.granaryiot.ui.nodes.NodesViewModel
import com.chanhgroup.granaryiot.ui.theme.GranaryIoTTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = AppContainer(applicationContext)

        setContent {
            GranaryIoTTheme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val showBottomBar = currentRoute == "nodes" || currentRoute == "alerts"

                LaunchedEffect(Unit) {
                    container.sessionExpired.collect {
                        container.realtimeClient.disconnect()
                        navController.navigate("login") {
                            popUpTo(0) { inclusive = true }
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
                                    selected = currentRoute == "alerts",
                                    onClick = {
                                        if (currentRoute != "alerts") {
                                            navController.navigate("alerts") {
                                                popUpTo("nodes") { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    icon = { Icon(Icons.Default.Warning, contentDescription = null) },
                                    label = { Text("Cảnh báo") },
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
                                        navController.navigate("nodes") {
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
                                        navController.navigate("login") {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    },
                                )
                            }
                            composable("alerts") {
                                val alertsViewModel = remember {
                                    AlertsViewModel(
                                        repository = container.repository,
                                        realtimeClient = container.realtimeClient,
                                    )
                                }
                                AlertsScreen(viewModel = alertsViewModel)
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
                                    onBack = { navController.popBackStack() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
