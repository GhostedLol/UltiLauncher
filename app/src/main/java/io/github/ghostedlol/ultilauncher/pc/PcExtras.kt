package io.github.ghostedlol.ultilauncher.pc

import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.notifications.LauncherNotificationListener
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

private const val MOONLIGHT = "com.limelight"

private fun openMoonlight(context: Context): String? {
    val pm = context.packageManager
    pm.getLaunchIntentForPackage(MOONLIGHT)?.let {
        context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return null
    }
    val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$MOONLIGHT")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching { context.startActivity(store) }.fold({ null }, { "Install Moonlight from the Play Store" })
}

/** Phase 7 rows of the PC link view: media, Open on PC, mirror, Control PC, notification mirroring. */
@Composable
fun PcExtras(online: Boolean, viewModel: PcExtrasViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val type = LauncherTheme.type
    val caps by viewModel.capabilities.collectAsStateWithLifecycle()
    val mirrorOn by viewModel.mirrorNotifications.collectAsStateWithLifecycle()
    val excluded by viewModel.excludedApps.collectAsStateWithLifecycle()
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf("") }
    var volume by remember { mutableFloatStateOf(0.5f) }
    var mirrorDialog by remember { mutableStateOf(false) }
    var excludeDialog by remember { mutableStateOf(false) }
    var port by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }

    fun has(cap: String) = cap in caps

    Section("Media")
    Panel {
        if (!has(Capability.MEDIA)) {
            Unavailable(online, "media controls")
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MediaButton(LineIcons.SKIP_PREV, "Previous", online) { viewModel.media(MediaAction.Previous) }
                MediaButton(LineIcons.PLAY, "Play or pause", online) { viewModel.media(MediaAction.PlayPause) }
                MediaButton(LineIcons.SKIP_NEXT, "Next", online) { viewModel.media(MediaAction.Next) }
                MediaButton(LineIcons.CHEVRON_DOWN, "Volume down", online) { viewModel.media(MediaAction.VolumeDown) }
                MediaButton(LineIcons.CHEVRON_UP, "Volume up", online) { viewModel.media(MediaAction.VolumeUp) }
                MediaButton(LineIcons.CLOSE, "Mute", online) { viewModel.media(MediaAction.Mute) }
            }
            Text("Volume", style = type.ui(11.sp, LauncherColors.TextMuted), modifier = Modifier.padding(top = 10.dp))
            Slider(
                value = volume,
                onValueChange = { volume = it },
                onValueChangeFinished = { viewModel.setVolume((volume * 100).toInt()) },
                enabled = online,
                colors = SliderDefaults.colors(
                    thumbColor = LauncherColors.Accent,
                    activeTrackColor = LauncherColors.Accent,
                    inactiveTrackColor = LauncherColors.Divider,
                ),
                modifier = Modifier.semantics { contentDescription = "PC volume" },
            )
            Text(
                "The slider sets the exact volume (needs the pycaw package in the companion); the buttons work everywhere.",
                style = type.ui(11.sp, LauncherColors.Placeholder),
            )
        }
    }

    Section("Open on PC")
    Panel {
        if (!has(Capability.OPEN_URL)) {
            Unavailable(online, "Open on PC")
        } else {
            Box(
                Modifier.fillMaxWidth().clip(LauncherShapes.Input).background(LauncherColors.Input).padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (url.isEmpty()) Text("https://...", style = type.ui(14.sp, LauncherColors.Placeholder))
                BasicTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    textStyle = type.ui(14.sp),
                    cursorBrush = SolidColor(LauncherColors.Accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Link to open on the PC" },
                )
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Paste", LineIcons.CLIPBOARD, true, Modifier.weight(1f)) { url = readPhoneClipboard(context).orEmpty().trim() }
                ActionButton("Open on PC", LineIcons.OPEN_EXTERNAL, online && url.isNotBlank(), Modifier.weight(1f)) { viewModel.openUrl(url) }
            }
            Text(
                "Tip: share any link from a browser and pick UltiLauncher PC.",
                style = type.ui(11.sp, LauncherColors.Placeholder),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    Section("Screen")
    Panel {
        ActionButton("Mirror phone on PC", LineIcons.PHONE, online && has(Capability.SCRCPY), Modifier.fillMaxWidth()) { mirrorDialog = true }
        if (!has(Capability.SCRCPY)) {
            Text(
                if (online) "scrcpy was not found on the PC. See docs/setup.md, Mirror phone." else "Connect to the PC to use this.",
                style = type.ui(11.sp, LauncherColors.Placeholder),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        ActionButton("Control PC (Moonlight)", LineIcons.MONITOR, true, Modifier.fillMaxWidth().padding(top = 8.dp)) {
            openMoonlight(context)?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        }
        Text(
            if (context.packageManager.getLaunchIntentForPackage(MOONLIGHT) != null) {
                "Moonlight connects to Sunshine on the PC. Setup is in docs/setup.md."
            } else {
                "Moonlight isn't installed: this opens its Play Store page. The PC needs Sunshine (docs/setup.md)."
            },
            style = type.ui(11.sp, LauncherColors.Placeholder),
            modifier = Modifier.padding(top = 8.dp),
        )
    }

    Section("Notifications")
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mirror notifications to PC", style = type.ui(14.sp))
                Text(
                    "Shows new phone notifications as Windows toasts. Off by default; ongoing and silent ones are skipped.",
                    style = type.ui(11.sp, LauncherColors.TextMuted),
                )
            }
            Switch(
                checked = mirrorOn,
                onCheckedChange = { viewModel.setMirrorNotifications(it) },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = LauncherColors.Accent,
                    checkedThumbColor = LauncherColors.OnAccent,
                    uncheckedTrackColor = LauncherColors.Input,
                    uncheckedThumbColor = LauncherColors.IconMuted,
                    uncheckedBorderColor = LauncherColors.Input,
                ),
                modifier = Modifier.semantics { contentDescription = "Mirror notifications to PC" },
            )
        }
        if (mirrorOn) {
            if (!LauncherNotificationListener.hasAccess(context)) {
                Text(
                    "Needs notification access. Grant it to read notifications.",
                    style = type.ui(12.sp, LauncherColors.Accent),
                    modifier = Modifier
                        .clickable(role = Role.Button) {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        .padding(top = 8.dp, bottom = 4.dp),
                )
            }
            if (!has(Capability.NOTIFICATIONS)) {
                Text(
                    "The companion on the PC can't show toasts (Windows only, needs the windows-toasts package).",
                    style = type.ui(11.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                if (excluded.isEmpty()) "Exclude apps" else "Exclude apps (${excluded.size} excluded)",
                style = type.ui(13.sp, LauncherColors.Accent),
                modifier = Modifier.clickable(role = Role.Button) { excludeDialog = true }.padding(top = 8.dp, bottom = 4.dp),
            )
        }
    }

    if (mirrorDialog) {
        AlertDialog(
            onDismissRequest = { mirrorDialog = false },
            containerColor = LauncherColors.Tile,
            title = { Text("Mirror phone on PC", style = type.ui(16.sp, weight = FontWeight.SemiBold)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Turn on Developer options, Wireless debugging on this phone (Android 11+, same Wi-Fi as the PC) " +
                            "and pair the PC once with `adb pair`. Then enter the port shown on the Wireless debugging screen, " +
                            "or leave it empty to let the PC discover it.",
                        style = type.ui(12.sp, LauncherColors.TextMuted),
                    )
                    Box(Modifier.fillMaxWidth().clip(LauncherShapes.Input).background(LauncherColors.Input).padding(12.dp)) {
                        if (port.isEmpty()) Text("Port (optional)", style = type.ui(14.sp, LauncherColors.Placeholder))
                        BasicTextField(
                            value = port,
                            onValueChange = { port = it.filter(Char::isDigit).take(5) },
                            singleLine = true,
                            textStyle = type.ui(14.sp),
                            cursorBrush = SolidColor(LauncherColors.Accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Wireless debugging port" },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mirrorDialog = false; viewModel.startMirror(port.toIntOrNull()) }) { Text("Start", color = LauncherColors.Accent) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { mirrorDialog = false; viewModel.stopMirror() }) { Text("Stop mirroring", color = LauncherColors.TextMuted) }
                    TextButton(onClick = { mirrorDialog = false }) { Text("Cancel", color = LauncherColors.TextMuted) }
                }
            },
        )
    }
    if (excludeDialog) {
        AlertDialog(
            onDismissRequest = { excludeDialog = false },
            containerColor = LauncherColors.Tile,
            title = { Text("Exclude apps", style = type.ui(16.sp, weight = FontWeight.SemiBold)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(apps, key = { it.packageName }) { app ->
                        val off = app.packageName in excluded
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { toggleableState = ToggleableState(off) }
                                .clickable(role = Role.Checkbox) { viewModel.setExcluded(app.packageName, !off) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(app.label, style = type.ui(14.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (off) "Excluded" else "Mirrored", style = type.ui(12.sp, if (off) LauncherColors.Down else LauncherColors.TextMuted))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { excludeDialog = false }) { Text("Done", color = LauncherColors.Accent) } },
        )
    }
}

@Composable
private fun Unavailable(online: Boolean, what: String) {
    Text(
        if (online) "This PC's companion doesn't offer $what yet. Update the companion on the PC." else "Connect to the PC to use $what.",
        style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted),
    )
}

@Composable
private fun MediaButton(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(LauncherShapes.Input)
            .background(LauncherColors.Input)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.Accent, size = 18.dp, contentDescription = label)
    }
}
