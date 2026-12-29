package com.cjdesign.lemon.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cjdesign.lemon.util.PathUtils
import com.cjdesign.lemon.vm.SettingsViewModel

@Composable
fun SettingsRoute() {
    val vm: SettingsViewModel = viewModel()
    val currentUrl by vm.currentUrl.collectAsState()
    val connect by vm.connect.collectAsState()

    var urlText by remember { mutableStateOf(currentUrl) }
    // Keep the field in sync when the stored value loads or changes.
    androidx.compose.runtime.LaunchedEffect(currentUrl) { urlText = currentUrl }

    Scaffold(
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
        }
    }
}