package com.cjdesign.lemon.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.ThemeMode
import com.cjdesign.lemon.net.BreadcrumbPart
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button

/**
 * Horizontal breadcrumb strip shown above directory listings.
 * Each part (except the last) navigates to its parent page.
 */
@Composable
fun BreadcrumbBar(
    parts: List<BreadcrumbPart>,
    onNavigate: (url: String?) -> Unit,
) {
    if (parts.isEmpty()) return
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        parts.forEachIndexed { index, part ->
            val isLast = index == parts.lastIndex
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { if (!isLast) onNavigate(part.url) },
                        enabled = !isLast,
                    ) {
                        Text(
                            text = part.label,
                            style = if (isLast) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (!isLast) {
                        Text("›", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/**
 * Theme picker dialog: System / Light / Dark, persisted with DataStore.
 */
@Composable
fun ThemePickerDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val currentMode by App.settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Theme") },
        text = {
            Column {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = mode == currentMode,
                            onClick = {
                                scope.launch { App.settings.setThemeMode(mode) }
                            },
                        )
                        Text(
                            text = when (mode) {
                                ThemeMode.SYSTEM -> "System default"
                                ThemeMode.LIGHT -> "Light"
                                ThemeMode.DARK -> "Dark"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        },
    )
}