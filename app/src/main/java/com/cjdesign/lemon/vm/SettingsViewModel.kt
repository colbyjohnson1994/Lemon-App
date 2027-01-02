package com.cjdesign.lemon.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.ColorPaletteId
import com.cjdesign.lemon.data.ThemeMode
import com.cjdesign.lemon.util.PathUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Settings screen logic: view/validate/save the LEMON instance URL and
 * test connectivity against it, plus appearance (theme mode + color palette).
 */
class SettingsViewModel : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = App.settings.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val colorPalette: StateFlow<ColorPaletteId> = App.settings.colorPalette
        .stateIn(viewModelScope, SharingStarted.Eagerly, ColorPaletteId.LEMON)

    /** Background update checks (daily WorkManager job); default on. */
    val autoCheckUpdates: StateFlow<Boolean> = App.settings.autoCheckUpdates
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { App.settings.setThemeMode(mode) }
    }

    fun setColorPalette(palette: ColorPaletteId) {
        viewModelScope.launch { App.settings.setColorPalette(palette) }
    }

    /** Stores the toggle and schedules/cancels the periodic check to match. */
    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            App.settings.setAutoCheckUpdates(enabled)
            UpdateCheckScheduler.sync(App.instance, enabled)
        }
    }

    sealed interface ConnectState {
        data object Idle : ConnectState
        data object Testing : ConnectState
        data class Ok(val summary: String) : ConnectState
        data class Failed(val message: String) : ConnectState
    }

    private val _connect = MutableStateFlow<ConnectState>(ConnectState.Idle)
    val connect: StateFlow<ConnectState> = _connect.asStateFlow()

    val currentUrl: StateFlow<String> = App.settings.baseUrl

    fun save(url: String, onSaved: () -> Unit) {
        viewModelScope.launch {
            runCatching { App.settings.setInstanceUrl(url) }
                .onSuccess {
                    _connect.value = ConnectState.Idle
                    onSaved()
                }
                .onFailure {
                    _connect.value = ConnectState.Failed(it.message ?: "Invalid URL")
                }
        }
    }

    /** Fetches the instance root and reports what was found. */
    fun testConnection(url: String = App.settings.baseUrl.value) {
        viewModelScope.launch {
            _connect.value = ConnectState.Testing
            val normalized = PathUtils.normalizeInstanceUrl(url)
            if (normalized == null) {
                _connect.value = ConnectState.Failed("'$url' doesn't look like a URL (try https://your-instance.example.com)")
                return@launch
            }
            val probeUrl = PathUtils.toUrl(normalized, "")
            val result = runCatching {
                val html = App.client.fetchCached(probeUrl)
                App.siteParser.parseDirectory(html, probeUrl)
            }
            result.fold(
                onSuccess = { dir ->
                    _connect.value = ConnectState.Ok(
                        "Connected. Home page loaded with ${dir.items.count { !it.isHeader }} makes available."
                    )
                },
                onFailure = { e ->
                    _connect.value = ConnectState.Failed(e.message ?: "Could not reach this instance")
                },
            )
        }
    }
}