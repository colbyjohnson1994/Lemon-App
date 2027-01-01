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

    /**
     * Deepest non-leaf Browse folder the user was last on. Tab navigation
     * uses it to return to exactly that folder instead of the Browse root
     * (home), regardless of back-stack save/restore quirks.
     */
    private val _lastBrowsePath = MutableStateFlow("")
    val lastBrowsePath: StateFlow<String> = _lastBrowsePath.asStateFlow()

    fun recordBrowsePath(path: String) {
        if (path.isNotBlank()) _lastBrowsePath.value = path
    }

    /**
     * Which tree sections the user has expanded, per browse path. Kept at
     * activity scope (not per back-stack entry) so the folder structure the
     * user opened is still expanded when they navigate back to a page —
     * even if that page's entry was recreated.
     */
    private val _expandedByPath = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val expandedByPath: StateFlow<Map<String, Set<String>>> = _expandedByPath.asStateFlow()

    fun expansionFor(path: String): Set<String> = _expandedByPath.value[path] ?: emptySet()

    fun toggleExpanded(path: String, key: String) {
        val current = _expandedByPath.value[path] ?: emptySet()
        val updated = if (current.contains(key)) current - key else current + key
        _expandedByPath.value = _expandedByPath.value.toMutableMap().apply { this[path] = updated }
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

}