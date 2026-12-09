package io.github.ghostedlol.ultilauncher.pc

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherFonts
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import javax.inject.Inject

/** Claude Code sessions running on the paired PC: list, live output, stop. */
@AndroidEntryPoint
class CodeSessionsActivity : ComponentActivity() {
    @Inject lateinit var fonts: LauncherFonts

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            UltiLauncherTheme(theme = LauncherThemeChoice.Default, sans = fonts.sans, serif = fonts.serif) {
                CodeSessionsScreen(onExit = { finish() })
            }
        }
    }

    companion object {
        fun open(context: Context) {
            context.startActivity(Intent(context, CodeSessionsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

@Composable
fun CodeSessionsScreen(onExit: () -> Unit, viewModel: CodeSessionsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val link by viewModel.link.collectAsStateWithLifecycle()
    val tile by viewModel.tile.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val type = LauncherTheme.type

    LifecycleResumeEffect(Unit) {
        viewModel.startListPolling()
        onPauseOrDispose { viewModel.stopPolling() }
    }
    LaunchedEffect(Unit) { viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
    BackHandler(enabled = selected != null) { viewModel.close() }

    Column(Modifier.fillMaxSize().background(LauncherColors.Background).systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(48.dp).clickable(onClickLabel = "Back", role = Role.Button) { if (selected != null) viewModel.close() else onExit() },
                contentAlignment = Alignment.Center,
            ) { LineIcon(LineIcons.ARROW_LEFT, LauncherColors.IconLight, size = 22.dp, contentDescription = "Back") }
            Text(selected?.title ?: "Code sessions", style = type.serif(22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        val current = selected
        when {
            current != null -> SessionDetail(current, output, onStop = { viewModel.stop(current) })
            link is PcLinkState.NotPaired -> Empty("No PC paired. Open PC link in the launcher to pair one.")
            tile.supported == false -> Empty(
                "This PC's companion doesn't offer Claude Code. Install Claude Code on the PC, log in with `claude`, and update the companion.",
            )
            tile.sessions.isEmpty() -> Empty(
                if (link is PcLinkState.Online) "No sessions yet. Start one from the Code tab on the Claude tile." else "The PC is not reachable right now.",
            )
            else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tile.sessions, key = { it.id }) { s -> SessionRow(s) { viewModel.open(s) } }
            }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, style = LauncherTheme.type.ui(14.sp, LauncherColors.TextMuted), modifier = Modifier.padding(24.dp))
}

@Composable
private fun SessionRow(session: CodeSession, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier
            .fillMaxWidth()
            .clip(LauncherShapes.Tile)
            .background(LauncherColors.Tile)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(session)))
        Column(Modifier.weight(1f)) {
            Text(session.title, style = type.ui(14.sp, weight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${session.folderName} · ${statusLabel(session)}", style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1)
        }
        LineIcon(LineIcons.CHEVRON_RIGHT, LauncherColors.IconMuted, size = 16.dp)
    }
}

@Composable
private fun statusColor(s: CodeSession) = when (s.status) {
    "running" -> LauncherColors.Online
    "done" -> LauncherColors.Accent
    "failed" -> LauncherColors.Down
    else -> LauncherColors.Offline
}

private fun statusLabel(s: CodeSession) = when (s.status) {
    "running" -> "Running"
    "done" -> "Done"
    "failed" -> "Failed" + (s.exitCode?.let { " (exit $it)" } ?: "")
    "stopped" -> "Stopped"
    else -> s.status
}

@Composable
private fun SessionDetail(session: CodeSession, output: List<OutputLine>, onStop: () -> Unit) {
    val type = LauncherTheme.type
    val listState = rememberLazyListState()
    LaunchedEffect(output.size) { if (output.isNotEmpty()) listState.animateScrollToItem(output.lastIndex) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(session)))
            Text("${session.folderName} · ${statusLabel(session)}", style = type.ui(12.sp, LauncherColors.TextMuted), modifier = Modifier.weight(1f), maxLines = 1)
            if (session.running) {
                Text(
                    "Stop",
                    style = type.ui(13.sp, LauncherColors.Down, FontWeight.Medium),
                    modifier = Modifier.clickable(onClickLabel = "Stop this session", role = Role.Button, onClick = onStop).padding(12.dp),
                )
            }
        }
        if (output.isEmpty()) {
            Text(
                if (session.running) "Waiting for output..." else "No output.",
                style = type.ui(13.sp, LauncherColors.Placeholder),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(output.size) { i -> OutputRow(output[i]) }
        }
    }
}

@Composable
private fun OutputRow(line: OutputLine) {
    val type = LauncherTheme.type
    when (line.kind) {
        OutputKind.Assistant, OutputKind.Result, OutputKind.Text ->
            Text(line.text, style = type.ui(14.sp, if (line.kind == OutputKind.Result) LauncherColors.Text else LauncherColors.IconLight))
        OutputKind.Tool -> Text("> ${line.text}", style = type.ui(12.sp, LauncherColors.Accent), maxLines = 3, overflow = TextOverflow.Ellipsis)
        OutputKind.ToolResult -> Text(line.text, style = type.ui(11.sp, LauncherColors.TextMuted), maxLines = 6, overflow = TextOverflow.Ellipsis)
        OutputKind.Error -> Text(line.text, style = type.ui(13.sp, LauncherColors.Down))
        OutputKind.System -> Text(line.text, style = type.ui(11.sp, LauncherColors.Placeholder))
    }
}
