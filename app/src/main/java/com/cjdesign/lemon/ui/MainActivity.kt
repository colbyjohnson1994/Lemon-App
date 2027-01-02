package com.cjdesign.lemon.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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

    private val notificationPermissionLauncher =
        registerForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) { /* Denied: notifications just stay off; nothing else to do. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        askNotificationPermissionOnce()
        setContent {
            LemonTheme {
                AppShell()
            }
        }
    }

    /**
     * Android 13+ requires runtime permission for notifications (used by
     * download progress and update alerts). Ask once — if the user denies,
     * never prompt again; they can enable it in system settings.
     */
    private fun askNotificationPermissionOnce() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) return
        val prefs = getSharedPreferences("notifications_prompted", MODE_PRIVATE)
        if (prefs.getBoolean("asked", false)) return
        prefs.edit().putBoolean("asked", true).apply()
        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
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

    // Last Browse folder, so the Browse tab returns there instead of home.
    val activityOwner = androidx.activity.compose.LocalActivity.current as androidx.activity.ComponentActivity
    val sessionVm: com.cjdesign.lemon.vm.SessionViewModel =
        androidx.lifecycle.viewmodel.compose.viewModel(activityOwner, "session") {
            com.cjdesign.lemon.vm.SessionViewModel()
        }
    val lastBrowsePath by sessionVm.lastBrowsePath.collectAsState()

    // Swiping back past the root would normally close the app — confirm first.
    var showExitConfirm by remember { mutableStateOf(false) }
    val exitActivity = LocalActivity.current as ComponentActivity
    BackHandler(enabled = true) {
        val popped = navController.previousBackStackEntry != null && navController.navigateUp()
        if (!popped) {
            showExitConfirm = true
        }
    }

    if (showExitConfirm) {
        com.cjdesign.lemon.ui.common.ConfirmDialog(
            title = "Close app?",
            message = "Swiping back again will close the app.",
            confirmLabel = "Close",
            onDismiss = { showExitConfirm = false },
            onConfirm = {
                showExitConfirm = false
                exitActivity.finish()
            },
        )
    }

    // The bottom bar stays available on every screen — including inside the
    // WebView manual viewer and Settings — so any tab (Garage, Bookmarks, …)
    // is one tap away without backing out of the current stack first.
    Scaffold(
        // Edge-to-edge: don't reserve the status-bar strip here; each screen's
        // TopAppBar draws at the top edge instead of below a blank gap.
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        bottomBar = {
            NavigationBar {
                topLevelTabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route ||
                            currentRoute?.startsWith("${tab.route}/") == true,
                        onClick = {
                            if (tab.route == Routes.BROWSE && lastBrowsePath.isNotBlank()
                                && currentRoute?.startsWith(Routes.BROWSE) != true
                            ) {
                                // Return to the folder the user was last in.
                                navController.navigate(
                                    Routes.browsePath(com.cjdesign.lemon.util.PathUtils.encodeForNav(lastBrowsePath))
                                ) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                }
                            } else {
                                // Deterministic: always land on the tab's root.
                                // Popping without save/restore avoids stale deep
                                // states being resurrected — the old saveState/
                                // restoreState dance left the tab click dead when a
                                // manual was open.
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.startDestinationId)
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            LemonNavHost(navController)
        }
    }
}