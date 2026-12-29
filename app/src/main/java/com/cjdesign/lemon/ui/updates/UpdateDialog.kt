package com.cjdesign.lemon.ui.updates

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cjdesign.lemon.vm.UpdateManager

/**
 * Shown when a newer version is published on GitHub Releases. "Update"
 * downloads the release APK (with progress) and hands it to the system
 * installer; "Later" dismisses it until the next launch.
 */
@Composable
fun UpdateDialog(
    manager: UpdateManager,
    info: UpdateManager.ReleaseInfo,
    onDismiss: () -> Unit,
) {
    val progress by manager.downloadProgress.collectAsState()
    val downloading = progress != null

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("Update available: ${info.tagName}") },
        text = {
            Column {
                Text(
                    "Version ${info.version} is published on GitHub Releases " +
                        "(you are running ${com.cjdesign.lemon.BuildConfig.VERSION_NAME}).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (info.notes.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        info.notes.take(400),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { (progress ?: 0f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Downloading… ${(progress!! * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { manager.downloadAndInstall(info) },
                enabled = !downloading,
            ) { Text(if (downloading) "Downloading…" else "Update") }
        },
        dismissButton = {
            if (!downloading) {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        },
    )
}