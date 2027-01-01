package com.cjdesign.lemon.ui.browse

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CarRepair
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.cjdesign.lemon.net.DirectoryNode
import com.cjdesign.lemon.net.ParsedDirectory
import com.cjdesign.lemon.App
import com.cjdesign.lemon.ui.Routes
import com.cjdesign.lemon.ui.goBrowseHome
import com.cjdesign.lemon.ui.common.BookmarkDialog
import com.cjdesign.lemon.ui.common.SiteDropdown
import com.cjdesign.lemon.ui.common.saveBookmark
import com.cjdesign.lemon.ui.theme.BreadcrumbBar
import com.cjdesign.lemon.ui.theme.ThemePickerDialog
import com.cjdesign.lemon.util.PathUtils
import com.cjdesign.lemon.vm.BrowseViewModel
import com.cjdesign.lemon.vm.GarageViewModel
import com.cjdesign.lemon.vm.SessionViewModel
import com.cjdesign.lemon.vm.SiteOptions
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

    // The vehicle/manual the app is currently working on (persisted), and the
    // garage vehicles it could match for a friendly name.
    val selectedPath by App.vehicleSelection.selectedPath.collectAsState()
    val recents by App.vehicleSelection.recentPaths.collectAsState()
    val gvm: GarageViewModel = viewModel()
    val vehicles by gvm.vehicles.collectAsState()
    val selectedVehicle = vehicles.firstOrNull { it.manualPath == selectedPath }
    var showPicker by remember { mutableStateOf(false) }

    var showBookmarkDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    Scaffold(
        // Draw under the status bar (edge-to-edge) instead of reserving a
        // blank strip above the TopAppBar.
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(headingFor(state)) },
                actions = {
                    // Home = the selected vehicle's manual root when one is
                    // selected, otherwise the global manual index.
                    IconButton(onClick = {
                        val sel = selectedPath
                        if (sel != null) {
                            navController.navigate(Routes.browsePath(PathUtils.encodeForNav(sel)))
                        } else {
                            goBrowseHome(navController)
                        }
                    }) {
                        Icon(Icons.Filled.Home, contentDescription = "Home")
                    }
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
                        // Drop this transient browse entry first, so the
                        // viewer's back button returns to the folder the user
                        // actually came from instead of this dead-end page
                        // (which used to take extra swipes to get past).
                        // (popUpTo(NavDestination) is NOT usable here — it
                        // crashes at build time in this Navigation version.)
                        LaunchedEffect(decodedPath) {
                            if (navController.currentBackStackEntry?.destination?.route == Routes.BROWSE_PATH) {
                                navController.popBackStack()
                            }
                            navController.navigate(Routes.manualPath(PathUtils.encodeForNav(decodedPath)))
                        }
                        CircularProgressIndicator()
                    } else {
                        BrowseContent(
                            navController = navController,
                            vm = vm,
                            sessionVm = sessionVm,
                            decodedPath = decodedPath,
                            directory = dir,
                            usedCache = s.usedCache,
                            selectedLabel = selectedVehicle?.let { "${it.year} ${it.make} ${it.model}" }
                                ?: selectedPath?.let { vehicleLabelFor(it) },
                            onShowPicker = { showPicker = true },
                        ) { node ->
                            navController.navigate(Routes.browsePath(PathUtils.encodeForNav(node.sitePath)))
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

    if (showPicker) {
        VehiclePickerDialog(
            recents = recents,
            labelFor = ::vehicleLabelFor,
            onSelectPath = { path ->
                App.vehicleSelection.select(path)
                showPicker = false
                navController.navigate(Routes.browsePath(PathUtils.encodeForNav(path)))
            },
            onDismiss = { showPicker = false },
        )
    }
}

/** "GMC/2005/Canyon%202WD%20L4-2.8L%20VIN%208" -> "GMC 2005 Canyon 2WD L4-2.8L VIN 8". */
private fun vehicleLabelFor(path: String): String = PathUtils.shortPathLabel(path)

private fun headingFor(state: BrowseViewModel.UiState): String =
    when (state) {
        is BrowseViewModel.UiState.Success -> state.directory.heading.ifBlank { "Browse" }
        else -> "Browse"
    }

/**
 * The browse view for one directory page: breadcrumbs, the make/year/model/
 * engine selector dropdowns (same component and data as the Garage editor),
 * and — only inside a manual — that manual's section tree, collapsed by
 * default. At make/year level the dropdowns fully replace the list, so the
 * page shows just the selectors instead of repeating every entry below them.
 */
@Composable
private fun BrowseContent(
    navController: NavHostController,
    vm: BrowseViewModel,
    sessionVm: SessionViewModel,
    decodedPath: String,
    directory: ParsedDirectory,
    usedCache: Boolean,
    selectedLabel: String?,
    onShowPicker: () -> Unit,
    onOpen: (DirectoryNode) -> Unit,
) {
    // Remember this (non-leaf) folder so the Browse tab returns here, not home.
    LaunchedEffect(decodedPath) { sessionVm.recordBrowsePath(decodedPath) }
    val depth = decodedPath.split('/').count { it.isNotEmpty() }
    val insideManual = depth >= 3 // make/year/model(-engine): sections need the tree
    // Once a vehicle/manual is in view, condense the make/year/model/engine
    // dropdown stack into one compact "selected vehicle" header — it was
    // eating most of the screen otherwise.
    val headerLabel = selectedLabel
        ?: decodedPath.takeIf { insideManual }?.let { vehicleLabelFor(it) }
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
        if (headerLabel != null) {
            SelectedVehicleHeader(headerLabel, onShowPicker)
        } else {
            SelectorRow(decodedPath) { path ->
                navController.navigate(Routes.browsePath(PathUtils.encodeForNav(path)))
            }
        }
        // Expansion lives in the session (activity scope, keyed per path) so
        // folders the user opened stay expanded when they navigate back to
        // this page. Collected as state so toggles recompose the tree.
        val expandedByPath by sessionVm.expandedByPath.collectAsState()
        if (insideManual && directory.tree.isNotEmpty()) {
            TreeList(
                nodes = directory.tree,
                expanded = expandedByPath[decodedPath] ?: emptySet(),
                onToggle = { key -> sessionVm.toggleExpanded(decodedPath, key) },
                onOpen = onOpen,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Compact one-row stand-in for the full selector dropdown stack. */
@Composable
private fun SelectedVehicleHeader(label: String, onChangeVehicle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.CarRepair, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onChangeVehicle) { Text("Change vehicle") }
    }
}

/**
 * Cascading Make / Year / Model / Engine dropdowns that reflect the current
 * path and navigate when a choice is made — the browse-side equivalent of
 * the Garage vehicle editor's dropdowns.
 */
@Composable
private fun SelectorRow(
    decodedPath: String,
    onSelectPath: (String) -> Unit,
) {
    var makes by remember { mutableStateOf<List<GarageViewModel.SiteOption>>(emptyList()) }
    var makesLoading by remember { mutableStateOf(true) }
    var makesError by remember { mutableStateOf<String?>(null) }
    var years by remember { mutableStateOf<List<GarageViewModel.SiteOption>>(emptyList()) }
    var yearsLoading by remember { mutableStateOf(false) }
    var yearsError by remember { mutableStateOf<String?>(null) }
    var models by remember { mutableStateOf<List<GarageViewModel.ModelChoice>>(emptyList()) }
    var modelsLoading by remember { mutableStateOf(false) }
    var modelsError by remember { mutableStateOf<String?>(null) }

    // Nav paths stay in the site's encoded form; decode per segment only for
    // display and comparison against the parser's real-space labels.
    val segments = decodedPath.split('/').filter { it.isNotEmpty() }
    val makeLabel = segments.getOrNull(0)?.let { PathUtils.segmentLabel(it) }
    val yearLabel = segments.getOrNull(1)?.let { PathUtils.segmentLabel(it) }
    val seg2 = segments.getOrNull(2)?.let { PathUtils.segmentLabel(it) }

    val scope = rememberCoroutineScope()

    fun loadMakes() {
        makesLoading = true; makesError = null
        scope.launch {
            runCatching { SiteOptions.fetchMakes() }
                .onSuccess { makes = it; makesLoading = false }
                .onFailure { makesError = it.message ?: "Could not reach the LEMON instance"; makesLoading = false }
        }
    }

    fun loadYears() {
        val make = makeLabel ?: return
        yearsLoading = true; yearsError = null; years = emptyList()
        scope.launch {
            runCatching { SiteOptions.fetchYears(make) }
                .onSuccess { years = it; yearsLoading = false }
                .onFailure { yearsError = it.message ?: "Could not load years"; yearsLoading = false }
        }
    }

    fun loadModels() {
        val make = makeLabel ?: return
        val year = yearLabel ?: return
        modelsLoading = true; modelsError = null; models = emptyList()
        scope.launch {
            runCatching { SiteOptions.fetchModels(make, year) }
                .onSuccess { models = it; modelsLoading = false }
                .onFailure { modelsError = it.message ?: "Could not load models"; modelsLoading = false }
        }
    }

    fun navigateToPath(path: String) {
        onSelectPath(path)
    }

    fun navigateTo(vararg parts: String) {
        navigateToPath(parts.joinToString("/"))
    }

    // A model picked from the dropdown but not yet narrowed to an engine:
    // held in state so the Engine dropdown appears without navigating first.
    var selectedModelLabel by remember { mutableStateOf<String?>(null) }

    // Map the third path segment (model or model+engine) onto the model list.
    val pathModelLabel: String? = when {
        seg2 == null -> null
        models.isEmpty() -> seg2 // before the list loads, show the raw segment
        models.any { it.label == seg2 } -> seg2
        else -> models.firstOrNull { seg2.startsWith("${it.label} ") }?.label
    }
    val currentModelLabel: String? = selectedModelLabel ?: pathModelLabel
    val currentEngineLabel: String? = when {
        seg2 == null || currentModelLabel == null || seg2 == currentModelLabel -> null
        models.isEmpty() -> null
        else -> seg2?.removePrefix("$currentModelLabel ")
    }
    val selectedModel = models.firstOrNull { it.label == currentModelLabel }
    val engineOptions = selectedModel?.engines ?: emptyList()

    LaunchedEffect(Unit) { loadMakes() }
    LaunchedEffect(makeLabel) { if (makeLabel != null) loadYears() }
    LaunchedEffect(makeLabel, yearLabel) {
        // A new make/year invalidates any model picked but not yet narrowed to
        // an engine (matters when the dropdowns cascade inside the picker
        // dialog, where this composition survives the intermediate picks).
        selectedModelLabel = null
        if (makeLabel != null && yearLabel != null) loadModels()
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SiteDropdown(
            label = "Make",
            currentLabel = makeLabel,
            options = makes.map { it.label },
            loading = makesLoading,
            error = makesError,
            onSelect = { navigateTo(it) },
            onRetry = { loadMakes() },
        )
        SiteDropdown(
            label = "Year",
            currentLabel = yearLabel,
            options = years.map { it.label },
            loading = yearsLoading && makeLabel != null,
            error = yearsError,
            onSelect = { navigateTo(makeLabel ?: return@SiteDropdown, it) },
            onRetry = { loadYears() },
            enabled = makeLabel != null,
        )
        SiteDropdown(
            label = "Model",
            currentLabel = currentModelLabel,
            options = models.map { it.label },
            loading = modelsLoading && yearLabel != null,
            error = modelsError,
            sections = models.map { it.database },
            onSelect = { label ->
                val choice = models.firstOrNull { it.label == label }
                if (choice != null) {
                    if (choice.engines.isEmpty()) {
                        // Single-page model: go straight to its manual.
                        choice.sitePath?.let { navigateToPath(it) }
                    } else {
                        // Models with engine variants wait for the Engine dropdown.
                        selectedModelLabel = label
                    }
                }
            },
            onRetry = { loadModels() },
            enabled = yearLabel != null,
        )
        if (engineOptions.isNotEmpty()) {
            SiteDropdown(
                label = "Engine / trim",
                currentLabel = currentEngineLabel,
                options = engineOptions.map { it.label },
                loading = false,
                error = null,
                onSelect = { label ->
                    val choice = engineOptions.firstOrNull { it.label == label }
                    if (choice != null) {
                        // The engine choice carries the exact site path —
                        // make/year/"model engine" is ONE path segment.
                        navigateToPath(choice.sitePath)
                    }
                },
                onRetry = { },
                enabled = true,
            )
        }
    }
}

/**
 * The directory tree, collapsed by default. Rows with children show a
 * chevron; tapping it (or a folder row) expands that section inline using
 * the tree already parsed from the page — no extra network requests.
 */
@Composable
private fun TreeList(
    nodes: List<DirectoryNode>,
    expanded: Set<String>,
    onToggle: (String) -> Unit,
    onOpen: (DirectoryNode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = remember(nodes, expanded) { flattenVisible(nodes, expanded) }

    LazyColumn(modifier = modifier) {
        items(visible) { (node, depth) ->
            TreeNodeRow(
                node = node,
                depth = depth,
                isExpanded = expanded.contains(keyOf(node)),
                onToggle = { onToggle(keyOf(node)) },
                onOpen = onOpen,
            )
        }
    }
}

/**
 * "Change vehicle" dialog: the last few manuals picked (most recent first),
 * plus the usual make/year/model/engine dropdowns for anything else.
 */
@Composable
private fun VehiclePickerDialog(
    recents: List<String>,
    labelFor: (String) -> String,
    onSelectPath: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // How far the user has cascaded down the make/year/model dropdowns so far
    // inside the dialog (fresh each time the dialog opens).
    var draftPath by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change vehicle") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (recents.isNotEmpty()) {
                    Text(
                        "Recent",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    recents.forEach { path ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPath(path) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.CarRepair, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(labelFor(path), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                }
                Text(
                    "Or pick from the manuals",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                // Picking a make or year only narrows the search — keep the
                // dialog open and let the dropdowns cascade inside it. Only a
                // full manual (make/year/model, i.e. 2+ slashes) is final.
                // Otherwise the dialog used to close with the bare make as the
                // "selected vehicle".
                SelectorRow(draftPath) { path ->
                    if (path.count { it == '/' } >= 2) {
                        onSelectPath(path)
                    } else {
                        draftPath = path
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private fun keyOf(node: DirectoryNode): String = node.sitePath.ifBlank { node.title }

private fun flattenVisible(
    nodes: List<DirectoryNode>,
    expanded: Set<String>,
): List<Pair<DirectoryNode, Int>> {
    val out = mutableListOf<Pair<DirectoryNode, Int>>()
    fun rec(list: List<DirectoryNode>, depth: Int) {
        for (node in list) {
            out += node to depth
            if (node.children.isNotEmpty() && expanded.contains(keyOf(node))) {
                rec(node.children, depth + 1)
            }
        }
    }
    rec(nodes, 0)
    return out
}

@Composable
private fun TreeNodeRow(
    node: DirectoryNode,
    depth: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onOpen: (DirectoryNode) -> Unit,
) {
    if (node.isHeader) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(
                text = node.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(2.dp))
            HorizontalDivider()
        }
        return
    }
    val hasChildren = node.children.isNotEmpty()
    val navigable = node.sitePath.isNotEmpty()

    ListItem(
        headlineContent = {
            Text(
                text = node.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        leadingContent = {
            Icon(
                imageVector = if (hasChildren || !navigable) Icons.Filled.Folder else Icons.Filled.Description,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        },
        trailingContent = if (hasChildren) {
            { IconButton(onClick = onToggle) { Icon(if (isExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = "Expand section") } }
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 12).dp)
            .clickable {
                when {
                    navigable -> onOpen(node)
                    hasChildren -> onToggle()
                }
            },
    )
}