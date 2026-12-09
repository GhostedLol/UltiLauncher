package io.github.ghostedlol.ultilauncher.pc.remote

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.pc.ActionButton
import io.github.ghostedlol.ultilauncher.pc.Capability
import io.github.ghostedlol.ultilauncher.pc.MouseButton
import io.github.ghostedlol.ultilauncher.pc.PcEntry
import io.github.ghostedlol.ultilauncher.pc.PcLinkContent
import io.github.ghostedlol.ultilauncher.pc.PcLinkState
import io.github.ghostedlol.ultilauncher.pc.RemoteKey
import io.github.ghostedlol.ultilauncher.pc.formatBytes
import io.github.ghostedlol.ultilauncher.pc.readPhoneClipboard
import io.github.ghostedlol.ultilauncher.pc.writePhoneClipboard
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlin.math.max

/** A browser tab that can be sent to the PC. */
data class SendableTab(val title: String, val url: String)

private enum class RemotePane(val label: String) { Touchpad("Touchpad"), Files("Files"), Apps("Apps"), Screen("Screen"), More("More") }

/**
 * The PC remote, pulled down from the For you page: quick actions (wake, files, note, tab,
 * clipboard), then a touchpad with keyboard, the PC's files, its Start-menu apps, screenshots
 * and the full PC link view. A swipe up on the header or Back closes it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PcRemoteScreen(
    onClose: () -> Unit,
    openTabs: List<SendableTab>,
    modifier: Modifier = Modifier,
    viewModel: PcRemoteViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val type = LauncherTheme.type
    val link by viewModel.link.collectAsStateWithLifecycle()
    val caps by viewModel.capabilities.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    var pane by rememberSaveable { mutableStateOf(RemotePane.Touchpad) }
    var noteOpen by remember { mutableStateOf(false) }
    var linkOpen by remember { mutableStateOf(false) }
    val online = link is PcLinkState.Online
    val close by rememberUpdatedState(onClose)

    DisposableEffect(Unit) {
        viewModel.start()
        onDispose { viewModel.stop() }
    }
    LaunchedEffect(Unit) { viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
    BackHandler(onBack = onClose)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.upload(it) }

    Column(
        modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding(),
    ) {
        // Header: a swipe up anywhere on it closes the remote.
        var pull by remember { mutableFloatStateOf(0f) }
        Column(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { pull = 0f },
                        onVerticalDrag = { change, dy -> change.consume(); pull += dy },
                        onDragEnd = { if (pull < -60.dp.toPx()) close(); pull = 0f },
                        onDragCancel = { pull = 0f },
                    )
                }
                .graphicsLayer { translationY = pull.coerceAtMost(0f) / 3 }
                .padding(horizontal = 16.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 36.dp, height = 4.dp).clip(CircleShape).background(LauncherColors.Handle))
            }
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pcName(link), style = type.serif(26.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(if (online) LauncherColors.Online else LauncherColors.Offline))
                        Text(statusLine(link), style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1)
                    }
                }
                RoundButton(LineIcons.CHEVRON_UP, "Close PC remote", onClick = onClose)
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickAction(LineIcons.BULB, "Wake", enabled = link !is PcLinkState.NotPaired) { viewModel.wake() }
                QuickAction(LineIcons.SEND, "Send files", enabled = online) { picker.launch(arrayOf("*/*")) }
                QuickAction(LineIcons.PENCIL, "Note", enabled = online && Capability.NOTES in caps) { noteOpen = true }
                QuickAction(LineIcons.GLOBE, "Send tab", enabled = online) { linkOpen = true }
                QuickAction(LineIcons.ARROW_UP, "Clipboard", enabled = online) { viewModel.clipboardToPc(readPhoneClipboard(context)) }
                QuickAction(LineIcons.CLIPBOARD, "Get clipboard", enabled = online) {
                    viewModel.clipboardFromPc { writePhoneClipboard(context, it); Toast.makeText(context, "Copied from the PC", Toast.LENGTH_SHORT).show() }
                }
            }
            progress?.let { p ->
                LinearProgressIndicator(
                    progress = { if (p.total > 0) (p.sent.toFloat() / p.total).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(3.dp),
                    color = LauncherColors.Accent,
                    trackColor = LauncherColors.Divider,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp).clip(LauncherShapes.Pill).background(LauncherColors.Tile).padding(3.dp),
            ) {
                RemotePane.entries.forEach { p ->
                    val selected = p == pane
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(LauncherShapes.Pill)
                            .background(if (selected) LauncherColors.Accent.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable(role = Role.Tab, onClickLabel = p.label) { pane = p },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            p.label,
                            style = type.ui(12.sp, if (selected) LauncherColors.Accent else LauncherColors.TextMuted, if (selected) FontWeight.SemiBold else FontWeight.Normal),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                link is PcLinkState.NotPaired && pane != RemotePane.More -> NotPaired { pane = RemotePane.More }
                else -> when (pane) {
                    RemotePane.Touchpad -> TouchpadPane(viewModel, enabled = online && Capability.INPUT in caps, online)
                    RemotePane.Files -> FilesPane(viewModel, online && Capability.BROWSE in caps, online) { picker.launch(arrayOf("*/*")) }
                    RemotePane.Apps -> AppsPane(viewModel, online && Capability.APPS in caps, online)
                    RemotePane.Screen -> ScreenPane(viewModel, online && Capability.SCREENSHOT in caps, online)
                    RemotePane.More -> PcLinkContent()
                }
            }
        }
    }

    if (noteOpen) NoteDialog(onDismiss = { noteOpen = false }) { title, text, open ->
        noteOpen = false
        viewModel.sendNote(title, text, open)
    }
    if (linkOpen) LinkDialog(openTabs, onDismiss = { linkOpen = false }) { url ->
        linkOpen = false
        viewModel.sendLink(url)
    }
}

