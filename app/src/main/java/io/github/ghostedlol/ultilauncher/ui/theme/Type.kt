package io.github.ghostedlol.ultilauncher.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Launcher-specific text styles, sized from the mockups (1 CSS px = 1 sp). */
@Immutable
data class LauncherTypography(
    val sansFamily: FontFamily,
    val serifFamily: FontFamily,
    val dayNumber: TextStyle,
    val dateLabel: TextStyle,
    val clock: TextStyle,
    val search: TextStyle,
    val tab: TextStyle,
    val body: TextStyle,
    val caption: TextStyle,
)

fun launcherTypography(sans: FontFamily, serif: FontFamily) = LauncherTypography(
    sansFamily = sans,
    serifFamily = serif,
    dayNumber = TextStyle(fontFamily = serif, fontSize = 60.sp, lineHeight = 60.sp, color = LauncherColors.Accent),
    dateLabel = TextStyle(fontFamily = serif, fontSize = 20.sp, lineHeight = 24.sp, color = LauncherColors.Text),
    clock = TextStyle(fontFamily = sans, fontSize = 15.sp, color = LauncherColors.TextMuted),
    search = TextStyle(fontFamily = sans, fontSize = 15.sp, color = LauncherColors.Placeholder),
    tab = TextStyle(fontFamily = sans, fontSize = 14.sp, color = LauncherColors.Text),
    body = TextStyle(fontFamily = sans, fontSize = 14.sp, color = LauncherColors.Text),
    caption = TextStyle(fontFamily = sans, fontSize = 12.sp, color = LauncherColors.Placeholder),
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
    launcherTypography(FontFamily.SansSerif, FontFamily.Serif)
}

/** Inter at [size]sp: the mockups' default UI text. */
fun LauncherTypography.ui(
    size: TextUnit,
    color: Color = LauncherColors.Text,
    weight: FontWeight = FontWeight.Normal,
) = TextStyle(fontFamily = sansFamily, fontSize = size, color = color, fontWeight = weight)

/** Source Serif 4 at [size]sp. */
fun LauncherTypography.serif(size: TextUnit, color: Color = LauncherColors.Text, lineHeight: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = serifFamily, fontSize = size, color = color, lineHeight = lineHeight)
