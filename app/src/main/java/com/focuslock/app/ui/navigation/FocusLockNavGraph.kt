package com.focuslock.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.ui.appsettings.AppSettingsScreen
import com.focuslock.app.ui.appsettings.AppSettingsViewModel
import com.focuslock.app.ui.home.HomeScreen
import com.focuslock.app.ui.home.HomeViewModel
import com.focuslock.app.ui.myapps.MyAppsScreen
import com.focuslock.app.ui.myapps.MyAppsViewModel
import com.focuslock.app.ui.settings.SettingsScreen
import com.focuslock.app.ui.settings.SettingsViewModel
import com.focuslock.app.ui.stats.StatisticsScreen
import com.focuslock.app.ui.stats.StatisticsViewModel

sealed class TopRoute(val route: String, val label: String, val icon: ImageVector) {
    data object Home : TopRoute("home", "Home", Icons.Rounded.Home)
    data object MyApps : TopRoute("my_apps", "My Apps", Icons.Rounded.Apps)
    data object Statistics : TopRoute("statistics", "Statistics", Icons.Rounded.BarChart)
    data object Settings : TopRoute("settings", "Settings", Icons.Rounded.Settings)
}

@Composable
fun FocusLockNavGraph(app: FocusLockApplication) {
    val navController = rememberNavController()
    val topRoutes = listOf(TopRoute.Home, TopRoute.MyApps, TopRoute.Statistics, TopRoute.Settings)
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = topRoutes.any { it.route == currentRoute }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    topRoutes.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopRoute.Home.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopRoute.Home.route) {
                val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(app))
                HomeScreen(
                    viewModel = vm,
                    onAddAppsClick = {
                        navController.navigate(TopRoute.MyApps.route)
                    },
                    onEditAppClick = { pkg ->
                        navController.navigate("app_settings/${Uri.encode(pkg)}")
                    },
                    onOpenSettingsClick = {
                        navController.navigate(TopRoute.Settings.route)
                    }
                )
            }

            composable(TopRoute.MyApps.route) {
                val vm: MyAppsViewModel = viewModel(factory = MyAppsViewModel.factory(app))
                MyAppsScreen(
                    viewModel = vm,
                    onEditAppClick = { pkg ->
                        navController.navigate("app_settings/${Uri.encode(pkg)}")
                    }
                )
            }

            composable(TopRoute.Statistics.route) {
                val vm: StatisticsViewModel = viewModel(factory = StatisticsViewModel.factory(app))
                StatisticsScreen(viewModel = vm)
            }

            composable(TopRoute.Settings.route) {
                val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(app))
                SettingsScreen(viewModel = vm)
            }

            composable(
                route = "app_settings/{packageName}",
                arguments = listOf(navArgument("packageName") { type = NavType.StringType })
            ) { backStack ->
                val encodedPkg = backStack.arguments?.getString("packageName").orEmpty()
                val pkg = Uri.decode(encodedPkg)
                val vm: AppSettingsViewModel = viewModel(
                    factory = AppSettingsViewModel.factory(app, pkg)
                )
                AppSettingsScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
