package com.cjdesign.lemon.ui.garage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.Vehicle
import com.cjdesign.lemon.net.OfflineStore
import com.cjdesign.lemon.ui.Routes
import com.cjdesign.lemon.ui.common.ConfirmDialog
import com.cjdesign.lemon.ui.common.SiteDropdown
import com.cjdesign.lemon.util.PathUtils
import com.cjdesign.lemon.vm.GarageViewModel
import com.cjdesign.lemon.vm.SessionViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageRoute(navController: NavHostController) {
    val vm: GarageViewModel = viewModel()
    val vehicles by vm.vehicles.collectAsState()
    val activityOwner = androidx.activity.compose.LocalActivity.current as androidx.activity.ComponentActivity
    val sessionVm: SessionViewModel = viewModel(activityOwner, "session") { SessionViewModel() }
    val scope = rememberCoroutineScope()

    var editing by remember { mutableStateOf<Vehicle?>(null) }       // null = dialog closed
    var isNew by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Vehicle?>(null) }
    var removingOffline by remember { mutableStateOf<Vehicle?>(null) }

    // Offline-cache state: in-progress downloads + which manuals are cached.
    // Re-check statuses whenever downloads change too: finishing a download
    // does NOT touch the vehicles table, so keying on `vehicles` alone would
    // leave the card stuck on "Save for offline use".
    val downloads by vm.downloads.collectAsState()
    val refreshTick by vm.refreshTick.collectAsState()
    val selectedPath by App.vehicleSelection.selectedPath.collectAsState()
    var offlineStatuses by remember { mutableStateOf<Map<Long, OfflineStore.Info>>(emptyMap()) }
    LaunchedEffect(vehicles, downloads, refreshTick) { offlineStatuses = vm.offlineStatuses(vehicles) }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = { TopAppBar(title = { Text("Garage") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editing = Vehicle(make = "", year = "", model = "")
                isNew = true
            }) {
                Icon(Icons.Filled.Add, contentDescription = "Add vehicle")
            }
        },
    ) { inner ->
        if (vehicles.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(inner).padding(24.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Your garage is empty", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Add a vehicle to keep its manuals one tap away.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(inner),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                items(vehicles) { vehicle ->
                    VehicleCard(
                        vehicle = vehicle,
                        isSelected = selectedPath == vehicle.manualPath,
                        download = downloads[vehicle.id],
                        offlineInfo = offlineStatuses[vehicle.id],
                        // Tapping the card just changes the selected vehicle.
                        onSelect = {
                            val path = vehicle.manualPath ?: vehicle.make
                            App.vehicleSelection.select(path)
                            sessionVm.setManualContext(path, vehicle.id)
                        },
                        onEdit = { editing = vehicle; isNew = false },
                        onDelete = { deleting = vehicle },
                        onSetPrimary = { vm.setPrimary(vehicle) },
                        onCacheOffline = { vm.cacheOffline(vehicle) },
                        onCancelDownload = { vm.cancelOffline(vehicle.id) },
                        onDismissDownloadError = { vm.dismissDownloadError(vehicle.id) },
                        onRemoveOffline = { removingOffline = vehicle },
                        onOpenOffline = {
                            val path = vehicle.manualPath
                            if (path != null) {
                                navController.navigate(Routes.offlineManualPath(PathUtils.encodeForNav(path)))
                            }
                        },
                        onOpen = {
                            val path = vehicle.manualPath
                            // Opening a manual also makes it the selected vehicle.
                            App.vehicleSelection.select(path ?: vehicle.make)
                            sessionVm.setManualContext(path, vehicle.id)
                            if (path != null) {
                                navController.navigate(Routes.browsePath(PathUtils.encodeForNav(path)))
                            } else {
                                // No resolved path: open the make page so the user can browse manually.
                                navController.navigate(Routes.browsePath(PathUtils.encodeForNav(vehicle.make)))
                            }
                        },
                    )
                }
            }
        }
    }

    if (editing != null) {
        VehicleEditorDialog(
            vehicle = editing!!,
            isNew = isNew,
            vm = vm,
            scope = scope,
            onDismiss = { editing = null },
            onSave = { vehicle ->
                if (isNew) vm.add(vehicle) else vm.update(vehicle)
                editing = null
            },
        )
    }

    if (deleting != null) {
        ConfirmDialog(
            title = "Remove vehicle?",
            message = "\"${deleting!!.make} ${deleting!!.year} ${deleting!!.model}\" will be removed from your garage. Bookmarks pointing at its manuals will be kept.",
            onDismiss = { deleting = null },
            onConfirm = {
                vm.delete(deleting!!)
                deleting = null
            },
        )
    }

    if (removingOffline != null) {
        ConfirmDialog(
            title = "Remove offline copy?",
            message = "The offline bundle for \"${removingOffline!!.make} ${removingOffline!!.year} ${removingOffline!!.model}\" will be deleted from this device. You can download it again at any time.",
            onDismiss = { removingOffline = null },
            onConfirm = {
                vm.removeOffline(removingOffline!!)
                removingOffline = null
            },
        )
    }
}

