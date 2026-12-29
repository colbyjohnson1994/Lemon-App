package com.cjdesign.lemon.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.Vehicle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GarageViewModel : ViewModel() {

    val vehicles: StateFlow<List<Vehicle>> =
        App.database.vehicleDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun add(vehicle: Vehicle) {
        viewModelScope.launch {
            val id = App.database.vehicleDao().insert(vehicle)
            if (vehicle.isPrimary) {
                App.database.vehicleDao().clearPrimary()
                App.database.vehicleDao().setPrimary(id, true)
            }
        }
    }

    fun update(vehicle: Vehicle) {
        viewModelScope.launch {
            App.database.vehicleDao().update(vehicle)
            if (vehicle.isPrimary) {
                App.database.vehicleDao().clearPrimary()
                App.database.vehicleDao().setPrimary(vehicle.id, true)
            }
        }
    }

    fun delete(vehicle: Vehicle) {
        viewModelScope.launch {
            // Orphan bookmarks keep working (vehicleId becomes stale but is filtered out).
            App.database.vehicleDao().delete(vehicle)
        }
    }

    fun setPrimary(vehicle: Vehicle) {
        viewModelScope.launch {
            App.database.vehicleDao().clearPrimary()
            App.database.vehicleDao().setPrimary(vehicle.id, true)
        }
    }

    /**
     * Resolves a typed make/year/model into a real site path by fetching the
     * year's directory page and fuzzy-matching the model link. Returns null
     * when nothing matches (the vehicle is still saved, just without a path).
     */
    suspend fun resolveManualPath(make: String, year: String, model: String): String? {
        val parsed = runCatching {
            App.client.fetchDirectory("$make/$year", App.siteParser)
        }.getOrNull() ?: return null

        val needle = model.trim().lowercase()
        if (needle.isEmpty()) return parsed.items.firstOrNull()?.sitePath

        val exact = parsed.items.firstOrNull { it.sitePath.substringAfterLast('/').equals(model.trim(), ignoreCase = true) }
        if (exact != null) return exact.sitePath

        val contains = parsed.items.firstOrNull { it.title.lowercase().contains(needle) }
        return contains?.sitePath
    }
}