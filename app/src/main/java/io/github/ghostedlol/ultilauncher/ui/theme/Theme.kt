package io.github.ghostedlol.ultilauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily

private fun colorScheme(p: LauncherPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    secondary = p.accent,
    onSecondary = p.onAccent,
    tertiary = LauncherColors.Online,
    background = p.background,
    onBackground = p.text,
    surface = p.background,
    onSurface = p.text,
    surfaceVariant = p.tile,
    onSurfaceVariant = p.textMuted,
    surfaceContainerLowest = p.background,
    surfaceContainerLow = p.tile,
    surfaceContainer = p.tile,
    surfaceContainerHigh = p.input,
    surfaceContainerHighest = p.input,
    outline = p.inputBorder,
    outlineVariant = p.divider,
    error = LauncherColors.IconRed,
)

/** Dark-only theme. [sans] is Inter and [serif] Source Serif 4 when Google Fonts is available. */
@Composable
fun UltiLauncherTheme(
    theme: LauncherThemeChoice = LauncherThemeChoice.Default,
    sans: FontFamily = FontFamily.SansSerif,
    serif: FontFamily = FontFamily.Serif,
    content: @Composable () -> Unit,
) {
    val palette = theme.palette
    val launcherType = remember(sans, serif, palette) { launcherTypography(sans, serif, palette) }
    val materialType = remember(sans, serif) { materialTypography(sans, serif) }
    val scheme = remember(palette) { colorScheme(palette) }
    CompositionLocalProvider(
        LocalLauncherPalette provides palette,
        LocalLauncherTypography provides launcherType,
    ) {
        MaterialTheme(colorScheme = scheme, typography = materialType, content = content)
    }
}

object LauncherTheme {
    val type: LauncherTypography
        @Composable @ReadOnlyComposable
        get() = LocalLauncherTypography.current

    val palette: LauncherPalette
        @Composable @ReadOnlyComposable
        get() = LocalLauncherPalette.current
}
