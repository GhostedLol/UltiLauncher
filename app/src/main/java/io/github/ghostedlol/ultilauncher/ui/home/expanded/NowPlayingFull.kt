package io.github.ghostedlol.ultilauncher.ui.home.expanded

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.media.NowPlaying
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/**
 * Full-screen player for the Now Playing tile. Reads whatever the player app publishes through its
 * media session: artwork, title, artist, position and seeking, previous/next, its own custom actions
 * (shuffle, repeat, like… when it offers them), its queue, the phone's media volume, and a shortcut to
 * the system output picker. Lyrics only appear if an app puts them in its metadata (none are shown here).
 */
@Composable
fun NowPlayingFull(data: TileData, actions: TileActions, onClose: () -> Unit) {
    val playing = data.nowPlaying
    val type = LauncherTheme.type
    val tint = remember(playing?.art) { playing?.art?.let(::artworkTint) }
    val background = if (tint != null) lerp(LauncherColors.Background, tint, 0.32f) else LauncherColors.Background
    var showQueue by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(background)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(LineIcons.CHEVRON_DOWN, "Close player", onClose)
                Text(
                    "Now playing",
                    style = type.ui(14.sp, LauncherColors.TextMuted),
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
            }
            if (playing == null) {
                Text(
                    if (data.notificationAccess) "Nothing is playing" else "Allow notification access to control music here",
                    style = type.ui(15.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(top = 24.dp),
                )
                return@Column
            }
            val art = remember(playing.art) { playing.art?.asImageBitmap() }
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(LauncherColors.Input),
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) Image(art, contentDescription = "Album art", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else IconChip(LineIcons.MUSIC, LauncherColors.IconPink, size = 96.dp, iconSize = 48.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(playing.title, style = type.serif(24.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (playing.artist.isNotBlank()) Text(playing.artist, style = type.ui(15.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SeekBar(playing, actions.mediaSeek)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                RoundButton(LineIcons.SKIP_PREV, "Previous", actions.mediaPrevious, size = 52.dp)
                Box(
                    Modifier.size(68.dp).clip(CircleShape).background(LauncherColors.Accent)
                        .clickable(onClickLabel = if (playing.isPlaying) "Pause" else "Play", role = Role.Button, onClick = actions.mediaPlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(
                        if (playing.isPlaying) LineIcons.PAUSE else LineIcons.PLAY,
                        LauncherColors.OnAccent,
                        size = 28.dp,
                        filled = true,
                        contentDescription = if (playing.isPlaying) "Pause" else "Play",
                    )
                }
                RoundButton(LineIcons.SKIP_NEXT, "Next", actions.mediaNext, size = 52.dp)
            }
            if (playing.actions.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    playing.actions.take(4).forEach { action ->
                        Box(
                            Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(LauncherColors.Tile)
                                .clickable(onClickLabel = action.label, role = Role.Button) { actions.mediaCustomAction(action.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(action.label, style = type.ui(12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp))
                        }
                    }
                }
            }
            VolumeRow()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Output", Modifier.weight(1f)) { openOutputPicker(it) }
                PillButton("Open app", Modifier.weight(1f)) { actions.mediaOpen() }
                if (playing.queue.isNotEmpty()) PillButton(if (showQueue) "Hide queue" else "Queue", Modifier.weight(1f)) { showQueue = !showQueue }
            }
            if (showQueue) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    playing.queue.forEach { entry ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LauncherColors.Tile)
                                .clickable(role = Role.Button) { actions.mediaQueueItem(entry.id) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(entry.title, style = type.ui(13.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (entry.subtitle.isNotBlank()) Text(entry.subtitle, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Box(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SeekBar(playing: NowPlaying, onSeek: (Long) -> Unit) {
    val type = LauncherTheme.type
    var position by remember(playing.title) { mutableLongStateOf(playing.positionNow()) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    // Move the bar along while it plays; the app only reports the position when it changes.
    LaunchedEffect(playing) {
        position = playing.positionNow()
        while (true) {
            kotlinx.coroutines.delay(500)
            if (!dragging) position = playing.positionNow()
        }
    }
    val duration = playing.durationMs
    Column {
        if (duration > 0) {
            Slider(
                value = if (dragging) dragValue else (position.toFloat() / duration).coerceIn(0f, 1f),
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = {
                    dragging = false
                    if (playing.canSeek) onSeek((dragValue * duration).toLong())
                },
                enabled = playing.canSeek,
                colors = SliderDefaults.colors(
                    thumbColor = LauncherColors.Accent,
                    activeTrackColor = LauncherColors.Accent,
                    inactiveTrackColor = LauncherColors.Divider,
                    disabledThumbColor = LauncherColors.Accent,
                    disabledActiveTrackColor = LauncherColors.Accent,
                    disabledInactiveTrackColor = LauncherColors.Divider,
                ),
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text(clock(if (dragging) (dragValue * duration).toLong() else position), style = type.ui(11.sp, LauncherColors.TextMuted), modifier = Modifier.weight(1f))
                Text(clock(duration), style = type.ui(11.sp, LauncherColors.TextMuted))
            }
        } else {
            Text("Live or unknown length", style = type.ui(12.sp, LauncherColors.TextMuted))
        }
    }
}

@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var value by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LineIcon(LineIcons.MUSIC, LauncherColors.TextMuted, size = 16.dp)
        Slider(
            value = value,
            onValueChange = {
                value = it
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).toInt().coerceIn(0, max), 0)
            },
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = LauncherColors.Text,
                activeTrackColor = LauncherColors.Text,
                inactiveTrackColor = LauncherColors.Divider,
            ),
        )
    }
}

@Composable
private fun RoundButton(icon: String, label: String, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.Text, size = size * 0.42f, filled = icon == LineIcons.SKIP_PREV || icon == LineIcons.SKIP_NEXT, contentDescription = label)
    }
}

@Composable
private fun PillButton(label: String, modifier: Modifier, onClick: (Context) -> Unit) {
    val context = LocalContext.current
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(LauncherColors.Tile)
            .clickable(onClickLabel = label, role = Role.Button) { onClick(context) },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = LauncherTheme.type.ui(13.sp, LauncherColors.Text, FontWeight.Medium), maxLines = 1)
    }
}

/** The system volume panel, which carries the output (speaker, headphones, cast) picker. */
private fun openOutputPicker(context: Context) {
    runCatching { context.startActivity(Intent(Settings.Panel.ACTION_VOLUME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Average colour of the artwork, kept dark so text stays readable on the flat tinted background. */
internal fun artworkTint(bitmap: Bitmap): Color {
    val small = Bitmap.createScaledBitmap(bitmap, 16, 16, true)
    var r = 0L
    var g = 0L
    var b = 0L
    var n = 0
    for (x in 0 until 16) for (y in 0 until 16) {
        val p = small.getPixel(x, y)
        r += (p shr 16) and 0xFF
        g += (p shr 8) and 0xFF
        b += p and 0xFF
        n++
    }
    if (n == 0) return LauncherColors.Background
    return Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
}
