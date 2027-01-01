package com.cjdesign.lemon.ui.bookmarks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.cjdesign.lemon.data.Bookmark
import com.cjdesign.lemon.ui.Routes
import com.cjdesign.lemon.ui.common.ConfirmDialog
import com.cjdesign.lemon.ui.common.EditBookmarkDialog
import com.cjdesign.lemon.util.PathUtils
import com.cjdesign.lemon.vm.BookmarksViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BookmarksRoute(navController: NavHostController) {
    val vm: BookmarksViewModel = viewModel()
    val bookmarks by vm.bookmarks.collectAsState()
    val vehicles by vm.vehicles.collectAsState()

    var query by remember { mutableStateOf("") }
    var vehicleFilter by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var deleting by remember { mutableStateOf<Bookmark?>(null) }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = { TopAppBar(title = { Text("Bookmarks") }) },
    ) { inner ->
        Column(modifier = Modifier.fillMaxSize().padding(inner)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; vm.setQuery(it) },
                label = { Text("Search bookmarks") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            // Vehicle filter chips.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = vehicleFilter == null,
                    onClick = { vehicleFilter = null; vm.setVehicleFilter(null) },
                    label = { Text("All") },
                )
                vehicles.forEach { vehicle ->
                    FilterChip(
                        selected = vehicleFilter == vehicle.id,
                        onClick = { vehicleFilter = vehicle.id; vm.setVehicleFilter(vehicle.id) },
                        label = { Text("${vehicle.year} ${vehicle.make}") },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (bookmarks.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("No bookmarks yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Open any manual page and tap the bookmark icon to save it here.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(bookmarks) { bookmark ->
                        BookmarkRow(
                            bookmark = bookmark,
                            vehicleLabel = vehicles.firstOrNull { it.id == bookmark.vehicleId }
                                ?.let { "${it.year} ${it.make} ${it.model}" },
                            onOpen = {
                                navController.navigate(Routes.browsePath(PathUtils.encodeForNav(bookmark.path)))
                            },
                            onEdit = { editing = bookmark },
                            onDelete = { deleting = bookmark },
                        )
                    }
                }
            }
        }
    }

    if (editing != null) {
        EditBookmarkDialog(
            bookmark = editing!!,
            onDismiss = { editing = null },
            onSave = { updated -> vm.update(updated); editing = null },
        )
    }

    if (deleting != null) {
        ConfirmDialog(
            title = "Delete bookmark?",
            message = "\"${deleting!!.title}\" will be removed.",
            onDismiss = { deleting = null },
            onConfirm = { vm.delete(deleting!!); deleting = null },
        )
    }
}

@Composable
private fun BookmarkRow(
    bookmark: Bookmark,
    vehicleLabel: String?,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                bookmark.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        supportingContent = {
            Column {
                Text(
                    bookmark.path.ifBlank { "/" },
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                vehicleLabel?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall)
                }
                bookmark.note?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    formatDate(bookmark.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        trailingContent = {
            Row {
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit bookmark") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete bookmark") }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
    )
}

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}