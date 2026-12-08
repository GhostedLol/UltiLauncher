package io.github.ghostedlol.ultilauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily

private val LauncherColorScheme = darkColorScheme(
    primary = LauncherColors.Accent,
    onPrimary = LauncherColors.OnAccent,
    secondary = LauncherColors.Accent,
    onSecondary = LauncherColors.OnAccent,
    tertiary = LauncherColors.Online,
    background = LauncherColors.Background,
    onBackground = LauncherColors.Text,
    surface = LauncherColors.Background,
    onSurface = LauncherColors.Text,
    surfaceVariant = LauncherColors.Tile,
    onSurfaceVariant = LauncherColors.TextMuted,
    surfaceContainer = LauncherColors.Tile,
    surfaceContainerHigh = LauncherColors.Input,
    outline = LauncherColors.InputBorder,
    outlineVariant = LauncherColors.Divider,
    error = LauncherColors.IconRed,
)

/** Dark-only theme. [sans] is Inter and [serif] Source Serif 4 when Google Fonts is available. */
@Composable
fun UltiLauncherTheme(
    sans: FontFamily = FontFamily.SansSerif,
    serif: FontFamily = FontFamily.Serif,
    content: @Composable () -> Unit,
) {
    val launcherType = remember(sans, serif) { launcherTypography(sans, serif) }
    val materialType = remember(sans, serif) { materialTypography(sans, serif) }
    CompositionLocalProvider(LocalLauncherTypography provides launcherType) {
        MaterialTheme(colorScheme = LauncherColorScheme, typography = materialType, content = content)
    }
}

object LauncherTheme {
    val type: LauncherTypography
        @Composable @ReadOnlyComposable
        get() = LocalLauncherTypography.current
}
