package io.github.ghostedlol.ultilauncher.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Surface and text colours that change with the theme. */
@Immutable
data class LauncherPalette(
    val background: Color,
    val tile: Color,
    val input: Color,
    val inputBorder: Color,
    val divider: Color,
    val text: Color,
    val textMuted: Color,
    val placeholder: Color,
    val searchPill: Color,
    val handle: Color,
    val iconMuted: Color,
    val iconLight: Color,
    val iconTile: Color,
    val accent: Color,
    val onAccent: Color,
    val offline: Color,
)

/** Themes offered in Launcher options. */
enum class LauncherThemeChoice(val label: String, val palette: LauncherPalette) {
    /** Warm charcoal and terracotta, after the Claude desktop and phone apps. */
    Claude(
        "Claude",
        LauncherPalette(
            background = Color(0xFF262624), tile = Color(0xFF30302E), input = Color(0xFF383835),
            inputBorder = Color(0xFF4A4943), divider = Color(0xFF3A3936), text = Color(0xFFFAF9F5),
            textMuted = Color(0xFFC2C0B6), placeholder = Color(0xFFA6A39A), searchPill = Color(0xFF30302E),
            handle = Color(0xFF4A4943), iconMuted = Color(0xFFCFCCC2), iconLight = Color(0xFFE5E2D8),
            iconTile = Color(0xFF353431), accent = Color(0xFFE08B6D), onAccent = Color(0xFF1F1E1D),
            offline = Color(0xFF6B6A63),
        ),
    ),
    Purple(
        "Purple",
        LauncherPalette(
            background = Color(0xFF16121E), tile = Color(0xFF211A2D), input = Color(0xFF2A2239),
            inputBorder = Color(0xFF3B3050), divider = Color(0xFF2C2439), text = Color(0xFFEFEAF7),
            textMuted = Color(0xFFA79FBA), placeholder = Color(0xFF938AA9), searchPill = Color(0xFF231C30),
            handle = Color(0xFF42375A), iconMuted = Color(0xFFC5BCD8), iconLight = Color(0xFFDDD5EE),
            iconTile = Color(0xFF2B2339), accent = Color(0xFFB39CFF), onAccent = Color(0xFF1D1530),
            offline = Color(0xFF5D536E),
        ),
    ),
    Graphite(
        "Graphite",
        LauncherPalette(
            background = Color(0xFF1D1D1D), tile = Color(0xFF252525), input = Color(0xFF2B2B2B),
            inputBorder = Color(0xFF383838), divider = Color(0xFF2E2E2E), text = Color(0xFFECECEC),
            textMuted = Color(0xFF9A9A9A), placeholder = Color(0xFF929292), searchPill = Color(0xFF262626),
            handle = Color(0xFF3A3A3A), iconMuted = Color(0xFFBDBDBD), iconLight = Color(0xFFD4D4D4),
            iconTile = Color(0xFF2A2A2A), accent = Color(0xFFA78BFA), onAccent = Color(0xFF1D1530),
            offline = Color(0xFF5A5A5A),
        ),
    ),
    Midnight(
        "Midnight",
        LauncherPalette(
            background = Color(0xFF0F141B), tile = Color(0xFF18202B), input = Color(0xFF202A37),
            inputBorder = Color(0xFF2F3B4C), divider = Color(0xFF222C39), text = Color(0xFFE9EEF6),
            textMuted = Color(0xFF95A2B5), placeholder = Color(0xFF8793A6), searchPill = Color(0xFF1A2330),
            handle = Color(0xFF344152), iconMuted = Color(0xFFB7C2D2), iconLight = Color(0xFFD2DAE6),
            iconTile = Color(0xFF212B38), accent = Color(0xFF8DB6FA), onAccent = Color(0xFF0D1A2E),
            offline = Color(0xFF515D6E),
        ),
    ),
    Black(
        "Black",
        LauncherPalette(
            background = Color(0xFF000000), tile = Color(0xFF131116), input = Color(0xFF1C1921),
            inputBorder = Color(0xFF2C2733), divider = Color(0xFF1F1C24), text = Color(0xFFECECEC),
            textMuted = Color(0xFF9A96A1), placeholder = Color(0xFF85818D), searchPill = Color(0xFF15131A),
            handle = Color(0xFF34303B), iconMuted = Color(0xFFBDB9C4), iconLight = Color(0xFFD4D1DA),
            iconTile = Color(0xFF1C1921), accent = Color(0xFFA78BFA), onAccent = Color(0xFF1D1530),
            offline = Color(0xFF55515C),
        ),
    ),
    ;

    companion object {
        val Default = Claude
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: Default
    }
}

val LocalLauncherPalette = staticCompositionLocalOf { LauncherThemeChoice.Default.palette }

/**
 * Design tokens. Surface and text colours follow the current theme (read them inside
 * composition); icon hues and status colours are the same in every theme.
 */
object LauncherColors {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.background
    val Tile: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.tile
    val Input: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.input
    val InputBorder: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.inputBorder
    val Divider: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.divider
    val Text: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.text
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.textMuted
    val Placeholder: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.placeholder
    val SearchPill: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.searchPill
    val Handle: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.handle
    val IconMuted: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.iconMuted
    val IconLight: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.iconLight
    val IconTile: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.iconTile
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.onAccent
    val Offline: Color @Composable @ReadOnlyComposable get() = LocalLauncherPalette.current.offline

    val Online = Color(0xFF7FD3A8)
    val Down = Color(0xFFE57A7A)
    val IconBlue = Color(0xFF7AA2F7)
    val IconGreen = Color(0xFF6CC77A)
    val IconOrange = Color(0xFFE8925B)
    val IconPurple = Color(0xFFB39DF5)
    val IconRed = Color(0xFFE57A7A)
    val IconPink = Color(0xFFE88AB8)
    val IconYellow = Color(0xFFE8C35B)
    val IconTeal = Color(0xFF5BC8C0)
    val IconLightStatic = Color(0xFFB8B2C4)
}
