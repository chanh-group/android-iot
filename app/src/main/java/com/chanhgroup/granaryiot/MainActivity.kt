package com.chanhgroup.granaryiot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.chanhgroup.granaryiot.ui.login.LoginScreen
import com.chanhgroup.granaryiot.ui.login.LoginViewModel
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

                LaunchedEffect(Unit) {
                    container.sessionExpired.collect {
                        container.realtimeClient.disconnect()
                        navController.navigate("login") {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }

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
                            onLoggedOut = {
                                navController.navigate("login") {
                                    popUpTo(0) { inclusive = true }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
