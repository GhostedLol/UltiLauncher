package io.github.ghostedlol.ultilauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.AppIconLoader
import io.github.ghostedlol.ultilauncher.data.settings.Look
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors

/** Provided by MainActivity; null in previews and screenshot tests (shows the placeholder). */
val LocalAppIconLoader = staticCompositionLocalOf<AppIconLoader?> { null }

/** Appearance options (icon shape, dots, wallpaper). Defaults in previews and tests. */
val LocalLook = staticCompositionLocalOf { Look() }

/** Package name → current notification count, for the dot on app icons. Empty in previews. */
val LocalAppBadges = staticCompositionLocalOf<Map<String, Int>> { emptyMap() }

/** The icon mask for [size], from the user's icon shape option. */
@Composable
fun appIconShape(size: Dp = 52.dp): Shape {
    val shape = LocalLook.current.iconShape
    return if (shape.radius >= 0.5f) CircleShape else RoundedCornerShape(size * shape.radius)
}

/**
 * App icon clipped to the chosen mask (squircle by default: radius 15 at 52dp). When the app has
 * notifications and dots are on, a small accent dot sits on the top-right corner.
 */
@Composable
fun AppIcon(entry: AppEntry, modifier: Modifier = Modifier, size: Dp = 52.dp, showBadge: Boolean = false) {
    val loader = LocalAppIconLoader.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    // Keyed on the app: a reused slot (lazy lists, reordering) must never keep the previous app's icon.
    var bitmap: ImageBitmap? by remember(entry.key, px, loader) { mutableStateOf(loader?.cached(entry, px)) }
    LaunchedEffect(entry.key, px, loader) {
        if (bitmap == null && loader != null) bitmap = loader.load(entry, px)
    }
    val shape = appIconShape(size)
    val look = LocalLook.current
    val count = if (showBadge && look.notificationDots) LocalAppBadges.current[entry.packageName] ?: 0 else 0
    Box(modifier.size(size)) {
        Box(Modifier.size(size).clip(shape).background(LauncherColors.IconTile)) {
            bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.size(size)) }
        }
        if (count > 0) {
            val dot = (size.value * 0.24f).coerceIn(8f, 14f).dp
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = dot / 4, y = -dot / 4)
                    .size(dot)
                    .border(2.dp, LauncherColors.Background, CircleShape)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(LauncherColors.Accent)
                    .semantics { contentDescription = if (count == 1) "1 notification" else "$count notifications" },
            )
        }
    }
}

/** Background for the home pages: clear when the wallpaper shows through, else the theme's. */
@Composable
fun pageBackground(): androidx.compose.ui.graphics.Color =
    if (LocalLook.current.wallpaper) androidx.compose.ui.graphics.Color.Transparent else LauncherColors.Background
