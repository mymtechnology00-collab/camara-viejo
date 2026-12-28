package com.camprobe.diagnostic.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.screens.BleScreen
import com.camprobe.diagnostic.ui.screens.CompareScreen
import com.camprobe.diagnostic.ui.screens.ConnectivityScreen
import com.camprobe.diagnostic.ui.screens.QrScreen
import com.camprobe.diagnostic.ui.screens.ToolsScreen
import com.camprobe.diagnostic.ui.screens.VideoScreen
import com.camprobe.diagnostic.ui.screens.WifiScreen
import com.camprobe.diagnostic.ui.screens.CloudScreen
import com.camprobe.diagnostic.ui.screens.DashboardScreen
import com.camprobe.diagnostic.ui.screens.DeviceDetailScreen
import com.camprobe.diagnostic.ui.screens.DevicesScreen
import com.camprobe.diagnostic.ui.screens.ReportsScreen
import com.camprobe.diagnostic.ui.screens.SettingsScreen

private data class NavItem(val route: String, val label: String, val icon: ImageVector)

private val bottomItems = listOf(
    NavItem("home", "Inicio", Icons.Default.Home),
    NavItem("tools", "Más", Icons.Default.Build),
    NavItem("cloud", "Nube", Icons.Default.Cloud),
    NavItem("reports", "Informes", Icons.Default.Description),
    NavItem("settings", "Ajustes", Icons.Default.Settings)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CamProbeRoot(vm: CamProbeViewModel = viewModel()) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val message by vm.message.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val routePattern = backStackEntry?.destination?.route ?: "home"
    val baseRoute = routePattern.substringBefore("?")

    LaunchedEffect(message) {
        val current = message
        if (current != null) {
            snackbarHostState.showSnackbar(current)
            vm.clearMessage()
        }
    }

    val isTopLevel = bottomItems.any { it.route == baseRoute }
    val title = when (baseRoute) {
        "home" -> "CamProbe"
        "tools" -> "Herramientas"
        "devices" -> "Red local y dispositivos"
        "qr" -> "Escáner QR"
        "wifi" -> "Wi-Fi Analyzer"
        "video" -> "Video Protocol Analyzer"
        "connectivity" -> "Conectividad local"
        "compare" -> "Comparar dispositivos"
        "ble" -> "BLE GATT Explorer"
        "cloud" -> "Dependencia de nube"
        "reports" -> "Informes"
        "settings" -> "Ajustes"
        "device/{deviceId}" -> "Dispositivo"
        else -> "CamProbe"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (!isTopLevel) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            if (isTopLevel) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    bottomItems.forEach { item ->
                        NavigationBarItem(
                            selected = baseRoute == item.route,
                            onClick = { navigateTopLevel(navController, item.route) },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, maxLines = 1) }
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(innerPadding).fillMaxSize()
        ) {
            composable("home") { DashboardScreen(vm, navController) }
            composable("tools") { ToolsScreen(navController) }
            composable("devices") { DevicesScreen(vm, navController) }
            composable("qr") { QrScreen(vm) }
            composable("wifi") { WifiScreen(vm) }
            composable("video") { VideoScreen(vm) }
            composable("connectivity") { ConnectivityScreen(vm) }
            composable("compare") { CompareScreen(vm) }
            composable("ble") { BleScreen(vm, navController) }
            composable("cloud") { CloudScreen(vm) }
            composable(
                route = "reports?sessionId={sessionId}",
                arguments = listOf(navArgument("sessionId") {
                    type = NavType.LongType
                    defaultValue = -1L
                })
            ) { entry ->
                ReportsScreen(vm, entry.arguments?.getLong("sessionId") ?: -1L)
            }
            composable("settings") { SettingsScreen(vm) }
            composable(
                route = "device/{deviceId}",
                arguments = listOf(navArgument("deviceId") { type = NavType.LongType })
            ) { entry ->
                val deviceId = entry.arguments?.getLong("deviceId")
                if (deviceId != null) DeviceDetailScreen(vm, deviceId, navController)
            }
        }
    }
}

private fun navigateTopLevel(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
