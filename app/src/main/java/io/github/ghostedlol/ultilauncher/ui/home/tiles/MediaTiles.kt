package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.media.NowPlaying
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.system.Packages
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Streaming apps, most common first; any other app sorted into Video follows. */
val videoPackages = listOf(
    Packages.YOUTUBE_REVANCED, Packages.YOUTUBE, "com.netflix.mediaclient", "com.crunchyroll.crunchyroid",
    "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus", "com.wbd.stream", "com.hulu.plus",
    "tv.twitch.android.app", "com.plexapp.android", "com.cbs.app", "com.apple.atve.android.appletv",
    "com.google.android.apps.youtube.music", "com.spotify.music",
)

/** The shortcut packages the user picked for a Video or Microsoft tile, in order (empty: automatic). */
fun TileConfig.shortcutPackages(): List<String> =
    setting(io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults.SHORTCUTS)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

fun TileData.videoApps(config: TileConfig? = null): List<AppEntry> {
    val picked = config?.shortcutPackages().orEmpty()
    if (picked.isNotEmpty()) return picked.mapNotNull { app(it) }
    // Stock YouTube is hidden when ReVanced is installed (it usually can't be uninstalled).
    val revanced = app(Packages.YOUTUBE_REVANCED) != null
    val known = videoPackages.filterNot { revanced && it == Packages.YOUTUBE }.mapNotNull { app(it) }
    val others = apps.filter { it.category == AppCategory.Video && it.packageName !in videoPackages }
    return known + others
}

/** YouTube, Netflix, Crunchyroll… whichever are installed. */
@Composable
fun VideoTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val apps = data.videoApps(config)
    val type = LauncherTheme.type
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
            TileHeader("Video", LineIcons.TV, LauncherColors.IconRed)
            Spacer(Modifier.weight(1f))
            if (apps.isEmpty()) {
                Text(
                    "No video apps yet · Find some",
                    style = type.ui(13.sp, LauncherColors.Accent),
                    modifier = Modifier.clickable(role = Role.Button) { actions.openUrl("market://search?q=video%20streaming&c=apps") },
                )
            } else {
                val count = if (config.size == TileSize.Small) 3 else 5
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    apps.take(count).forEach { app ->
                        Column(
                            Modifier.width(if (config.size == TileSize.Small) 44.dp else 60.dp)
                                .clickable(onClickLabel = "Open ${app.label}", role = Role.Button) { actions.launch(app) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AppIcon(app, size = if (config.size == TileSize.Small) 38.dp else 44.dp)
                            if (config.size != TileSize.Small) {
                                Text(app.label, style = type.ui(10.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Whatever is playing, with controls. */
@Composable
fun NowPlayingTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val playing = data.nowPlaying
    val type = LauncherTheme.type
    val wide = config.size == TileSize.Wide
    Tile(modifier) {
        when {
            !data.notificationAccess -> Column(Modifier.fillMaxSize().padding(14.dp)) {
                TileHeader("Now playing", LineIcons.MUSIC, LauncherColors.IconPink)
                Spacer(Modifier.weight(1f))
                AccessPrompt("Control music here", actions, compact = !wide)
            }
            playing == null -> Column(Modifier.fillMaxSize().padding(14.dp)) {
                TileHeader("Now playing", LineIcons.MUSIC, LauncherColors.IconPink)
                Spacer(Modifier.weight(1f))
                Text("Nothing playing", style = type.ui(13.sp, LauncherColors.TextMuted))
            }
            wide -> Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Artwork(playing, 100.dp) { actions.expand(config) }
                Column(Modifier.weight(1f)) {
                    TrackText(playing)
                    Spacer(Modifier.size(10.dp))
                    Controls(playing, actions)
                }
            }
            else -> Column(Modifier.fillMaxSize().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Artwork(playing, 40.dp) { actions.expand(config) }
                    Column(Modifier.weight(1f)) { TrackText(playing) }
                }
                Spacer(Modifier.weight(1f))
                Controls(playing, actions)
            }
        }
    }
}

@Composable
private fun Artwork(playing: NowPlaying, size: Dp, onClick: () -> Unit) {
    val art = remember(playing.art) { playing.art?.asImageBitmap() }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.18f)).background(LauncherColors.Input)
            .clickable(onClickLabel = "Open player", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(art, contentDescription = "Album art", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            IconChip(LineIcons.MUSIC, LauncherColors.IconPink, size = size * 0.6f, iconSize = size * 0.32f)
        }
    }
}

@Composable
private fun TrackText(playing: NowPlaying) {
    val type = LauncherTheme.type
    Text(playing.title, style = type.ui(13.sp, weight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (playing.artist.isNotBlank()) {
        Text(playing.artist, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Controls(playing: NowPlaying, actions: TileActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        ControlButton(LineIcons.SKIP_PREV, "Previous", actions.mediaPrevious)
        Box(
            Modifier.size(38.dp).clip(CircleShape).background(LauncherColors.Accent)
                .clickable(onClickLabel = if (playing.isPlaying) "Pause" else "Play", role = Role.Button, onClick = actions.mediaPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(if (playing.isPlaying) LineIcons.PAUSE else LineIcons.PLAY, LauncherColors.OnAccent, size = 16.dp, filled = true, contentDescription = if (playing.isPlaying) "Pause" else "Play")
        }
        ControlButton(LineIcons.SKIP_NEXT, "Next", actions.mediaNext)
    }
}

@Composable
private fun ControlButton(icon: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 16.dp, filled = true, contentDescription = label)
    }
}
