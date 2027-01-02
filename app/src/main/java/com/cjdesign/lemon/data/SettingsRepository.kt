package com.cjdesign.lemon.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cjdesign.lemon.util.PathUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Brand color palettes the user can pick in Settings (see ui/theme/Color.kt). */
enum class ColorPaletteId { LEMON, OCEAN, FOREST, BERRY }

private val Context.dataStore by preferencesDataStore(name = "lemon_settings")

/**
 * DataStore-backed app settings: theme mode and the LEMON instance (base
 * URL) the app talks to. [baseUrl] is mirrored into a StateFlow so any code
 * (Compose or not) can read the current value synchronously.
 */
class SettingsRepository(private val context: Context) {

    private val themeKey = stringPreferencesKey("theme_mode")
    private val instanceKey = stringPreferencesKey("instance_url")
    private val paletteKey = stringPreferencesKey("color_palette")
    private val autoCheckUpdatesKey = booleanPreferencesKey("auto_check_updates")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _baseUrl = MutableStateFlow(PathUtils.DEFAULT_BASE_URL)
    val baseUrl: StateFlow<String> = _baseUrl.asStateFlow()

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        when (prefs[themeKey]) {
            "light" -> ThemeMode.LIGHT
            "dark" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    val colorPalette: Flow<ColorPaletteId> = context.dataStore.data.map { prefs ->
        ColorPaletteId.entries.firstOrNull { it.name.equals(prefs[paletteKey], ignoreCase = true) }
            ?: ColorPaletteId.LEMON
    }

    /** Whether the app should check GitHub Releases in the background (default: on). */
    val autoCheckUpdates: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[autoCheckUpdatesKey] ?: true
    }

    init {
        scope.launch {
            context.dataStore.data
                .map { prefs -> PathUtils.normalizeInstanceUrl(prefs[instanceKey]) ?: PathUtils.DEFAULT_BASE_URL }
                .collect { _baseUrl.value = it }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[themeKey] = mode.name.lowercase()
        }
    }

    suspend fun setColorPalette(palette: ColorPaletteId) {
        context.dataStore.edit { prefs ->
            prefs[paletteKey] = palette.name.lowercase()
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[autoCheckUpdatesKey] = enabled
        }
    }

    /** Validates and stores a new instance URL. Throws when the URL is unusable. */
    suspend fun setInstanceUrl(url: String) {
        val normalized = PathUtils.normalizeInstanceUrl(url) ?: error("'$url' is not a valid URL")
        context.dataStore.edit { prefs ->
            prefs[instanceKey] = normalized
        }
        _baseUrl.value = normalized
    }
}