private fun pcName(link: PcLinkState) = when (link) {
    PcLinkState.NotPaired -> "PC remote"
    is PcLinkState.Checking -> link.name
    is PcLinkState.Online -> link.name
    is PcLinkState.Offline -> link.name
}

private fun statusLine(link: PcLinkState) = when (link) {
    PcLinkState.NotPaired -> "No PC paired"
    is PcLinkState.Checking -> "Checking..."
    is PcLinkState.Online -> "Online · ${link.pingMs} ms" + (link.status?.let { " · CPU ${it.cpuPercent.toInt()}%" } ?: "")
    is PcLinkState.Offline -> "Offline · tap Wake to turn it on"
}

@Composable
private fun NotPaired(onPair: () -> Unit) {
    val type = LauncherTheme.type
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        LineIcon(LineIcons.MONITOR, LauncherColors.Accent, size = 40.dp)
        Text("Pair your PC first", style = type.serif(22.sp), modifier = Modifier.padding(top = 12.dp))
        Text(
            "Install the companion on Windows, then scan its QR code under More.",
            style = type.ui(13.sp, LauncherColors.TextMuted),
            modifier = Modifier.padding(top = 6.dp),
        )
        Box(Modifier.padding(top = 16.dp)) { ActionButton("Pair PC", LineIcons.MONITOR, enabled = true, onClick = onPair) }
    }
}

@Composable
private fun Unsupported(online: Boolean, what: String) {
    val type = LauncherTheme.type
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            if (!online) "The PC is offline. Wake it or check that it's on the same network." else "Update the PC companion to use $what.",
            style = type.ui(13.sp, LauncherColors.TextMuted),
        )
    }
}

