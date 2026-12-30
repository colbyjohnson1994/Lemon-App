package com.cjdesign.lemon.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cjdesign.lemon.App
import com.cjdesign.lemon.ui.theme.LemonTheme
import com.cjdesign.lemon.ui.updates.UpdateDialog
import com.cjdesign.lemon.vm.UpdateManager

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            LemonTheme {
                AppShell()
            }
        }
    }
}

@Composable
private fun AppShell() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Offer a GitHub Releases update once per launch (auto-check runs in
    // LemonApp.onCreate). "Later" dismisses until the next launch.
    val updateState by App.updateManager.state.collectAsState()
    var updateDismissed by remember { mutableStateOf(false) }
    if (updateState is UpdateManager.State.Available && !updateDismissed) {
        val info = (updateState as UpdateManager.State.Available).info
        UpdateDialog(manager = App.updateManager, info = info, onDismiss = { updateDismissed = true })
    }

    // The bottom bar stays available on every screen — including inside the
    // WebView manual viewer and Settings — so any tab (Garage, Bookmarks, …)
    // is one tap away without backing out of the current stack first.
    Scaffold(
        bottomBar = {
            NavigationBar {
                topLevelTabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route ||
                            currentRoute?.startsWith("${tab.route}/") == true,
                        onClick = {
                            // Deterministic: always land on the tab's root
                            // screen. Popping without save/restore avoids
                            // stale deep states being resurrected — the old
                            // saveState/restoreState dance could land the user
                            // on an unexpected screen ("tab doesn't take me
                            // back").
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.startDestinationId)
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            LemonNavHost(navController)
        }
    }
}