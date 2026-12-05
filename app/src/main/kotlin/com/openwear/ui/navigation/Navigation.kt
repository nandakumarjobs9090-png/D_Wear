package com.openwear.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*

sealed class Screen(val route: String) {
    object Today : Screen("today")
    object Fitness : Screen("fitness")
    object Navigate : Screen("navigate")
    object Sleep : Screen("sleep")
    object Health : Screen("health")
    object Device : Screen("device")
    object Settings : Screen("settings")
    object Debug : Screen("debug")
    object WatchFaces : Screen("watch_faces")
}

data class BottomNavItem(
    val screen: Screen,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val bottomNavItems = listOf(
    BottomNavItem(Screen.Today, "Summary", Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavItem(Screen.Fitness, "Activity", Icons.Filled.DirectionsRun, Icons.Outlined.DirectionsRun),
    BottomNavItem(Screen.Navigate, "Navigate", Icons.Filled.Navigation, Icons.Outlined.Navigation),
    BottomNavItem(Screen.Sleep, "Sleep", Icons.Filled.Bedtime, Icons.Outlined.Bedtime),
    BottomNavItem(Screen.Health, "Vitals", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder),
    BottomNavItem(Screen.Device, "Watch", Icons.Filled.Watch, Icons.Outlined.Watch),
)
