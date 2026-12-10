package io.github.ghostedlol.ultilauncher.pc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Reads the phone clipboard as text (null when empty). Call from a user action while in the foreground. */
fun readPhoneClipboard(context: Context): String? {
    val cm = context.getSystemService(ClipboardManager::class.java)
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotEmpty() }
}

fun writePhoneClipboard(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("PC clipboard", text))
}

private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

/** Opens Google Code Scanner. No camera permission is needed: the scanner runs inside Play services. */
private fun scanQr(context: Context, onResult: (String?) -> Unit, onError: (String) -> Unit) {
    // Any failure (no Play services, scanner module missing, odd context) becomes a message, never a crash.
    try {
        var host = context
        while (host is android.content.ContextWrapper && host !is android.app.Activity) host = host.baseContext
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(host, options).startScan()
            .addOnSuccessListener { runCatching { onResult(it.rawValue) }.onFailure { onError("Pairing failed: ${it.message ?: "unknown error"}") } }
            .addOnCanceledListener { }
            .addOnFailureListener { onError("Couldn't open the QR scanner (it needs Google Play services)") }
    } catch (e: Throwable) {
        onError("Couldn't open the QR scanner (it needs Google Play services)")
    }
}

/**
 * Full PC link view body (status, clipboard, files, power, pairing). Lives under the Frame
 * of the expanded tile; it brings its own ViewModel so the host only has to call it.
 */
@Composable
fun PcLinkContent(modifier: Modifier = Modifier, viewModel: PcLinkViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val link by viewModel.link.collectAsStateWithLifecycle()
    val pairing by viewModel.pairing.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val queued by viewModel.queued.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf<PowerAction?>(null) }
    var confirmUnpair by remember { mutableStateOf(false) }
    val type = LauncherTheme.type

    LifecycleResumeEffect(Unit) {
        viewModel.setPolling(true)
        viewModel.refreshQueue()
        onPauseOrDispose { viewModel.setPolling(false) }
    }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.upload(it) }

    // Android 17 blocks LAN connections (to the companion) until this is granted; ask once the view opens.
    val localNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            localNetwork.launch(LOCAL_NETWORK_PERMISSION)
        }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        StatusCard(link)

        if (pairing == null) {
            Section("Pair a PC")
            Panel {
                Text(
                    "Install the UltiLauncher companion on your Windows PC, open it from the tray (Pair phone) " +
                        "and scan the code. It stays on your home network: no cloud relay.",
                    style = type.ui(13.sp, LauncherColors.TextMuted),
                )
                Row(Modifier.padding(top = 12.dp)) {
                    AccentButton("Pair PC") {
                        scanQr(context, viewModel::pairFromQr, viewModel::scanFailed)
                    }
                }
            }
        } else {
            val online = link is PcLinkState.Online
            Section("Clipboard")
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Send to PC", LineIcons.ARROW_UP, enabled = online, modifier = Modifier.weight(1f)) {
                        viewModel.sendClipboard(readPhoneClipboard(context))
                    }
                    ActionButton("Get from PC", LineIcons.CLIPBOARD, enabled = online, modifier = Modifier.weight(1f)) {
                        viewModel.fetchClipboard { text ->
                            writePhoneClipboard(context, text)
                            Toast.makeText(context, "Copied from the PC", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            Section("Files")
            Panel {
                ActionButton("Send files to PC", LineIcons.SEND, enabled = online, modifier = Modifier.fillMaxWidth()) {
                    picker.launch(arrayOf("*/*"))
                }
                progress?.let { p ->
                    Column(Modifier.padding(top = 10.dp)) {
                        Text(
                            "${p.name}" + if (p.count > 1) " (${p.index + 1} of ${p.count})" else "",
                            style = type.ui(12.sp, LauncherColors.TextMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        LinearProgressIndicator(
                            progress = { if (p.total > 0) (p.sent.toFloat() / p.total).coerceIn(0f, 1f) else 0f },
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp),
                            color = LauncherColors.Accent,
                            trackColor = LauncherColors.Divider,
                        )
                    }
                }
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("From the PC", style = type.ui(12.sp, LauncherColors.TextMuted), modifier = Modifier.weight(1f))
                    Text(
                        "Refresh",
                        style = type.ui(12.sp, LauncherColors.Accent),
                        modifier = Modifier.clickable(onClickLabel = "Refresh the list", role = Role.Button) { viewModel.refreshQueue() }.padding(4.dp),
                    )
                }
                when {
                    queued == null -> Text("Nothing loaded yet", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 4.dp))
                    queued.orEmpty().isEmpty() -> Text(
                        "No files waiting. Use \"Send file to phone\" in the PC's tray menu.",
                        style = type.ui(13.sp, LauncherColors.Placeholder),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    else -> queued.orEmpty().forEach { file ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(file.name, style = type.ui(13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatBytes(file.size), style = type.ui(11.sp, LauncherColors.TextMuted))
                            }
                            AccentPill("Save", { viewModel.receive(file) })
                        }
                    }
                }
            }

            Section("Power")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PowerAction.entries.forEach { action ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(LauncherShapes.Input)
                            .background(LauncherColors.Tile)
                            .alpha(if (online) 1f else 0.4f)
                            .clickable(enabled = online, onClickLabel = action.label, role = Role.Button) { confirm = action },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(action.label, style = type.ui(12.sp, weight = FontWeight.Medium))
                    }
                }
            }
            Text(
                "PC off? Wake-on-LAN turns it on from here (same network, needs BIOS and adapter settings).",
                style = type.ui(11.sp, LauncherColors.TextMuted),
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(Modifier.padding(top = 8.dp)) {
                AccentPill("Wake PC", { viewModel.wake() })
            }

            PcExtras(online)

            Row(Modifier.padding(top = 18.dp, bottom = 24.dp)) {
                Text(
                    "Unpair this PC",
                    style = type.ui(13.sp, LauncherColors.Down),
                    modifier = Modifier.clickable(onClickLabel = "Unpair this PC", role = Role.Button) { confirmUnpair = true }.padding(vertical = 8.dp),
                )
            }
        }
    }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = LauncherColors.Tile,
            title = { Text(action.label, style = type.ui(16.sp, weight = FontWeight.SemiBold)) },
            text = { Text(action.prompt, style = type.ui(13.sp, LauncherColors.TextMuted)) },
            confirmButton = {
                TextButton(onClick = { confirm = null; viewModel.power(action) }) { Text(action.label, color = LauncherColors.Accent) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel", color = LauncherColors.TextMuted) } },
        )
    }
    if (confirmUnpair) {
        AlertDialog(
            onDismissRequest = { confirmUnpair = false },
            containerColor = LauncherColors.Tile,
            title = { Text("Unpair", style = type.ui(16.sp, weight = FontWeight.SemiBold)) },
            text = {
                Text(
                    "This forgets the PC on this phone. To fully revoke access, also revoke the phone in the companion's tray menu.",
                    style = type.ui(13.sp, LauncherColors.TextMuted),
                )
            },
            confirmButton = { TextButton(onClick = { confirmUnpair = false; viewModel.unpair() }) { Text("Unpair", color = LauncherColors.Down) } },
            dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text("Cancel", color = LauncherColors.TextMuted) } },
        )
    }
}

