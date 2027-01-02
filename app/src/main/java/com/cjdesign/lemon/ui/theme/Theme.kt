package com.cjdesign.lemon.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.cjdesign.lemon.App
import com.cjdesign.lemon.data.ColorPaletteId
import com.cjdesign.lemon.data.ThemeMode

// Brand palettes from Color.kt, modeled on the LEMON site's own colors.
// Dynamic (wallpaper) color was dropped so the app keeps its identity on
// every device instead of adopting the system theme colors on Android 12+.
// The active palette is a Settings choice (DataStore-persisted).

private fun SchemeRoles.toLightScheme() = lightColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = onSecondary,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = onTertiary,
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    background = background,
    onBackground = onBackground,
    surface = surface,
    onSurface = onSurface,
    surfaceVariant = surfaceVariant,
    onSurfaceVariant = onSurfaceVariant,
    outline = outline,
    outlineVariant = outlineVariant,
)

private fun SchemeRoles.toDarkScheme() = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = onSecondary,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = onTertiary,
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    background = background,
    onBackground = onBackground,
    surface = surface,
    onSurface = onSurface,
    surfaceVariant = surfaceVariant,
    onSurfaceVariant = onSurfaceVariant,
    outline = outline,
    outlineVariant = outlineVariant,
)

@Composable
fun LemonTheme(content: @Composable () -> Unit) {
    val themeMode by App.settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
    val paletteId by App.settings.colorPalette.collectAsState(initial = ColorPaletteId.LEMON)

    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val palette = paletteFor(paletteId)
    MaterialTheme(
        colorScheme = if (darkTheme) palette.dark.toDarkScheme() else palette.light.toLightScheme(),
        content = content,
    )
}