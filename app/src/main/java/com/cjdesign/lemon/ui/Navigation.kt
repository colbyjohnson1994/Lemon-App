package com.cjdesign.lemon.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.CarRepair
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.cjdesign.lemon.ui.garage.GarageRoute
import com.cjdesign.lemon.ui.bookmarks.BookmarksRoute
import com.cjdesign.lemon.ui.browse.BrowseRoute
import com.cjdesign.lemon.ui.manual.ManualRoute
import com.cjdesign.lemon.ui.search.SearchRoute
import com.cjdesign.lemon.ui.settings.SettingsRoute
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink

object Routes {
    const val BROWSE = "browse"
    const val BROWSE_PATH = "browse/{path}"
    const val MANUAL = "manual/{path}"
    const val OFFLINE_MANUAL = "offline_manual/{path}"
    const val GARAGE = "garage"
    const val BOOKMARKS = "bookmarks"
    const val SEARCH = "search"
    const val SETTINGS = "settings"

    fun browsePath(encoded: String) = "browse/$encoded"
    fun manualPath(encoded: String) = "manual/$encoded"
    fun offlineManualPath(encoded: String) = "offline_manual/$encoded"
}

@Composable
fun LemonNavHost(navController: NavHostController, startDestination: String = Routes.BROWSE) {
    NavHost(navController, startDestination = Routes.BROWSE) {
        composable(Routes.BROWSE) {
            BrowseRoute(navController)
        }
        composable(
            route = Routes.BROWSE_PATH,
            deepLinks = listOf(navDeepLink { uriPattern = "lemonmanuals://browse/{path}" }),
        ) { entry ->
            val path = entry.arguments?.getString("path") ?: ""
            BrowseRoute(navController, decodedPath = com.cjdesign.lemon.util.PathUtils.decodeFromNav(path))
        }
        composable(
            route = Routes.MANUAL,
            deepLinks = listOf(navDeepLink { uriPattern = "lemonmanuals://manual/{path}" }),
        ) { entry ->
            val path = entry.arguments?.getString("path") ?: ""
            ManualRoute(navController, decodedPath = com.cjdesign.lemon.util.PathUtils.decodeFromNav(path))
        }
        composable(Routes.OFFLINE_MANUAL) { entry ->
            val path = entry.arguments?.getString("path") ?: ""
            com.cjdesign.lemon.ui.manual.OfflineManualRoute(
                navController,
                decodedPath = com.cjdesign.lemon.util.PathUtils.decodeFromNav(path),
            )
        }
        composable(Routes.GARAGE) { GarageRoute(navController) }
        composable(Routes.BOOKMARKS) { BookmarksRoute(navController) }
        composable(Routes.SEARCH) { SearchRoute(navController) }
        composable(Routes.SETTINGS) { SettingsRoute() }
    }
}

/**
 * One-tap "home": pop back to the browse root (the manual index), however
 * deep the folder stack is. Falls back to a fresh navigation when the root
 * entry is not in the back stack (e.g. the app was launched straight into a
 * deep link).
 */
fun goBrowseHome(navController: NavHostController) {
    if (!navController.popBackStack(Routes.BROWSE, inclusive = false)) {
        navController.navigate(Routes.BROWSE) {
            popUpTo(Routes.BROWSE) { inclusive = false }
            launchSingleTop = true
        }
    }
}

data class TopLevelTab(val route: String, val icon: ImageVector, val label: String)

val topLevelTabs = listOf(
    TopLevelTab(Routes.BROWSE, Icons.Filled.MenuBook, "Browse"),
    TopLevelTab(Routes.GARAGE, Icons.Filled.CarRepair, "Garage"),
    TopLevelTab(Routes.BOOKMARKS, Icons.Filled.Bookmarks, "Bookmarks"),
    TopLevelTab(Routes.SEARCH, Icons.Filled.Search, "Search"),
    TopLevelTab(Routes.SETTINGS, Icons.Filled.Settings, "Settings"),
)