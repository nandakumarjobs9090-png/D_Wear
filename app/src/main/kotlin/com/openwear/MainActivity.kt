package com.openwear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.openwear.ui.activity.ActivityScreen
import com.openwear.ui.debug.DebugScreen
import com.openwear.ui.device.DeviceScreen
import com.openwear.ui.health.HealthScreen
import com.openwear.ui.home.HomeScreen
import com.openwear.ui.navigation.Screen
import com.openwear.ui.navigation.bottomNavItems
import com.openwear.ui.settings.SettingsScreen
import com.openwear.ui.sleep.SleepScreen
import com.openwear.ui.theme.OpenWearTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val requestPermissionLauncher = registerForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            val allGranted = permissions.entries.all { it.value }
            android.util.Log.d("OpenWear:MainActivity", "Permissions result: allGranted=$allGranted")
        }

        val permissionsList = mutableListOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            permissionsList.add(android.Manifest.permission.BLUETOOTH_SCAN)
            permissionsList.add(android.Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            permissionsList.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        requestPermissionLauncher.launch(permissionsList.toTypedArray())

        enableEdgeToEdge()
        setContent {
            OpenWearTheme {
                OpenWearMainApp()
            }
        }
    }
}

@Composable
fun OpenWearMainApp() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val showBottomBar = currentDestination?.route in bottomNavItems.map { it.screen.route }

    fun navigateTopLevel(screen: Screen) {
        val currentRoute = navController.currentDestination?.route
        if (currentRoute == screen.route) return
        if (screen == Screen.Today) {
            if (!navController.popBackStack(Screen.Today.route, inclusive = false)) {
                navController.navigate(Screen.Today.route) {
                    launchSingleTop = true
                }
            }
            return
        }
        navController.navigate(screen.route) {
            popUpTo(Screen.Today.route) {
                inclusive = false
            }
            launchSingleTop = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                OpenWearBottomBar(
                    currentDestination = currentDestination,
                    onNavigate = ::navigateTopLevel
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Today.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            enterTransition = {
                fadeIn(animationSpec = tween(200)) +
                slideInHorizontally(animationSpec = tween(200)) { it / 10 }
            },
            exitTransition = {
                fadeOut(animationSpec = tween(200)) +
                slideOutHorizontally(animationSpec = tween(200)) { -it / 10 }
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(200)) +
                slideInHorizontally(animationSpec = tween(200)) { -it / 10 }
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(200)) +
                slideOutHorizontally(animationSpec = tween(200)) { it / 10 }
            }
        ) {
            composable(Screen.Today.route) {
                HomeScreen(
                    onNavigateToDevice = { navigateTopLevel(Screen.Device) },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) }
                )
            }
            composable(Screen.Fitness.route) {
                ActivityScreen()
            }
            composable(Screen.Navigate.route) {
                com.openwear.ui.navigate.NavigateScreen()
            }
            composable(Screen.Sleep.route) {
                SleepScreen()
            }
            composable(Screen.Health.route) {
                HealthScreen()
            }
            composable(Screen.Device.route) {
                DeviceScreen(
                    onNavigateToDebug = { navController.navigate(Screen.Debug.route) },
                    onNavigateToWatchFaces = { navController.navigate(Screen.WatchFaces.route) }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen()
            }
            composable(Screen.Debug.route) {
                DebugScreen()
            }
            composable(Screen.WatchFaces.route) {
                com.openwear.ui.device.WatchFaceScreen(
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
private fun OpenWearBottomBar(
    currentDestination: androidx.navigation.NavDestination?,
    onNavigate: (Screen) -> Unit
) {
    Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
        HorizontalDivider(
            thickness = 0.6.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            bottomNavItems.forEach { item ->
                val isSelected = currentDestination?.hierarchy?.any {
                    it.route == item.screen.route
                } == true

                NavigationBarItem(
                    icon = {
                        Crossfade(targetState = isSelected, label = "nav_icon") { selected ->
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label
                            )
                        }
                    },
                    label = {
                        Text(
                            item.label,
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    selected = isSelected,
                    onClick = { onNavigate(item.screen) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    )
                )
            }
        }
    }
}
