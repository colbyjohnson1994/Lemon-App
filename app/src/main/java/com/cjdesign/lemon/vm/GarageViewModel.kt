package com.cjdesign.lemon.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.Vehicle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import com.cjdesign.lemon.net.DirectoryItem

class GarageViewModel : ViewModel() {

    /** One selectable option from the site (label shown to the user + site path). */
    data class SiteOption(val label: String, val sitePath: String)

    /**
     * A model on a year page. Models that have engine variants (the site's
     * `li-folder` items like "Canyon 2WD") carry their engines as children;
     * single-page models (e.g. "Jimmy (CANADA) V6-4.3L VIN X") have none and
     * are their own manual root.
     */
    data class EngineChoice(val label: String, val sitePath: String)
    data class ModelChoice(
        val label: String,
        /** Site path of the model's own page; null when engines must be picked. */
        val sitePath: String?,
        val engines: List<EngineChoice>,
    )

    val vehicles: StateFlow<List<Vehicle>> =
        App.database.vehicleDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Live list of makes from the site root (drives the Make dropdown). */
    suspend fun fetchMakes(): List<SiteOption> {
        val parsed = App.client.fetchDirectory("", App.siteParser)
        return parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { SiteOption(it.title, it.sitePath) }
    }

    /** Live list of years for a make (drives the Year dropdown). */
    suspend fun fetchYears(make: String): List<SiteOption> {
        val parsed = App.client.fetchDirectory(make, App.siteParser)
        return parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { SiteOption(it.title, it.sitePath) }
    }

    /**
     * Live model list for a make+year (drives the Model dropdown), preserving
     * the page's model grouping: engine variants of one model become children
     * of a single model entry instead of a flat, ambiguous engine pile.
     */
    suspend fun fetchModels(make: String, year: String): List<ModelChoice> {
        val parsed = App.client.fetchDirectory("$make/$year", App.siteParser)
        val items = parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
        return buildModelChoices(items)
    }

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

    companion object {
        /**
         * Groups parsed year-page items into models. Items carrying a model
         * folder label (`group`) become engine children of that model;
         * standalone pages are models in their own right. Pure function so it
         * can be unit-tested without the network.
         */
        fun buildModelChoices(items: List<DirectoryItem>): List<ModelChoice> {
            // LinkedHashMap keeps first-appearance (page) order.
            val byLabel = LinkedHashMap<String, ModelChoice>()
            for (item in items) {
                val group = item.group
                if (group != null) {
                    val choice = byLabel.getOrPut(group) { ModelChoice(group, null, emptyList()) }
                    val engineLabel = item.title.removePrefix("$group ")
                    byLabel[group] = choice.copy(engines = choice.engines + EngineChoice(engineLabel, item.sitePath))
                } else {
                    // Standalone page: model and engine are one (its title is the full name).
                    byLabel.getOrPut(item.title) { ModelChoice(item.title, item.sitePath, emptyList()) }
                }
            }
            return byLabel.values.toList()
        }
    }
}