@Composable
private fun VehicleCard(
    vehicle: Vehicle,
    isSelected: Boolean,
    download: GarageViewModel.OfflineDownload?,
    offlineInfo: OfflineStore.Info?,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetPrimary: () -> Unit,
    onCacheOffline: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismissDownloadError: () -> Unit,
    onRemoveOffline: () -> Unit,
    onOpenOffline: () -> Unit,
    onOpen: () -> Unit,
) {
    // Tapping the card selects this vehicle (no navigation); the buttons
    // below are the explicit actions.
    Card(
        onClick = onSelect,
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    text = "${vehicle.year} ${vehicle.make} ${vehicle.model}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                // Which database the manual comes from (CHARM vs LEMON).
                vehicle.database?.let { db ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text(
                            db,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (isSelected) {
                    Text(
                        "Selected",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                if (vehicle.isPrimary) {
                    Icon(Icons.Filled.Star, contentDescription = "Primary vehicle", tint = MaterialTheme.colorScheme.primary)
                }
            }
            vehicle.engineNote?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            vehicle.notes?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            if (vehicle.manualPath == null) {
                Text(
                    "Manual not resolved yet — \"Open manual\" will browse ${vehicle.make}.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            } else if (download != null && download.error != null) {
                // Last attempt failed: keep the message, offer retry/dismiss.
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        download.error,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCacheOffline) { Text("Retry") }
                    TextButton(onClick = onDismissDownloadError) { Text("Dismiss") }
                }
            } else if (download != null) {
                // Offline bundle is being downloaded right now. The server
                // builds the zip on the fly, so there is no total size —
                // show bytes received (indeterminate bar).
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator()
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(
                            "Downloading offline copy… ${formatBytes(download.bytesDone)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onCancelDownload) { Text("Cancel") }
                    }
                }
            } else if (offlineInfo != null) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        Icons.Filled.CloudDone,
                        contentDescription = "Offline copy saved",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Offline ready (${formatBytes(offlineInfo.sizeBytes)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onOpenOffline) { Text("Open offline") }
                    IconButton(onClick = onRemoveOffline) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Remove offline copy")
                    }
                }
            }
            // Explicit action buttons.
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onOpen) {
                    Icon(Icons.Filled.MenuBook, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Open manual")
                }
                if (download == null && offlineInfo == null) {
                    TextButton(onClick = onCacheOffline) {
                        Icon(Icons.Filled.SaveAlt, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Save offline")
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!vehicle.isPrimary) {
                    IconButton(onClick = onSetPrimary) {
                        Icon(Icons.Filled.StarBorder, contentDescription = "Make primary")
                    }
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VehicleEditorDialog(
    vehicle: Vehicle,
    isNew: Boolean,
    vm: GarageViewModel,
    scope: kotlinx.coroutines.CoroutineScope,
    onDismiss: () -> Unit,
    onSave: (Vehicle) -> Unit,
) {
    var makeSelection by remember { mutableStateOf<GarageViewModel.SiteOption?>(null) }
    var yearSelection by remember { mutableStateOf<GarageViewModel.SiteOption?>(null) }
    var modelSelection by remember { mutableStateOf<GarageViewModel.ModelChoice?>(null) }
    var engineSelection by remember { mutableStateOf<GarageViewModel.EngineChoice?>(null) }
    var engineNote by remember { mutableStateOf(vehicle.engineNote ?: "") }
    var notes by remember { mutableStateOf(vehicle.notes ?: "") }
    var isPrimary by remember { mutableStateOf(vehicle.isPrimary) }

    // Option lists fetched live from the configured LEMON instance.
    var makes by remember { mutableStateOf<List<GarageViewModel.SiteOption>>(emptyList()) }
    var makesLoading by remember { mutableStateOf(true) }
    var makesError by remember { mutableStateOf<String?>(null) }
    var years by remember { mutableStateOf<List<GarageViewModel.SiteOption>>(emptyList()) }
    var yearsLoading by remember { mutableStateOf(false) }
    var yearsError by remember { mutableStateOf<String?>(null) }
    var models by remember { mutableStateOf<List<GarageViewModel.ModelChoice>>(emptyList()) }
    var modelsLoading by remember { mutableStateOf(false) }
    var modelsError by remember { mutableStateOf<String?>(null) }

    // Preselect existing values when editing a saved vehicle.
    val makeLabel = makeSelection?.label ?: vehicle.make
    val yearLabel = yearSelection?.label ?: vehicle.year
    val modelLabel = modelSelection?.label ?: vehicle.model

    fun loadMakes() {
        makesLoading = true; makesError = null
        scope.launch {
            runCatching { vm.fetchMakes() }
                .onSuccess { makes = it; makesLoading = false }
                .onFailure { makesError = it.message ?: "Could not reach the LEMON instance"; makesLoading = false }
        }
    }

    fun loadYears() {
        yearsLoading = true; yearsError = null; years = emptyList()
        scope.launch {
            runCatching { vm.fetchYears(makeLabel) }
                .onSuccess { years = it; yearsLoading = false }
                .onFailure { yearsError = it.message ?: "Could not load years"; yearsLoading = false }
        }
    }

    fun loadModels() {
        modelsLoading = true; modelsError = null; models = emptyList()
        modelSelection = null; engineSelection = null
        scope.launch {
            runCatching { vm.fetchModels(makeLabel, yearLabel) }
                .onSuccess {
                    models = it; modelsLoading = false
                    // Preselect the saved vehicle's model/engine: exact label
                    // match, or a "Model Engine" full-name match (how saved
                    // vehicles with engines store their model).
                    if (vehicle.model.isNotBlank()) {
                        val exact = models.firstOrNull { it.label == vehicle.model }
                        if (exact != null) {
                            modelSelection = exact
                            engineSelection = exact.engines.firstOrNull { it.label == vehicle.model.removePrefix("${exact.label} ") }
                        } else {
                            val prefix = models.firstOrNull { vehicle.model.startsWith("${it.label} ") }
                            if (prefix != null) {
                                modelSelection = prefix
                                engineSelection = prefix.engines.firstOrNull { vehicle.model == "${prefix.label} ${it.label}" }
                            }
                        }
                    }
                }
                .onFailure { modelsError = it.message ?: "Could not load models"; modelsLoading = false }
        }
    }

    LaunchedEffect(Unit) { loadMakes() }

    LaunchedEffect(makeLabel) {
        if (makeLabel.isNotBlank()) {
            loadYears()
            modelSelection = null; engineSelection = null; models = emptyList()
        }
    }

    LaunchedEffect(makeLabel, yearLabel) {
        if (makeLabel.isNotBlank() && yearLabel.isNotBlank()) loadModels()
    }

    val selectedModel = modelSelection
    val engineOptions = selectedModel?.engines ?: emptyList()
    val needsEngine = selectedModel != null && selectedModel.engines.isNotEmpty() && engineSelection == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add vehicle" else "Edit vehicle") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                SiteDropdown(
                    label = "Make",
                    currentLabel = makeLabel.ifBlank { null },
                    options = makes.map { it.label },
                    loading = makesLoading,
                    error = makesError,
                    onSelect = { label -> makeSelection = makes.firstOrNull { it.label == label } },
                    onRetry = { loadMakes() },
                )
                SiteDropdown(
                    label = "Year",
                    currentLabel = yearLabel.ifBlank { null },
                    options = years.map { it.label },
                    loading = yearsLoading && makeLabel.isNotBlank(),
                    error = yearsError,
                    onSelect = { label ->
                        yearSelection = years.firstOrNull { it.label == label }
                        modelSelection = null; engineSelection = null; models = emptyList()
                    },
                    onRetry = { loadYears() },
                    enabled = makeLabel.isNotBlank(),
                )
                SiteDropdown(
                    label = "Model",
                    currentLabel = modelLabel.ifBlank { null },
                    options = models.map { it.label },
                    loading = modelsLoading && yearLabel.isNotBlank(),
                    error = modelsError,
                    sections = models.map { it.database },
                    onSelect = { label ->
                        modelSelection = models.firstOrNull { it.label == label }
                        engineSelection = null
                    },
                    onRetry = { loadModels() },
                    enabled = yearLabel.isNotBlank(),
                )
                if (engineOptions.isNotEmpty()) {
                    SiteDropdown(
                        label = "Engine / trim",
                        currentLabel = engineSelection?.label ?: vehicle.model.removePrefix("${selectedModel?.label ?: ""} ").ifBlank { null },
                        options = engineOptions.map { it.label },
                        loading = false,
                        error = null,
                        onSelect = { label -> engineSelection = engineOptions.firstOrNull { it.label == label } },
                        onRetry = { },
                        enabled = true,
                    )
                }
                OutlinedTextField(value = engineNote, onValueChange = { engineNote = it }, label = { Text("Engine / trim notes (optional)") })
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes, VIN (optional)") })
                Row {
                    androidx.compose.material3.Checkbox(checked = isPrimary, onCheckedChange = { isPrimary = it })
                    Text("Primary vehicle", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val make = makeSelection?.label ?: vehicle.make
                    val year = yearSelection?.label ?: vehicle.year
                    // Store model + engine as the full name so the garage card
                    // and re-editing preselect work without ambiguity.
                    val model = when {
                        modelSelection != null && engineSelection != null -> "${modelSelection!!.label} ${engineSelection!!.label}"
                        else -> modelSelection?.label ?: vehicle.model
                    }
                    // A dropdown selection knows its exact site path; legacy
                    // free-text values keep whatever path was resolved before.
                    val manualPath = run {
                        val m = modelSelection
                        val e = engineSelection
                        when {
                            m != null && e != null -> e.sitePath
                            m != null && m.engines.isEmpty() -> m.sitePath
                            else -> if (isNew) null else vehicle.manualPath
                        }
                    }
                    onSave(
                        vehicle.copy(
                            make = make.trim(),
                            year = year.trim(),
                            model = model.trim(),
                            manualPath = manualPath,
                            // Remember which database the picked model came from.
                            database = modelSelection?.database ?: vehicle.database,
                            engineNote = engineNote.trim().ifBlank { null },
                            notes = notes.trim().ifBlank { null },
                            isPrimary = isPrimary,
                        )
                    )
                },
                enabled = makeLabel.isNotBlank() && yearLabel.isNotBlank() &&
                    modelLabel.isNotBlank() && !needsEngine,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Human-readable byte size for download progress and offline sizes. */
internal fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "0 KB"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    bytes < 1024L * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}