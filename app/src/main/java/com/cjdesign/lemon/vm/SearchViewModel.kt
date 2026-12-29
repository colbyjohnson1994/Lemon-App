package com.cjdesign.lemon.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.Vehicle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchMatch(
    val title: String,
    val sitePath: String,
    /** Human context line, e.g. "Honda › 2005 › Accord DX, Standard". */
    val context: String,
)

class SearchViewModel : ViewModel() {

    sealed interface UiState {
        data object Idle : UiState
        data object Searching : UiState
        data class Results(val matches: List<SearchMatch>, val truncated: Boolean) : UiState
        data class Error(val message: String) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    /** Garage vehicles, for the "which manual should I search?" dropdown. */
    val vehicles: StateFlow<List<Vehicle>> =
        App.database.vehicleDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Search inside one of the garage vehicles' manuals. Uses the stored
     * site path when present, otherwise resolves make/year/model on the fly.
     */
    fun searchInVehicle(vehicle: Vehicle, query: String) {
        viewModelScope.launch {
            _state.value = UiState.Searching
            _progress.value = 0f
            val path = vehicle.manualPath ?: resolveManualPath(vehicle)
            if (path == null) {
                _state.value = UiState.Error("Could not find \"${vehicle.make} ${vehicle.year} ${vehicle.model}\" on this LEMON instance")
                return@launch
            }
            searchInManual(path, query)
        }
    }

    /**
     * Resolves a saved vehicle to its manual root path by matching its model
     * (then year, then make) against the site's selection pages.
     */
    private suspend fun resolveManualPath(vehicle: Vehicle): String? {
        val needle = vehicle.model.trim().lowercase()
        val yearDir = runCatching { App.client.fetchDirectory("${vehicle.make}/${vehicle.year}", App.siteParser) }.getOrNull() ?: return null
        val models = yearDir.items.filter { !it.isHeader }
        val exact = models.firstOrNull { it.sitePath.substringAfterLast('/').equals(vehicle.model.trim(), ignoreCase = true) }
        if (exact != null) return "${vehicle.make}/${vehicle.year}/${exact.sitePath.substringAfterLast('/')}"
        val contains = models.firstOrNull { it.title.lowercase().contains(needle) }
        return contains?.let { "${vehicle.make}/${vehicle.year}/${it.sitePath.substringAfterLast('/')}" }
    }

    /**
     * Search inside one manual tree. Tries the manual's "split tree" page
     * first (it contains every leaf link), then the single-page variant,
     * then the manual root.
     */
    fun searchInManual(manualPath: String, query: String) {
        viewModelScope.launch {
            _state.value = UiState.Searching
            _progress.value = 0f
            val candidates = listOf(
                "$manualPath/Repair and Diagnosis",
                "$manualPath/Repair and Diagnosis (Single Page)",
                manualPath,
            )
            val items = mutableListOf<com.cjdesign.lemon.net.DirectoryItem>()
            var lastError: String? = null
            for (path in candidates) {
                val parsed = runCatching { App.client.fetchDirectory(path, App.siteParser) }.getOrNull()
                if (parsed != null && parsed.items.isNotEmpty()) {
                    items.addAll(parsed.items)
                    break
                }
                lastError = "no tree found at $path"
            }
            if (items.isEmpty()) {
                _state.value = UiState.Error(lastError ?: "Could not load the manual tree")
                return@launch
            }
            val needle = query.trim().lowercase()
            val matches = items.filter { !it.isHeader && it.sitePath.isNotEmpty() && it.title.lowercase().contains(needle) }.map {
                SearchMatch(it.title, it.sitePath, manualPath.replace("/", " › "))
            }
            _state.value = UiState.Results(matches, truncated = false)
        }
    }

    /**
     * Global search: match makes, then years, then models — breadth-limited
     * so it stays fast and cancellable.
     */
    fun searchGlobal(query: String) {
        viewModelScope.launch {
            _state.value = UiState.Searching
            _progress.value = 0f
            val needle = query.trim().lowercase()
            if (needle.isEmpty()) {
                _state.value = UiState.Idle
                return@launch
            }

            val home = runCatching { App.client.fetchDirectory("", App.siteParser) }.getOrNull()
            if (home == null) {
                _state.value = UiState.Error("Could not reach the configured LEMON instance")
                return@launch
            }

            val makes = home.items.filter { !it.isHeader && it.title.lowercase().contains(needle) }
            val makesToScan = if (makes.isEmpty()) home.items.filter { !it.isHeader } else makes
            val results = mutableListOf<SearchMatch>()
            var scanned = 0

            for (make in makesToScan.take(8)) {
                scanned++
                _progress.value = scanned.toFloat() / (makesToScan.take(8).size + 1)
                val yearDir = runCatching { App.client.fetchDirectory(make.sitePath, App.siteParser) }.getOrNull()
                if (yearDir == null) continue

                val years = yearDir.items.filter { !it.isHeader && (it.title.contains(needle) || needle.contains(it.title.lowercase())) }
                val yearsToScan = if (years.isEmpty()) yearDir.items.filter { !it.isHeader } else years
                for (year in yearsToScan.take(6)) {
                    val modelDir = runCatching { App.client.fetchDirectory("${make.sitePath}/${year.sitePath.substringAfterLast('/')}", App.siteParser) }.getOrNull()
                    if (modelDir == null) continue
                    val models = modelDir.items.filter { !it.isHeader && it.sitePath.isNotEmpty() && it.title.lowercase().contains(needle) }
                    for (model in models.take(6)) {
                        results.add(SearchMatch(model.title, "${make.sitePath}/${year.sitePath.substringAfterLast('/')}/${model.sitePath.substringAfterLast('/')}", "${make.title} › ${year.title}"))
                        if (results.size >= 60) break
                    }
                    if (results.size >= 60) break
                }
                if (results.size >= 60) break
            }

            _state.value = UiState.Results(results, truncated = results.size >= 60)
            _progress.value = 1f
        }
    }

    fun reset() {
        _state.value = UiState.Idle
    }
}