package com.cjdesign.lemon.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cjdesign.lemon.App
import com.cjdesign.lemon.BuildConfig
import com.cjdesign.lemon.data.ThemeMode
import com.cjdesign.lemon.ui.theme.Palettes
import com.cjdesign.lemon.util.PathUtils
import com.cjdesign.lemon.vm.SettingsViewModel
import com.cjdesign.lemon.vm.UpdateManager

@Composable
fun SettingsRoute() {
    val vm: SettingsViewModel = viewModel()
    val currentUrl by vm.currentUrl.collectAsState()
    val connect by vm.connect.collectAsState()

    var urlText by remember { mutableStateOf(currentUrl) }
    // Keep the field in sync when the stored value loads or changes.
    androidx.compose.runtime.LaunchedEffect(currentUrl) { urlText = currentUrl }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = { TopAppBar(title = { Text("Settings") }) },
    ) { inner ->
        Column(modifier = Modifier.fillMaxSize().padding(inner).padding(16.dp)) {
            Text(
                "LEMON instance",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "The LEMON Manuals site this app reads. Use the default, or point " +
                    "it at your own LEMON/CHARM website instance.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                label = { Text("Instance URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.save(urlText) { urlText = com.cjdesign.lemon.App.settings.baseUrl.value } },
                    enabled = urlText.isNotBlank() && PathUtils.normalizeInstanceUrl(urlText) != null,
                ) { Text("Save") }
                TextButton(
                    onClick = {
                        urlText = PathUtils.DEFAULT_BASE_URL
                        vm.testConnection(PathUtils.DEFAULT_BASE_URL)
                    },
                ) { Text("Reset to default") }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { vm.testConnection(urlText) },
                enabled = urlText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Test connection") }

            Spacer(Modifier.height(12.dp))
            when (val c = connect) {
                is SettingsViewModel.ConnectState.Idle -> {
                    Text(
                        "Saved instance: $currentUrl",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                is SettingsViewModel.ConnectState.Testing -> {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Checking instance…")
                    }
                }
                is SettingsViewModel.ConnectState.Ok -> {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text(c.summary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is SettingsViewModel.ConnectState.Failed -> {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(Icons.Filled.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        Text(c.message, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            AppearanceSection(vm)

            Spacer(Modifier.height(24.dp))
            AppUpdatesSection()
        }
    }
}

/**
 * Appearance: light/dark/system mode plus the brand color palette. The
 * palette changes the whole app's color scheme immediately (the theme
 * reads the same DataStore values), so this doubles as a live preview.
 */
@Composable
private fun AppearanceSection(vm: SettingsViewModel) {
    val themeMode by vm.themeMode.collectAsState()
    val palette by vm.colorPalette.collectAsState()

    Text("Appearance", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(4.dp))
    Text(
        "Theme mode and color palette. Changes apply immediately.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(12.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { mode ->
            FilterChip(
                selected = mode == themeMode,
                onClick = { vm.setThemeMode(mode) },
                label = {
                    Text(
                        when (mode) {
                            ThemeMode.SYSTEM -> "System"
                            ThemeMode.LIGHT -> "Light"
                            ThemeMode.DARK -> "Dark"
                        }
                    )
                },
            )
        }
    }

    Spacer(Modifier.height(16.dp))
    Text("Color palette", style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Palettes.forEach { option ->
            val selected = option.id == palette
            Surface(
                onClick = { vm.setColorPalette(option.id) },
                shape = MaterialTheme.shapes.medium,
                border = if (selected)
                    androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                else null,
                tonalElevation = if (selected) 8.dp else 1.dp,
            ) {
                Column(
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    // Two-tone swatch: primary + tertiary of the palette.
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(option.swatchPrimary)
                        )
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(option.swatchTertiary)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        option.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/**
 * App version + manual "check for updates" against GitHub Releases. The
 * automatic checks (once per launch + a daily background worker) run only
 * when the toggle below is on; this section shows the latest result and
 * offers download + install when a newer version exists.
 */
@Composable
private fun AppUpdatesSection() {
    val vm: SettingsViewModel = viewModel()
    val updateState by App.updateManager.state.collectAsState()
    val progress by App.updateManager.downloadProgress.collectAsState()
    val autoCheck by vm.autoCheckUpdates.collectAsState()

    Text("App updates", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(4.dp))
    Text(
        "Version ${BuildConfig.VERSION_NAME} — checked automatically against " +
            "GitHub Releases on launch and about once a day in the background.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Check for updates automatically", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Notifies you when a new version is available.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(
            checked = autoCheck,
            onCheckedChange = { vm.setAutoCheckUpdates(it) },
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { App.updateManager.checkNow() },
            enabled = updateState !is UpdateManager.State.Checking,
        ) { Text("Check for updates") }
    }
    Spacer(Modifier.height(8.dp))
    when (val s = updateState) {
        is UpdateManager.State.Idle -> {
            Text("No update info yet — tap Check for updates.", style = MaterialTheme.typography.bodySmall)
        }
        is UpdateManager.State.Checking -> {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Checking GitHub Releases…")
            }
        }
        is UpdateManager.State.UpToDate -> {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text("You're up to date (latest release: ${s.remoteVersion}).", style = MaterialTheme.typography.bodyMedium)
            }
        }
        is UpdateManager.State.Available -> {
            Column {
                Text(
                    "Version ${s.info.version} is available!",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { App.updateManager.downloadAndInstall(s.info) },
                    enabled = progress == null,
                ) {
                    Text(
                        if (progress != null) "Downloading… ${(progress!! * 100).toInt()}%"
                        else "Download & install"
                    )
                }
                if (progress != null) {
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { progress!! },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        is UpdateManager.State.Failed -> {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(Icons.Filled.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                Text(s.message, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}