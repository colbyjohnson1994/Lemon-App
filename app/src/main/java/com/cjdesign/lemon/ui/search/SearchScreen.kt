package com.cjdesign.lemon.ui.search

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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.cjdesign.lemon.ui.Routes
import com.cjdesign.lemon.util.PathUtils
import com.cjdesign.lemon.vm.SearchViewModel
import com.cjdesign.lemon.vm.SessionViewModel

private enum class SearchScope { GLOBAL, CURRENT_MANUAL }

@Composable
fun SearchRoute(navController: NavHostController) {
    val vm: SearchViewModel = viewModel()
    val state by vm.state.collectAsState()
    val progress by vm.progress.collectAsState()
    val activityOwner = androidx.activity.compose.LocalActivity.current as androidx.activity.ComponentActivity
    val sessionVm: SessionViewModel = viewModel(activityOwner, "session") { SessionViewModel() }
    val manualPath by sessionVm.manualPath.collectAsState()

    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(SearchScope.GLOBAL) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Search") }) },
    ) { inner ->
        Column(modifier = Modifier.fillMaxSize().padding(inner)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search manuals") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = scope == SearchScope.GLOBAL,
                    onClick = { scope = SearchScope.GLOBAL },
                    label = { Text("All makes") },
                )
                FilterChip(
                    selected = scope == SearchScope.CURRENT_MANUAL && manualPath != null,
                    enabled = manualPath != null,
                    onClick = { scope = SearchScope.CURRENT_MANUAL },
                    label = { Text(manualPath?.substringAfterLast('/') ?: "Current manual") },
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    when (scope) {
                        SearchScope.GLOBAL -> vm.searchGlobal(query)
                        SearchScope.CURRENT_MANUAL -> {
                            val path = manualPath
                            if (path != null) vm.searchInManual(path, query)
                        }
                    }
                },
                enabled = query.isNotBlank(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) { Text("Search") }

            Spacer(Modifier.height(8.dp))

            when (val s = state) {
                is SearchViewModel.UiState.Idle -> {
                    Text(
                        "Search finds sections by name across the whole site, or inside the manual you're currently viewing.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                is SearchViewModel.UiState.Searching -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(if (progress in 0.01f..0.99f) "Scanning manuals… ${(progress * 100).toInt()}%" else "Scanning manuals…")
                    }
                }
                is SearchViewModel.UiState.Error -> {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(s.message, style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { vm.reset() }) { Text("Reset") }
                    }
                }
                is SearchViewModel.UiState.Results -> {
                    if (s.matches.isEmpty()) {
                        Text("No matches for \"$query\"", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
                    } else {
                        if (s.truncated) {
                            Text(
                                "Showing first matches — refine your query for more.",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(s.matches) { match ->
                                ListItem(
                                    headlineContent = {
                                        Text(match.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    },
                                    supportingContent = { Text(match.context, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            navController.navigate(Routes.browsePath(PathUtils.encodeForNav(match.sitePath)))
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}