package com.cjdesign.lemon.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cjdesign.lemon.App
import com.cjdesign.lemon.net.ParsedDirectory
import com.cjdesign.lemon.util.PathUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Shared session state: the manual path the user is currently working with.
 * Used by Search ("search in this manual") and by bookmark creation
 * (to associate bookmarks with the vehicle context).
 */
class SessionViewModel : ViewModel() {

    private val _manualPath = MutableStateFlow<String?>(null)
    val manualPath: StateFlow<String?> = _manualPath.asStateFlow()

    private val _vehicleId = MutableStateFlow<Long?>(null)
    val vehicleId: StateFlow<Long?> = _vehicleId.asStateFlow()

    fun setManualContext(path: String?, vehicleId: Long?) {
        _manualPath.value = path
        _vehicleId.value = vehicleId
    }
}

/**
 * Loads one directory page of the site for the Browse screen.
 * If the page has no sub-links it is a content page and the screen
 * redirects to the WebView viewer.
 */
class BrowseViewModel(private val sitePath: String) : ViewModel() {

    sealed interface UiState {
        data object Loading : UiState
        data class Success(val directory: ParsedDirectory, val usedCache: Boolean) : UiState
        data class Error(val message: String) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            val url = PathUtils.toUrl(App.settings.baseUrl.value, sitePath)
            val result = runCatching { App.client.fetchCachedPair(url) }
            result.fold(
                onSuccess = { (html, served) ->
                    val parsed = runCatching { App.siteParser.parseDirectory(html, served ?: url) }.getOrNull()
                    if (parsed != null && parsed.isDirectory) {
                        _state.value = UiState.Success(parsed, usedCache = false)
                    } else {
                        // Content page (no links): tell the screen to open the WebView.
                        _state.value = UiState.Success(
                            ParsedDirectory(sitePath, "", "", emptyList(), emptyList()),
                            usedCache = false,
                        )
                    }
                },
                onFailure = { e ->
                    val cached = App.pageCache.getHtml(url)
                    val parsed = cached?.let { runCatching { App.siteParser.parseDirectory(it, url) }.getOrNull() }
                    if (parsed != null && parsed.isDirectory) {
                        _state.value = UiState.Success(parsed, usedCache = true)
                    } else {
                        _state.value = UiState.Error(e.message ?: "Could not reach the configured LEMON instance")
                    }
                },
            )
        }
    }

    // --- Selector options for the Browse dropdown row (same data as Garage) ---

    suspend fun fetchMakes(): List<GarageViewModel.SiteOption> {
        val parsed = App.client.fetchDirectory("", App.siteParser)
        return parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { GarageViewModel.SiteOption(it.title, it.sitePath) }
    }

    suspend fun fetchYears(make: String): List<GarageViewModel.SiteOption> {
        val parsed = App.client.fetchDirectory(make, App.siteParser)
        return parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
            .map { GarageViewModel.SiteOption(it.title, it.sitePath) }
    }

    suspend fun fetchModels(make: String, year: String): List<GarageViewModel.ModelChoice> {
        val parsed = App.client.fetchDirectory("$make/$year", App.siteParser)
        val items = parsed.items.filter { !it.isHeader && it.sitePath.isNotEmpty() }
        return GarageViewModel.buildModelChoices(items)
    }
}