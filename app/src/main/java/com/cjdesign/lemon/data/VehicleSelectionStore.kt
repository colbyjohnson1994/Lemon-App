package com.cjdesign.lemon.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.selectionDataStore by preferencesDataStore(name = "vehicle_selection")

/**
 * Which manual the app is currently "working on", plus the last few manuals
 * picked (recents for the vehicle-picker dialog). Stored as site paths so a
 * selection works for garage vehicles *and* for manuals picked straight from
 * the Browse dropdowns. Persisted in DataStore so it survives app restarts.
 */
class VehicleSelectionStore(private val context: Context) {

    private val selectedKey = stringPreferencesKey("selected_path")
    private val recentKey = stringPreferencesKey("recent_paths")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _selectedPath = MutableStateFlow<String?>(null)
    val selectedPath: StateFlow<String?> = _selectedPath.asStateFlow()

    private val _recentPaths = MutableStateFlow<List<String>>(emptyList())
    val recentPaths: StateFlow<List<String>> = _recentPaths.asStateFlow()

    private val maxRecent = 5

    init {
        scope.launch {
            val prefs = context.selectionDataStore.data.first()
            _selectedPath.value = prefs[selectedKey]?.takeIf { it.isNotBlank() }
            _recentPaths.value = prefs[recentKey]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        }
    }

    /** Marks a manual path as the current selection and remembers it as recent. */
    fun select(path: String) {
        val clean = path.trim().trim('/')
        if (clean.isEmpty()) return
        _selectedPath.value = clean
        _recentPaths.value = (listOf(clean) + _recentPaths.value.filter { it != clean }).take(maxRecent)
        val selected = clean
        val recents = _recentPaths.value.joinToString("\n")
        scope.launch {
            context.selectionDataStore.edit { prefs ->
                prefs[selectedKey] = selected
                prefs[recentKey] = recents
            }
        }
    }

    /** Drops the current selection (recents are kept). */
    fun clear() {
        _selectedPath.value = null
        scope.launch {
            context.selectionDataStore.edit { prefs ->
                prefs.remove(selectedKey)
            }
        }
    }
}