// --- Touchpad --------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TouchpadPane(viewModel: PcRemoteViewModel, enabled: Boolean, online: Boolean) {
    if (!enabled) return Unsupported(online, "the touchpad")
    val type = LauncherTheme.type
    var typed by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(LauncherShapes.Tile)
                .background(LauncherColors.Tile)
                .border(1.dp, Color.White.copy(alpha = 0.06f), LauncherShapes.Tile)
                .semantics { contentDescription = "Touchpad. Drag to move, tap to click, two fingers to scroll or right-click." }
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var fingers = 1
                        var travelled = Offset.Zero
                        var moving = false
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            fingers = max(fingers, pressed.size)
                            if (pressed.size >= 2) {
                                val dy = pressed.map { it.positionChange().y }.average().toFloat()
                                travelled += Offset(0f, dy)
                                if (moving || !PcRemoteViewModel.isTap(travelled.x, travelled.y, slop)) {
                                    moving = true
                                    viewModel.scrollBy(dy)
                                }
                            } else if (pressed.size == 1 && fingers == 1) {
                                val delta = pressed[0].positionChange()
                                travelled += delta
                                if (moving || !PcRemoteViewModel.isTap(travelled.x, travelled.y, slop)) {
                                    moving = true
                                    viewModel.move(delta.x, delta.y)
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        if (!moving) viewModel.click(if (fingers >= 2) MouseButton.Right else MouseButton.Left)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Drag to move · tap to click\nTwo fingers: scroll, or tap for right-click",
                style = type.ui(12.sp, LauncherColors.Placeholder),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PadButton("Left", Modifier.weight(1f)) { viewModel.click(MouseButton.Left) }
            PadButton("Double", Modifier.weight(1f)) { viewModel.click(MouseButton.Left, double = true) }
            PadButton("Right", Modifier.weight(1f)) { viewModel.click(MouseButton.Right) }
        }
        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(LauncherShapes.Pill).background(LauncherColors.Input).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (typed.isEmpty()) Text("Type on the PC", style = type.ui(14.sp, LauncherColors.Placeholder))
                BasicTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    singleLine = true,
                    textStyle = type.ui(14.sp),
                    cursorBrush = SolidColor(LauncherColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { viewModel.type(typed); typed = "" }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Text to type on the PC" },
                )
            }
            RoundButton(LineIcons.SEND, "Type it") { viewModel.type(typed); typed = "" }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RemoteKey.entries.forEach { key -> KeyChip(key.label) { viewModel.key(key) } }
        }
    }
}

@Composable
private fun PadButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(LauncherShapes.Input).background(LauncherColors.Tile).clickable(role = Role.Button, onClickLabel = "$label click", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = LauncherTheme.type.ui(13.sp, weight = FontWeight.Medium))
    }
}

@Composable
private fun KeyChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier.height(34.dp).clip(LauncherShapes.Pill).background(LauncherColors.Tile).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = LauncherTheme.type.ui(12.sp, LauncherColors.Text))
    }
}

// --- Files -----------------------------------------------------------------------------------

@Composable
private fun FilesPane(viewModel: PcRemoteViewModel, enabled: Boolean, online: Boolean, onSend: () -> Unit) {
    if (!enabled) return Unsupported(online, "the file browser")
    val type = LauncherTheme.type
    val folder by viewModel.folder.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf<PcEntry?>(null) }
    LaunchedEffect(Unit) { if (viewModel.folder.value == null) viewModel.browse(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val parent = folder?.parent
            RoundButton(LineIcons.ARROW_LEFT, "Up a folder", enabled = parent != null) { viewModel.browse(parent) }
            Text(
                folder?.path?.ifEmpty { "This PC" } ?: "Loading...",
                style = type.ui(13.sp, LauncherColors.TextMuted),
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
                modifier = Modifier.weight(1f),
            )
            RoundButton(LineIcons.REFRESH, "Refresh") { viewModel.browse(folder?.path) }
            RoundButton(LineIcons.SEND, "Send files to the PC", onClick = onSend)
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = LauncherColors.Accent, trackColor = LauncherColors.Divider)
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.weight(1f)) {
            items(folder?.entries.orEmpty(), key = { it.path }) { entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(LauncherShapes.Input)
                        .clickable(role = Role.Button, onClickLabel = if (entry.isDir) "Open ${entry.name}" else "Download ${entry.name}") {
                            if (entry.isDir) viewModel.browse(entry.path) else confirm = entry
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LineIcon(if (entry.isDir) LineIcons.FOLDER else LineIcons.FILE, if (entry.isDir) LauncherColors.IconYellow else LauncherColors.IconLightStatic, size = 20.dp)
                    Column(Modifier.weight(1f)) {
                        Text(entry.name, style = type.ui(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!entry.isDir) Text(formatBytes(entry.size), style = type.ui(11.sp, LauncherColors.TextMuted))
                    }
                    if (entry.isDir) LineIcon(LineIcons.CHEVRON_RIGHT, LauncherColors.Placeholder, size = 14.dp)
                }
            }
            if (folder != null && folder?.entries.isNullOrEmpty() && !loading) {
                item { Text("This folder is empty", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(8.dp)) }
            }
        }
    }
    confirm?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = LauncherColors.Tile,
            title = { Text("Download to phone?", style = type.ui(16.sp, weight = FontWeight.SemiBold)) },
            text = { Text("${entry.name} (${formatBytes(entry.size)}) goes to Downloads/UltiLauncher.", style = type.ui(13.sp, LauncherColors.TextMuted)) },
            confirmButton = { TextButton(onClick = { confirm = null; viewModel.download(entry) }) { Text("Download", color = LauncherColors.Accent) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel", color = LauncherColors.TextMuted) } },
        )
    }
}

