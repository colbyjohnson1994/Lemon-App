package com.cjdesign.lemon.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Brand color palettes, one per [com.cjdesign.lemon.data.ColorPaletteId].
 *
 * Each palette is a pair of [SchemeRoles] (light + dark) covering the 20
 * roles the app actually styles with; error colors come from the Material 3
 * defaults. The default LEMON palette is modeled on the LEMON site's own
 * colors: amber accent on near-black in dark mode, burnt amber on warm paper
 * in light mode, with a lemon-olive tertiary as a nod to the app's name.
 */
data class SchemeRoles(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
)

data class ColorPalette(
    val id: com.cjdesign.lemon.data.ColorPaletteId,
    val label: String,
    /** Short swatch colors for the picker UI (accent + supporting tone). */
    val swatchPrimary: Color,
    val swatchTertiary: Color,
    val light: SchemeRoles,
    val dark: SchemeRoles,
)

// ---------------------------------------------------------------------------
// LEMON (default): burnt amber on warm paper / amber on site near-black.
// ---------------------------------------------------------------------------
val LemonLight = SchemeRoles(
    primary = Color(0xFFB45309),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC2),
    onPrimaryContainer = Color(0xFF3B1A00),
    secondary = Color(0xFF77593E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF7DFC6),
    onSecondaryContainer = Color(0xFF2C1A05),
    tertiary = Color(0xFF5A6B00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE4EFA6),
    onTertiaryContainer = Color(0xFF1B2100),
    background = Color(0xFFFFFBF5),
    onBackground = Color(0xFF201A14),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF201A14),
    surfaceVariant = Color(0xFFF1E0D1),
    onSurfaceVariant = Color(0xFF51443A),
    outline = Color(0xFF857466),
    outlineVariant = Color(0xFFD5C3B4),
)

val LemonDark = SchemeRoles(
    primary = Color(0xFFFFB86B),
    onPrimary = Color(0xFF4D2600),
    primaryContainer = Color(0xFF6E3900),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Color(0xFFE5C19E),
    onSecondary = Color(0xFF412D10),
    secondaryContainer = Color(0xFF5A4327),
    onSecondaryContainer = Color(0xFFF7E0C3),
    tertiary = Color(0xFFC2CE36),
    onTertiary = Color(0xFF2C3300),
    tertiaryContainer = Color(0xFF465100),
    onTertiaryContainer = Color(0xFFDEEC99),
    background = Color(0xFF0D0D0D),
    onBackground = Color(0xFFE8E8E8),
    surface = Color(0xFF141414),
    onSurface = Color(0xFFE8E8E8),
    surfaceVariant = Color(0xFF3B332B),
    onSurfaceVariant = Color(0xFFD8C2B0),
    outline = Color(0xFF9C8F85),
    outlineVariant = Color(0xFF4E443C),
)

// ---------------------------------------------------------------------------
// OCEAN: calm blue with a seafoam tertiary.
// ---------------------------------------------------------------------------
val OceanLight = SchemeRoles(
    primary = Color(0xFF1A66C2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5E3FF),
    onPrimaryContainer = Color(0xFF001B3F),
    secondary = Color(0xFF545F71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8E3F8),
    onSecondaryContainer = Color(0xFF111C2B),
    tertiary = Color(0xFF356560),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFB8EBE4),
    onTertiaryContainer = Color(0xFF00201E),
    background = Color(0xFFFBFCFF),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFBFCFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFE0E2EC),
    onSurfaceVariant = Color(0xFF44474E),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
)

val OceanDark = SchemeRoles(
    primary = Color(0xFFA4C9FF),
    onPrimary = Color(0xFF00305F),
    primaryContainer = Color(0xFF004787),
    onPrimaryContainer = Color(0xFFD5E3FF),
    secondary = Color(0xFFBCC7DB),
    onSecondary = Color(0xFF263141),
    secondaryContainer = Color(0xFF3C4858),
    onSecondaryContainer = Color(0xFFD8E3F8),
    tertiary = Color(0xFF9ECFC8),
    onTertiary = Color(0xFF003733),
    tertiaryContainer = Color(0xFF1C4E49),
    onTertiaryContainer = Color(0xFFB8EBE4),
    background = Color(0xFF111418),
    onBackground = Color(0xFFE1E2E5),
    surface = Color(0xFF191C20),
    onSurface = Color(0xFFE1E2E5),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474E),
)

