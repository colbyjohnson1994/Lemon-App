package com.cjdesign.lemon.ui.garage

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.cjdesign.lemon.data.Vehicle
import com.cjdesign.lemon.ui.Routes
import com.cjdesign.lemon.ui.common.ConfirmDialog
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
    var resolving by remember { mutableStateOf(false) }

    Scaffold(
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
                        onEdit = { editing = vehicle; isNew = false },
                        onDelete = { deleting = vehicle },
                        onSetPrimary = { vm.setPrimary(vehicle) },
                        onOpen = {
                            sessionVm.setManualContext(vehicle.manualPath, vehicle.id)
                            val path = vehicle.manualPath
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
            resolving = resolving,
            onResolvingChange = { resolving = it },
            onDismiss = { editing = null },
            onSave = { vehicle ->
                scope.launch {
                    val path = vm.resolveManualPath(vehicle.make, vehicle.year, vehicle.model)
                    val resolved = vehicle.copy(manualPath = path)
                    if (isNew) vm.add(resolved) else vm.update(resolved)
                    editing = null
                }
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
}

@Composable
private fun VehicleCard(
    vehicle: Vehicle,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetPrimary: () -> Unit,
    onOpen: () -> Unit,
) {
    Card(onClick = onOpen) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row {
                Text(
                    text = "${vehicle.year} ${vehicle.make} ${vehicle.model}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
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
                    "Manual not resolved yet — tap to browse ${vehicle.make}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (!vehicle.isPrimary) {
                    TextButton(onClick = onSetPrimary) { Text("Make primary") }
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
            }
        }
    }
}

@Composable
private fun VehicleEditorDialog(
    vehicle: Vehicle,
    isNew: Boolean,
    resolving: Boolean,
    onResolvingChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Vehicle) -> Unit,
) {
    var make by remember { mutableStateOf(vehicle.make) }
    var year by remember { mutableStateOf(vehicle.year) }
    var model by remember { mutableStateOf(vehicle.model) }
    var engineNote by remember { mutableStateOf(vehicle.engineNote ?: "") }
    var notes by remember { mutableStateOf(vehicle.notes ?: "") }
    var isPrimary by remember { mutableStateOf(vehicle.isPrimary) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add vehicle" else "Edit vehicle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = make, onValueChange = { make = it }, label = { Text("Make") }, singleLine = true)
                OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Year") }, singleLine = true)
                OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model / trim") }, singleLine = true)
                OutlinedTextField(value = engineNote, onValueChange = { engineNote = it }, label = { Text("Engine / trim notes (optional)") })
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes, VIN (optional)") })
                Row {
                    androidx.compose.material3.Checkbox(checked = isPrimary, onCheckedChange = { isPrimary = it })
                    Text("Primary vehicle", style = MaterialTheme.typography.bodyMedium)
                }
                if (resolving) {
                    Text("Looking up manual on lemon.cjdesign.page…", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        vehicle.copy(
                            make = make.trim(),
                            year = year.trim(),
                            model = model.trim(),
                            engineNote = engineNote.trim().ifBlank { null },
                            notes = notes.trim().ifBlank { null },
                            isPrimary = isPrimary,
                        )
                    )
                },
                enabled = make.isNotBlank() && year.isNotBlank() && model.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}