// --- Apps ------------------------------------------------------------------------------------

@Composable
private fun AppsPane(viewModel: PcRemoteViewModel, enabled: Boolean, online: Boolean) {
    if (!enabled) return Unsupported(online, "PC apps")
    val type = LauncherTheme.type
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { viewModel.loadApps() }
    val shown = remember(apps, filter) { apps.orEmpty().filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(LauncherShapes.Pill).background(LauncherColors.SearchPill).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LineIcon(LineIcons.SEARCH, LauncherColors.Placeholder, size = 16.dp)
            Box(Modifier.weight(1f)) {
                if (filter.isEmpty()) Text("Find a PC app", style = type.ui(14.sp, LauncherColors.Placeholder))
                BasicTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    singleLine = true,
                    textStyle = type.ui(14.sp),
                    cursorBrush = SolidColor(LauncherColors.Accent),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Find a PC app" },
                )
            }
            RoundButton(LineIcons.REFRESH, "Reload apps") { viewModel.loadApps(force = true) }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp).height(2.dp), color = LauncherColors.Accent, trackColor = LauncherColors.Divider)
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.weight(1f)) {
            items(shown, key = { it.id }) { app ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(LauncherShapes.Input)
                        .clickable(role = Role.Button, onClickLabel = "Open ${app.name} on the PC") { viewModel.launch(app) }
                        .padding(horizontal = 8.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(LauncherColors.Accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(app.name.take(1).uppercase(), style = type.ui(14.sp, LauncherColors.Accent, FontWeight.SemiBold))
                    }
                    Text(app.name, style = type.ui(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    LineIcon(LineIcons.OPEN_EXTERNAL, LauncherColors.Placeholder, size = 14.dp)
                }
            }
            if (apps != null && shown.isEmpty()) {
                item { Text("No apps found", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(8.dp)) }
            }
        }
    }
}

// --- Screenshot ------------------------------------------------------------------------------

@Composable
private fun ScreenPane(viewModel: PcRemoteViewModel, enabled: Boolean, online: Boolean) {
    if (!enabled) return Unsupported(online, "screenshots")
    val type = LauncherTheme.type
    val shot by viewModel.screenshot.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    var live by remember { mutableStateOf(viewModel.liveScreen) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoom = rememberTransformableState { z, pan, _ ->
        scale = (scale * z).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    LaunchedEffect(Unit) { if (viewModel.screenshot.value == null) viewModel.takeScreenshot() }
    DisposableEffect(Unit) { onDispose { viewModel.setLiveScreen(false) } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(LauncherShapes.Tile).background(Color.Black).transformable(zoom),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = shot
            if (bitmap != null) {
                val image = remember(bitmap) { bitmap.asImageBitmap() }
                Image(
                    image,
                    contentDescription = "Screenshot of the PC",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
                )
            } else {
                Text(if (loading) "Taking a screenshot..." else "No screenshot yet", style = type.ui(13.sp, LauncherColors.Placeholder))
            }
        }
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Take", LineIcons.CAMERA, enabled = !loading, modifier = Modifier.weight(1f)) { viewModel.takeScreenshot() }
            ActionButton(if (live) "Stop live" else "Live", LineIcons.REFRESH, enabled = true, modifier = Modifier.weight(1f)) {
                live = !live
                viewModel.setLiveScreen(live)
            }
            ActionButton("Save", LineIcons.ARROW_UP, enabled = shot != null, modifier = Modifier.weight(1f)) { viewModel.saveScreenshot() }
        }
    }
}

