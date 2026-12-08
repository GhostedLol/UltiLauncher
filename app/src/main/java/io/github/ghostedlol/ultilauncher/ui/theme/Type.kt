package io.github.ghostedlol.ultilauncher.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Launcher-specific text styles, sized from the mockups (1 CSS px = 1 sp). */
@Immutable
data class LauncherTypography(
    val sansFamily: FontFamily,
    val serifFamily: FontFamily,
    val palette: LauncherPalette,
    val dayNumber: TextStyle,
    val dateLabel: TextStyle,
    val clock: TextStyle,
    val search: TextStyle,
)

fun launcherTypography(sans: FontFamily, serif: FontFamily, palette: LauncherPalette) = LauncherTypography(
    sansFamily = sans,
    serifFamily = serif,
    palette = palette,
    dayNumber = TextStyle(fontFamily = serif, fontSize = 60.sp, lineHeight = 60.sp, color = palette.accent),
    dateLabel = TextStyle(fontFamily = serif, fontSize = 20.sp, lineHeight = 24.sp, color = palette.text),
    clock = TextStyle(fontFamily = sans, fontSize = 15.sp, color = palette.textMuted),
    search = TextStyle(fontFamily = sans, fontSize = 15.sp, color = palette.placeholder),
)

fun materialTypography(sans: FontFamily, serif: FontFamily): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = serif),
        displayMedium = base.displayMedium.copy(fontFamily = serif),
        displaySmall = base.displaySmall.copy(fontFamily = serif),
        headlineLarge = base.headlineLarge.copy(fontFamily = serif),
        headlineMedium = base.headlineMedium.copy(fontFamily = serif),
        headlineSmall = base.headlineSmall.copy(fontFamily = serif),
        titleLarge = base.titleLarge.copy(fontFamily = sans),
        titleMedium = base.titleMedium.copy(fontFamily = sans, fontWeight = FontWeight.Medium),
        titleSmall = base.titleSmall.copy(fontFamily = sans, fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.copy(fontFamily = sans),
        bodyMedium = base.bodyMedium.copy(fontFamily = sans),
        bodySmall = base.bodySmall.copy(fontFamily = sans),
        labelLarge = base.labelLarge.copy(fontFamily = sans),
        labelMedium = base.labelMedium.copy(fontFamily = sans),
        labelSmall = base.labelSmall.copy(fontFamily = sans),
    )
}

val LocalLauncherTypography = staticCompositionLocalOf {
    launcherTypography(FontFamily.SansSerif, FontFamily.Serif, LauncherThemeChoice.Default.palette)
}

/** Inter at [size]sp: the mockups' default UI text. Colour defaults to the theme's text colour. */
fun LauncherTypography.ui(
    size: TextUnit,
    color: Color = palette.text,
    weight: FontWeight = FontWeight.Normal,
) = TextStyle(fontFamily = sansFamily, fontSize = size, color = color, fontWeight = weight)

/** Source Serif 4 at [size]sp. */
fun LauncherTypography.serif(
    size: TextUnit,
    color: Color = palette.text,
    lineHeight: TextUnit = TextUnit.Unspecified,
) = TextStyle(fontFamily = serifFamily, fontSize = size, color = color, lineHeight = lineHeight)