// ---------------------------------------------------------------------------
// FOREST: deep green with a moss tertiary.
// ---------------------------------------------------------------------------
val ForestLight = SchemeRoles(
    primary = Color(0xFF2F6B33),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB3F0B0),
    onPrimaryContainer = Color(0xFF002204),
    secondary = Color(0xFF52634F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5E8CF),
    onSecondaryContainer = Color(0xFF101F10),
    tertiary = Color(0xFF556232),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDCE8B4),
    onTertiaryContainer = Color(0xFF161E00),
    background = Color(0xFFFBFDF6),
    onBackground = Color(0xFF1A1C19),
    surface = Color(0xFFFBFDF6),
    onSurface = Color(0xFF1A1C19),
    surfaceVariant = Color(0xFFE1E4D9),
    onSurfaceVariant = Color(0xFF444841),
    outline = Color(0xFF757870),
    outlineVariant = Color(0xFFC5C8BE),
)

val ForestDark = SchemeRoles(
    primary = Color(0xFF98D99C),
    onPrimary = Color(0xFF00390B),
    primaryContainer = Color(0xFF16501F),
    onPrimaryContainer = Color(0xFFB3F0B0),
    secondary = Color(0xFFBACCB4),
    onSecondary = Color(0xFF253422),
    secondaryContainer = Color(0xFF3B4B38),
    onSecondaryContainer = Color(0xFFD5E8CF),
    tertiary = Color(0xFFBCCCA9),
    onTertiary = Color(0xFF283009),
    tertiaryContainer = Color(0xFF3E4A1D),
    onTertiaryContainer = Color(0xFFDCE8B4),
    background = Color(0xFF11140F),
    onBackground = Color(0xFFE1E4DD),
    surface = Color(0xFF191C17),
    onSurface = Color(0xFFE1E4DD),
    surfaceVariant = Color(0xFF444841),
    onSurfaceVariant = Color(0xFFC5C8BE),
    outline = Color(0xFF8F9289),
    outlineVariant = Color(0xFF444841),
)

// ---------------------------------------------------------------------------
// BERRY: plum with a warm gold tertiary.
// ---------------------------------------------------------------------------
val BerryLight = SchemeRoles(
    primary = Color(0xFF8F4D63),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3B081F),
    secondary = Color(0xFF6F5660),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFAD9E4),
    onSecondaryContainer = Color(0xFF28141D),
    tertiary = Color(0xFF8B5000),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC1),
    onTertiaryContainer = Color(0xFF2E1500),
    background = Color(0xFFFFFBFF),
    onBackground = Color(0xFF201A1C),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF201A1C),
    surfaceVariant = Color(0xFFF0DFE4),
    onSurfaceVariant = Color(0xFF4F4448),
    outline = Color(0xFF817478),
    outlineVariant = Color(0xFFD2C3C7),
)

val BerryDark = SchemeRoles(
    primary = Color(0xFFF2B2C4),
    onPrimary = Color(0xFF54143B),
    primaryContainer = Color(0xFF72364C),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Color(0xFFDCC0CA),
    onSecondary = Color(0xFF3E2831),
    secondaryContainer = Color(0xFF553F48),
    onSecondaryContainer = Color(0xFFFAD9E4),
    tertiary = Color(0xFFF7BA7A),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6A3C00),
    onTertiaryContainer = Color(0xFFFFDCC1),
    background = Color(0xFF1A1114),
    onBackground = Color(0xFFEBE0E3),
    surface = Color(0xFF22191C),
    onSurface = Color(0xFFEBE0E3),
    surfaceVariant = Color(0xFF4F4448),
    onSurfaceVariant = Color(0xFFD2C3C7),
    outline = Color(0xFF9D8E92),
    outlineVariant = Color(0xFF4F4448),
)

/** All palettes in picker order. */
val Palettes: List<ColorPalette> = listOf(
    ColorPalette(
        id = com.cjdesign.lemon.data.ColorPaletteId.LEMON,
        label = "Lemon",
        swatchPrimary = LemonLight.primary,
        swatchTertiary = LemonLight.tertiary,
        light = LemonLight,
        dark = LemonDark,
    ),
    ColorPalette(
        id = com.cjdesign.lemon.data.ColorPaletteId.OCEAN,
        label = "Ocean",
        swatchPrimary = OceanLight.primary,
        swatchTertiary = OceanLight.tertiary,
        light = OceanLight,
        dark = OceanDark,
    ),
    ColorPalette(
        id = com.cjdesign.lemon.data.ColorPaletteId.FOREST,
        label = "Forest",
        swatchPrimary = ForestLight.primary,
        swatchTertiary = ForestLight.tertiary,
        light = ForestLight,
        dark = ForestDark,
    ),
    ColorPalette(
        id = com.cjdesign.lemon.data.ColorPaletteId.BERRY,
        label = "Berry",
        swatchPrimary = BerryLight.primary,
        swatchTertiary = BerryLight.tertiary,
        light = BerryLight,
        dark = BerryDark,
    ),
)

fun paletteFor(id: com.cjdesign.lemon.data.ColorPaletteId): ColorPalette =
    Palettes.firstOrNull { it.id == id } ?: Palettes.first()