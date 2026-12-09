package io.github.ghostedlol.ultilauncher.ui.shade

import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.ghostedlol.ultilauncher.capture.ScreenCapture
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.tiles.AccessPrompt
import io.github.ghostedlol.ultilauncher.ui.home.tiles.DismissButton
import io.github.ghostedlol.ultilauncher.ui.home.tiles.EmptyLine
import io.github.ghostedlol.ultilauncher.ui.home.tiles.NotificationRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** One quick toggle: accent when on, flat tile colour when off. See `data/quick/QuickSettings.kt` for what each can really do. */
@Composable
fun ToggleTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val kind = QuickKind.fromKey(config.setting(TileDefaults.KIND))
    val state = data.quick.toggle(kind)
    val bg = if (state.on) LauncherColors.Accent else LauncherColors.Tile
    val fg = if (state.on) LauncherColors.OnAccent else LauncherColors.Text
    val type = LauncherTheme.type
    val stateText = if (state.on) "On" else "Off"
    val mini = config.size == TileSize.Mini
    val roomy = config.size != TileSize.Toggle && !mini
    val haptics = LocalHaptics.current
    Box(
        modifier
            .clip(LauncherShapes.Tile)
            .background(bg)
            .clickable(onClickLabel = kind.label, role = Role.Switch) { haptics.toggle(!state.on); actions.quickToggle(kind) }
            .semantics { stateDescription = stateText; toggleableState = ToggleableState(state.on) },
    ) {
        if (mini) {
            // Icon over a one-word label: four of these fit across the shade.
            Column(
                Modifier.fillMaxSize().padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                LineIcon(ShadeIcons.forKind(kind), fg, size = 20.dp, strokeWidth = 1.8f)
                Text(
                    if (kind == QuickKind.Temperature && state.subtitle.isNotEmpty()) state.subtitle else kind.shortLabel,
                    style = type.ui(10.sp, fg.copy(alpha = 0.9f), FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        } else if (roomy) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                LineIcon(ShadeIcons.forKind(kind), fg, size = 24.dp, strokeWidth = 1.8f)
                Column {
                    Text(kind.label, style = type.ui(14.sp, fg, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (state.subtitle.isNotEmpty()) Text(state.subtitle, style = type.ui(12.sp, fg.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LineIcon(ShadeIcons.forKind(kind), fg, size = 20.dp, strokeWidth = 1.8f)
                Column(Modifier.weight(1f)) {
                    Text(kind.label, style = type.ui(14.sp, fg, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (state.subtitle.isNotEmpty()) Text(state.subtitle, style = type.ui(12.sp, fg.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Brightness slider. With "Modify system settings" granted it sets the real system brightness;
 * without it the host applies the level to the launcher's window, which only lasts while the shade
 * is open, and the tile says so.
 */
@Composable
fun BrightnessTile(data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    var level by remember { mutableFloatStateOf(data.quick.brightness) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(data.quick.brightness) { if (!dragging) level = data.quick.brightness }
    var widthPx by remember { mutableFloatStateOf(1f) }
    fun apply(x: Float) {
        level = (x / widthPx).coerceIn(0.02f, 1f)
        actions.setBrightness(level)
    }
    Box(
        modifier
            .clip(LauncherShapes.Tile)
            .background(LauncherColors.Tile)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) { detectTapGestures { apply(it.x) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; apply(it.x) },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    change.consume()
                    apply(change.position.x)
                }
            }
            .semantics {
                contentDescription = "Brightness"
                stateDescription = "${(level * 100).toInt()} percent"
                progressBarRangeInfo = ProgressBarRangeInfo(level, 0.02f..1f)
                setProgress { target -> apply(target * widthPx); true }
            },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(level).background(LauncherColors.Accent.copy(alpha = 0.30f)))
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LineIcon(ShadeIcons.BRIGHTNESS, LauncherColors.IconLight, size = 20.dp, strokeWidth = 1.8f)
            Text("${(level * 100).toInt()}%", style = type.ui(13.sp, LauncherColors.Text, FontWeight.Medium), modifier = Modifier.weight(1f))
            if (!data.quick.canWriteSettings) {
                Text(
                    "Only while open · Allow",
                    style = type.ui(12.sp, LauncherColors.Accent),
                    modifier = Modifier.clickable(onClickLabel = "Allow system brightness", role = Role.Button, onClick = actions.allowSystemBrightness),
                )
            }
        }
    }
}

/**
 * Ask Claude in one slim row: a text box that opens mini Claude with your message, plus a
 * screenshot button that hands a capture of the screen to the Claude app. No API key involved.
 */
@Composable
fun ClaudeBarTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    val haptics = LocalHaptics.current
    fun send() {
        if (text.isNotBlank()) haptics.perform(HapticEvent.Confirm)
        actions.askClaude(config, text.trim())
        text = ""
    }
    Box(modifier.clip(LauncherShapes.Tile).background(LauncherColors.Tile)) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.weight(1f).height(36.dp).clip(CircleShape).background(LauncherColors.Input).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text("Ask Claude", style = type.ui(14.sp, LauncherColors.Placeholder))
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        textStyle = type.ui(14.sp),
                        cursorBrush = SolidColor(LauncherColors.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Ask Claude" },
                    )
                }
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(LauncherColors.Accent)
                        .clickable(onClickLabel = "Send to Claude", role = Role.Button) { send() },
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(LineIcons.ARROW_UP, LauncherColors.OnAccent, size = 14.dp, strokeWidth = 2.4f, contentDescription = "Send to Claude")
                }
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(LauncherColors.Input)
                    .clickable(onClickLabel = "Screenshot to Claude", role = Role.Button) { ScreenCapture.start(context) },
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(ShadeIcons.SCREENSHOT, LauncherColors.IconLight, size = 17.dp, strokeWidth = 1.8f, contentDescription = "Screenshot to Claude")
            }
        }
    }
}

/** Shortcuts into launcher options and layout editing: one slim row of three buttons, or a list when taller. */
@Composable
fun LauncherOptionsTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    if (config.size == TileSize.Bar) {
        Row(
            modifier.clip(LauncherShapes.Tile).background(LauncherColors.Tile).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarAction(LineIcons.GRID, "Edit tiles", actions.editLayout, Modifier.weight(1f))
            BarAction(LineIcons.PALETTE, "Theme", actions.openOptions, Modifier.weight(1f))
            BarAction(LineIcons.SETTINGS, "Options", actions.openOptions, Modifier.weight(1f))
        }
        return
    }
    Box(modifier.clip(LauncherShapes.Tile).background(LauncherColors.Tile)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Launcher", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(bottom = 4.dp).semantics { heading() })
            OptionLine(LineIcons.GRID, "Edit tiles", "Move, resize and remove tiles here", "Edit", actions.editLayout)
            OptionLine(LineIcons.PALETTE, "Theme", data.themeName.ifEmpty { "Colours and fonts" }, "Change", actions.openOptions)
            OptionLine(LineIcons.SETTINGS, "All options", "Access, home sections, reset", "Open", actions.openOptions)
        }
    }
}

@Composable
private fun BarAction(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxHeight().clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 16.dp, strokeWidth = 1.7f)
        Text(label, style = LauncherTheme.type.ui(12.sp, LauncherColors.IconLight), maxLines = 1, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun OptionLine(icon: String, title: String, subtitle: String, action: String, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable(onClickLabel = title, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 18.dp, strokeWidth = 1.7f)
        Column(Modifier.weight(1f)) {
            Text(title, style = type.ui(14.sp), maxLines = 1)
            Text(subtitle, style = type.ui(11.sp, LauncherColors.Placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(action, style = type.ui(14.sp, LauncherColors.Accent))
    }
}

/** The notification list: a header with Clear all, then the latest notifications. */
@Composable
fun NotificationListTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val items = data.notifications
    val rows = if (config.size == TileSize.Large) 3 else 1
    Box(modifier.clip(LauncherShapes.Tile).background(LauncherColors.Tile)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifications", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.weight(1f).semantics { heading() })
                if (items.isNotEmpty()) {
                    Text(
                        "Clear all",
                        style = type.ui(12.sp, LauncherColors.Accent),
                        modifier = Modifier.clickable(role = Role.Button, onClick = actions.dismissAllNotifications),
                    )
                }
            }
            when {
                !data.notificationAccess -> AccessPrompt("See notifications here", actions)
                items.isEmpty() -> EmptyLine("You're all caught up")
                else -> {
                    items.take(rows).forEach { item ->
                        NotificationRow(item, data, actions, trailing = { DismissButton { actions.dismissNotification(item) } })
                    }
                    if (items.size > rows) {
                        Text("+${items.size - rows} more", style = type.ui(12.sp, LauncherColors.TextMuted))
                    }
                }
            }
        }
    }
}
