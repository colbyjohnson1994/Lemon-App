package com.cjdesign.lemon.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A Material dropdown populated from live site data, with loading and
 * error/retry states. Shared by the Garage editor and the Browse selector
 * row so make/year/model/engine choices behave identically everywhere.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteDropdown(
    label: String,
    currentLabel: String?,
    options: List<String>,
    loading: Boolean,
    error: String?,
    onSelect: (String) -> Unit,
    onRetry: () -> Unit,
    enabled: Boolean = true,
    /**
     * Optional per-option group headers (e.g. "CHARM" / "LEMON"), parallel to
     * [options]. A non-null value that differs from the previous option's
     * renders a small section header row above it.
     */
    sections: List<String?> = emptyList(),
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (enabled) expanded = it }) {
        OutlinedTextField(
            value = currentLabel ?: "",
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            when {
                loading -> Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator() }
                error != null -> Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(error, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onRetry) { Text("Retry") }
                }
                options.isEmpty() -> Text(
                    "No options — check the instance URL in Settings",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
                else -> options.forEachIndexed { index, option ->
                    val section = sections.getOrNull(index)
                    val previous = if (index > 0) sections.getOrNull(index - 1) else null
                    if (section != null && section != previous) {
                        Text(
                            section,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = { onSelect(option); expanded = false },
                    )
                }
            }
        }
    }
}