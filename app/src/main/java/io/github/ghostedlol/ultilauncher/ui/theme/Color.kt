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
    /** Warm charcoal with a sage accent: soft, paper-like, flat surfaces. */
    Stone(
        "Stone",
        LauncherPalette(
            background = Color(0xFF232321), tile = Color(0xFF2E2E2B), input = Color(0xFF383835),
            inputBorder = Color(0xFF4A4943), divider = Color(0xFF3A3936), text = Color(0xFFFAF9F5),
            textMuted = Color(0xFFC2C0B6), placeholder = Color(0xFFA6A39A), searchPill = Color(0xFF2E2E2B),
            handle = Color(0xFF4A4943), iconMuted = Color(0xFFCFCCC2), iconLight = Color(0xFFE5E2D8),
            iconTile = Color(0xFF353431), accent = Color(0xFF9FCBA6), onAccent = Color(0xFF14201A),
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
    Forest(
        "Forest",
        LauncherPalette(
            background = Color(0xFF111A15), tile = Color(0xFF1A261F), input = Color(0xFF223027),
            inputBorder = Color(0xFF32443A), divider = Color(0xFF243229), text = Color(0xFFEAF3EC),
            textMuted = Color(0xFF9DB3A4), placeholder = Color(0xFF8CA394), searchPill = Color(0xFF1C2921),
            handle = Color(0xFF38503F), iconMuted = Color(0xFFBBCFC1), iconLight = Color(0xFFD3E3D8),
            iconTile = Color(0xFF223027), accent = Color(0xFF7FD6A0), onAccent = Color(0xFF0C1F14),
            offline = Color(0xFF55685B),
        ),
    ),
    Rose(
        "Rose",
        LauncherPalette(
            background = Color(0xFF1C1418), tile = Color(0xFF2A1E24), input = Color(0xFF34262D),
            inputBorder = Color(0xFF4A363F), divider = Color(0xFF362730), text = Color(0xFFF8ECF1),
            textMuted = Color(0xFFBBA3AE), placeholder = Color(0xFFA68E99), searchPill = Color(0xFF2B1F25),
            handle = Color(0xFF51394A), iconMuted = Color(0xFFD3BDC8), iconLight = Color(0xFFEBD6E0),
            iconTile = Color(0xFF34262D), accent = Color(0xFFF08FB4), onAccent = Color(0xFF2A0F1B),
            offline = Color(0xFF6E5A64),
        ),
    ),
    Ocean(
        "Ocean",
        LauncherPalette(
            background = Color(0xFF0E1A1D), tile = Color(0xFF16272B), input = Color(0xFF1E3338),
            inputBorder = Color(0xFF2D4950), divider = Color(0xFF203338), text = Color(0xFFE8F4F5),
            textMuted = Color(0xFF93B2B7), placeholder = Color(0xFF82A2A7), searchPill = Color(0xFF182A2E),
            handle = Color(0xFF30505A), iconMuted = Color(0xFFB4CFD3), iconLight = Color(0xFFD0E5E8),
            iconTile = Color(0xFF1E3338), accent = Color(0xFF63D2D6), onAccent = Color(0xFF062225),
            offline = Color(0xFF50696E),
        ),
    ),
    ;

    companion object {
        val Default = Stone
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: Default // the old "Claude" name falls back to Default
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