@Composable
private fun StatusCard(link: PcLinkState) {
    val type = LauncherTheme.type
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconChip(LineIcons.MONITOR, LauncherColors.Accent, size = 44.dp, iconSize = 22.dp)
            Column(Modifier.weight(1f)) {
                val name = when (link) {
                    PcLinkState.NotPaired -> "No PC paired"
                    is PcLinkState.Checking -> link.name
                    is PcLinkState.Online -> link.name
                    is PcLinkState.Offline -> link.name
                }
                Text(name, style = type.serif(22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val (color, text) = when (link) {
                        PcLinkState.NotPaired -> LauncherColors.Offline to "Not paired"
                        is PcLinkState.Checking -> LauncherColors.Offline to "Checking..."
                        is PcLinkState.Online -> LauncherColors.Online to "Online · ${link.pingMs} ms"
                        is PcLinkState.Offline -> LauncherColors.Offline to "Offline"
                    }
                    Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                    Text(text, style = type.ui(12.sp, LauncherColors.TextMuted))
                }
            }
        }
        if (link is PcLinkState.Offline) {
            Text(link.reason, style = type.ui(12.sp, LauncherColors.TextMuted), modifier = Modifier.padding(top = 8.dp))
        }
        if (link is PcLinkState.Online && link.status != null) {
            val s = link.status
            val drive = s.tightestDrive
            val gpuTemp = s.gpu?.temperatureC
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Stat("CPU", "${s.cpuPercent.toInt()}%", (s.cpuPercent / 100).toFloat(), Modifier.weight(1f))
                    Stat(
                        "GPU",
                        gpuTemp?.let { "${it.toInt()}°C" } ?: "none",
                        (gpuTemp ?: 0.0).let { (it / 100).toFloat() },
                        Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Stat("RAM", "${s.ramPercent.toInt()}%", (s.ramPercent / 100).toFloat(), Modifier.weight(1f))
                    Stat(
                        drive?.let { "Storage ${it.mount.trimEnd('\\', '/').ifEmpty { "/" }}" } ?: "Storage",
                        drive?.let { "${formatBytes(it.freeBytes)} free" } ?: "none",
                        drive?.let { 1f - it.freeBytes.toFloat() / it.totalBytes } ?: 0f,
                        Modifier.weight(1f),
                        color = LauncherColors.IconBlue,
                    )
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, fraction: Float, modifier: Modifier = Modifier, color: Color = LauncherColors.Accent) {
    val type = LauncherTheme.type
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = type.ui(11.sp, LauncherColors.TextMuted), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = type.ui(15.sp, weight = FontWeight.SemiBold), maxLines = 1)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = color,
            trackColor = LauncherColors.Divider,
        )
    }
}

@Composable
internal fun Section(text: String) {
    Text(
        text,
        style = LauncherTheme.type.ui(13.sp, LauncherColors.Placeholder),
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
internal fun Panel(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(LauncherShapes.Tile).background(LauncherColors.Tile).padding(16.dp),
        content = content,
    )
}

@Composable
private fun AccentButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .height(40.dp)
            .clip(LauncherShapes.Pill)
            .background(LauncherColors.Accent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = LauncherTheme.type.ui(13.sp, LauncherColors.OnAccent, FontWeight.SemiBold))
    }
}

@Composable
internal fun ActionButton(text: String, icon: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(48.dp)
            .clip(LauncherShapes.Input)
            .background(LauncherColors.Input)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClickLabel = text, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        LineIcon(icon, LauncherColors.Accent, size = 18.dp)
        Text(text, style = LauncherTheme.type.ui(13.sp, weight = FontWeight.Medium), maxLines = 1)
    }
}
