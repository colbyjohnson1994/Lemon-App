package com.cjdesign.lemon.ui.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.cjdesign.lemon.net.DirectoryItem
import com.cjdesign.lemon.net.ParsedDirectory
import com.cjdesign.lemon.ui.Routes
import com.cjdesign.lemon.ui.common.BookmarkDialog
import com.cjdesign.lemon.ui.common.saveBookmark
import com.cjdesign.lemon.ui.theme.BreadcrumbBar
import com.cjdesign.lemon.ui.theme.ThemePickerDialog
import com.cjdesign.lemon.util.PathUtils
import com.cjdesign.lemon.vm.BrowseViewModel
import com.cjdesign.lemon.vm.SessionViewModel
import kotlinx.coroutines.launch

@Composable
fun BrowseRoute(
    navController: NavHostController,
    decodedPath: String = "",
) {
    val vm: BrowseViewModel = viewModel(key = decodedPath) { BrowseViewModel(decodedPath) }
    val state by vm.state.collectAsState()
    val activityOwner = androidx.activity.compose.LocalActivity.current as androidx.activity.ComponentActivity
    val sessionVm: SessionViewModel = viewModel(activityOwner, "session") { SessionViewModel() }
    val scope = rememberCoroutineScope()

    var showBookmarkDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(headingFor(state)) },
                actions = {
                    IconButton(onClick = { showThemeDialog = true }) {
                        Icon(Icons.Filled.Palette, contentDescription = "Theme")
                    }
                    IconButton(onClick = { showBookmarkDialog = true }) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = "Bookmark this page")
                    }
                },
            )
        },
    ) { inner ->
        Box(modifier = Modifier.fillMaxSize().padding(inner)) {
            when (val s = state) {
                is BrowseViewModel.UiState.Loading -> {
                    android.util.Log.d("LemonUI", "Browse Loading path=$decodedPath")
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Loading ${decodedPath.ifBlank { "manual index" }}…")
                    }
                }
                is BrowseViewModel.UiState.Error -> {
                    android.util.Log.d("LemonUI", "Browse Error path=$decodedPath msg=${s.message}")
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Couldn't load this page", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(s.message, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { vm.load() }) { Text("Retry") }
                    }
                }
                is BrowseViewModel.UiState.Success -> {
                    val dir = s.directory
                    android.util.Log.d("LemonUI", "Browse Success path=$decodedPath items=${dir.items.size} heading=${dir.heading} cached=${s.usedCache}")
                    // Remember which manual we are inside so in-manual search
                    // and bookmarks can associate content with it. The manual
                    // root is make/year/model; deeper pages belong to it too.
                    LaunchedEffect(decodedPath) {
                        if (decodedPath.count { it == '/' } >= 2) {
                            val root = decodedPath.split('/').take(3).joinToString("/")
                            sessionVm.setManualContext(root, sessionVm.vehicleId.value)
                        }
                    }
                    if (dir.items.none { !it.isHeader } && decodedPath.isNotEmpty()) {
                        android.util.Log.d("LemonUI", "Browse leaf handoff -> manual $decodedPath")
                        // Leaf content page: hand off to the WebView viewer.
                        LaunchedEffect(decodedPath) {
                            navController.navigate(Routes.manualPath(PathUtils.encodeForNav(decodedPath)))
                        }
                        CircularProgressIndicator()
                    } else {
                        DirectoryList(navController, dir, s.usedCache) {
                            navController.navigate(Routes.browsePath(PathUtils.encodeForNav(it.sitePath)))
                        }
                    }
                }
            }
        }
    }

    if (showBookmarkDialog) {
        BookmarkDialog(
            path = decodedPath,
            defaultTitle = headingFor(state),
            vehicleId = sessionVm.vehicleId.value,
            onDismiss = { showBookmarkDialog = false },
            onSave = { title, note ->
                scope.launch { saveBookmark(decodedPath, title, sessionVm.vehicleId.value, note) }
                showBookmarkDialog = false
            },
        )
    }

    if (showThemeDialog) {
        ThemePickerDialog(onDismiss = { showThemeDialog = false })
    }
}

private fun headingFor(state: BrowseViewModel.UiState): String =
    when (state) {
        is BrowseViewModel.UiState.Success -> state.directory.heading.ifBlank { "Browse" }
        else -> "Browse"
    }

@Composable
private fun DirectoryList(
    navController: NavHostController,
    directory: ParsedDirectory,
    usedCache: Boolean,
    onOpen: (DirectoryItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        BreadcrumbBar(
            parts = directory.breadcrumb,
            onNavigate = { url ->
                val base = com.cjdesign.lemon.App.settings.baseUrl.value.trimEnd('/')
                val path = url?.removePrefix("$base/")?.trimEnd('/') ?: ""
                if (path.isNotEmpty()) {
                    navController.navigate(Routes.browsePath(PathUtils.encodeForNav(path)))
                }
            },
        )
        if (directory.intro.isNotBlank()) {
            Text(
                text = directory.intro,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (usedCache) {
            Text(
                text = "Showing cached copy (offline)",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(directory.items) { item ->
                if (item.isHeader) {
                    SectionHeaderRow(item)
                } else {
                    // Per-row section labels only help when the page actually
                    // mixes several sections (e.g. CHARM + LEMON databases).
                    val multiSection = directory.items.count { it.isHeader } > 1
                    DirectoryRow(item, onOpen, showSection = multiSection)
                }
            }
        }
    }
}

/** Non-clickable section header row (site headings like "Database: CHARM"). */
@Composable
private fun SectionHeaderRow(item: DirectoryItem) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(2.dp))
        androidx.compose.material3.HorizontalDivider()
    }
}

@Composable
private fun DirectoryRow(item: DirectoryItem, onOpen: (DirectoryItem) -> Unit, showSection: Boolean = true) {
    ListItem(
        headlineContent = {
            Text(
                text = item.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        supportingContent = if (showSection && item.section != null) {
            { Text(item.section, style = MaterialTheme.typography.labelSmall) }
        } else {
            null
        },
        leadingContent = {
            Icon(
                imageVector = if (item.isFolder) Icons.Filled.Folder else Icons.Filled.Description,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen(item) },
    )
}