// --- Dialogs and small parts -----------------------------------------------------------------

@Composable
private fun NoteDialog(onDismiss: () -> Unit, onSend: (String, String, Boolean) -> Unit) {
    val type = LauncherTheme.type
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LauncherColors.Tile,
        title = { Text("Note to PC", style = type.ui(16.sp, weight = FontWeight.SemiBold)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InputBox(title, { title = it }, "Title (optional)", singleLine = true)
                InputBox(text, { text = it }, "Write your note", singleLine = false, modifier = Modifier.height(140.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(role = Role.Checkbox) { open = !open }) {
                    Checkbox(open, { open = it }, colors = CheckboxDefaults.colors(checkedColor = LauncherColors.Accent))
                    Text("Open it on the PC", style = type.ui(13.sp))
                }
                Text("Saved in Documents/UltiLauncher Notes.", style = type.ui(11.sp, LauncherColors.TextMuted))
            }
        },
        confirmButton = { TextButton(onClick = { onSend(title, text, open) }) { Text("Send", color = LauncherColors.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = LauncherColors.TextMuted) } },
    )
}

@Composable
private fun LinkDialog(tabs: List<SendableTab>, onDismiss: () -> Unit, onSend: (String) -> Unit) {
    val type = LauncherTheme.type
    val context = LocalContext.current
    var url by remember { mutableStateOf(io.github.ghostedlol.ultilauncher.pc.PcUrl.firstIn(readPhoneClipboard(context)).orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LauncherColors.Tile,
        title = { Text("Open a tab on the PC", style = type.ui(16.sp, weight = FontWeight.SemiBold)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InputBox(url, { url = it }, "https://...", singleLine = true)
                if (tabs.isNotEmpty()) {
                    Text("Your open tabs", style = type.ui(12.sp, LauncherColors.TextMuted), modifier = Modifier.padding(top = 6.dp))
                    tabs.forEach { tab ->
                        Row(
                            Modifier.fillMaxWidth().clip(LauncherShapes.Input).clickable(role = Role.Button, onClickLabel = "Send ${tab.title}") { onSend(tab.url) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LineIcon(LineIcons.GLOBE, LauncherColors.IconBlue, size = 16.dp)
                            Column(Modifier.weight(1f)) {
                                Text(tab.title, style = type.ui(13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tab.url, style = type.ui(11.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSend(url) }) { Text("Open on PC", color = LauncherColors.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = LauncherColors.TextMuted) } },
    )
}

@Composable
private fun InputBox(value: String, onChange: (String) -> Unit, hint: String, singleLine: Boolean, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Box(modifier.fillMaxWidth().clip(LauncherShapes.Input).background(LauncherColors.Input).padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (value.isEmpty()) Text(hint, style = type.ui(14.sp, LauncherColors.Placeholder))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = type.ui(14.sp),
            cursorBrush = SolidColor(LauncherColors.Accent),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
        )
    }
}

@Composable
private fun QuickAction(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(72.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(LauncherShapes.Input)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(LauncherColors.Tile),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(icon, LauncherColors.Accent, size = 20.dp)
        }
        Text(label, style = LauncherTheme.type.ui(11.sp, LauncherColors.TextMuted), maxLines = 1)
    }
}

@Composable
private fun RoundButton(icon: String, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconMuted, size = 18.dp, contentDescription = label)
    }
}
