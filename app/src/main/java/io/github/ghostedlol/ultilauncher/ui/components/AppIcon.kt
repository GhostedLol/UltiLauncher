package io.github.ghostedlol.ultilauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.AppIconLoader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors

/** Provided by MainActivity; null in previews and screenshot tests (shows the placeholder). */
val LocalAppIconLoader = staticCompositionLocalOf<AppIconLoader?> { null }

/** App icon clipped to the launcher's squircle (radius 15 at 52dp, scaled for other sizes). */
@Composable
fun AppIcon(entry: AppEntry, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val loader = LocalAppIconLoader.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    // Keyed on the app: a reused slot (lazy lists, reordering) must never keep the previous app's icon.
    var bitmap: ImageBitmap? by remember(entry.key, px, loader) { mutableStateOf(loader?.cached(entry, px)) }
    LaunchedEffect(entry.key, px, loader) {
        if (bitmap == null && loader != null) bitmap = loader.load(entry, px)
    }
    val shape = RoundedCornerShape(size * (15f / 52f))
    Box(modifier.size(size).clip(shape).background(LauncherColors.IconTile)) {
        bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.size(size)) }
    }
}
