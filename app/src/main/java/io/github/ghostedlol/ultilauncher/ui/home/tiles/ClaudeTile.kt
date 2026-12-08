package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

enum class ClaudeTab(val label: String) { Projects("Projects"), Chat("Chat"), Code("Code") }

/**
 * Claude tile (380×192). Phase 2: tabs switch by tap; the composer opens the Claude app
 * until in-app chat lands in phase 5. Swipe between tabs arrives in phase 3.
 */
@Composable
fun ClaudeTile(partOfDay: String, onOpenClaude: () -> Unit, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableStateOf(ClaudeTab.Chat) }
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, top = 14.dp, end = 14.dp, bottom = 14.dp)) {
            Row(Modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                ClaudeTab.entries.forEach { t -> TabLabel(t.label, selected = t == tab) { tab = t } }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(24.dp)
                        .clickable(onClickLabel = "Open Claude", role = Role.Button, onClick = onOpenClaude),
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(LineIcons.EXPAND, LauncherColors.TextMuted, size = 16.dp, contentDescription = "Open Claude")
                }
            }
            Crossfade(tab, Modifier.padding(top = 12.dp).height(124.dp), label = "claude-tab") { current ->
                when (current) {
                    ClaudeTab.Chat -> ChatComposer(partOfDay, onOpenClaude)
                    ClaudeTab.Projects -> ProjectsEmpty(onOpenClaude)
                    ClaudeTab.Code -> CodeEmpty()
                }
            }
        }
    }
}

@Composable
private fun TabLabel(label: String, selected: Boolean, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Text(
        label,
        style = type.ui(
            14.sp,
            color = if (selected) LauncherColors.Text else LauncherColors.Placeholder,
            weight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        ),
        modifier = Modifier
            .height(24.dp)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .drawBehind {
                if (selected) {
                    val y = size.height - 1.dp.toPx()
                    drawLine(LauncherColors.Accent, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
                }
            },
    )
}

@Composable
private fun Composer(height: Dp, onClick: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(LauncherShapes.Input)
            .background(LauncherColors.Input)
            .border(1.dp, LauncherColors.InputBorder, LauncherShapes.Input)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, top = 14.dp, end = 10.dp, bottom = 10.dp),
        content = content,
    )
}

@Composable
private fun ChatComposer(partOfDay: String, onOpenClaude: () -> Unit) {
    val type = LauncherTheme.type
    Composer(124.dp, onClick = onOpenClaude) {
        Text(
            "How can I help you this $partOfDay?",
            style = type.ui(15.sp, LauncherColors.Placeholder),
            maxLines = 1,
            modifier = Modifier.semantics { contentDescription = "Message Claude, opens the Claude app" },
        )
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                LineIcon(LineIcons.PLUS, LauncherColors.IconLight, size = 18.dp)
            }
            Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                LineIcon(LineIcons.MIC, LauncherColors.IconLight, size = 17.dp)
                LineIcon(LineIcons.CHEVRON_DOWN, LauncherColors.Placeholder, size = 10.dp, strokeWidth = 2.4f)
            }
            Spacer(Modifier.weight(1f))
            ModelLabel(Modifier.padding(end = 8.dp))
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(LauncherColors.Accent),
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(LineIcons.ARROW_UP, LauncherColors.OnAccent, size = 15.dp, strokeWidth = 2.4f)
            }
        }
    }
}

@Composable
private fun ModelLabel(modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Text(
        buildAnnotatedString {
            append("Opus 5.5 ")
            withStyle(SpanStyle(color = LauncherColors.Placeholder)) { append("High") }
        },
        style = type.ui(12.sp),
        modifier = modifier,
    )
}

@Composable
private fun ProjectsEmpty(onNewProject: () -> Unit) {
    val type = LauncherTheme.type
    Column {
        Row(Modifier.height(33.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LineIcon(LineIcons.FOLDER, LauncherColors.Accent, size = 16.dp)
            Text("No projects yet", style = type.ui(14.sp, LauncherColors.TextMuted))
        }
        Text(
            "+ New project",
            style = type.ui(13.sp, LauncherColors.Accent),
            modifier = Modifier.padding(top = 8.dp).clickable(role = Role.Button, onClick = onNewProject),
        )
    }
}

@Composable
private fun CodeEmpty() {
    val type = LauncherTheme.type
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Composer(96.dp, onClick = null) {
            Text("New session", style = type.ui(15.sp, LauncherColors.Placeholder))
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add folder", style = type.ui(12.sp, LauncherColors.IconLight))
                Spacer(Modifier.weight(1f))
                ModelLabel()
                Text("Auto", style = type.ui(12.sp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(LauncherColors.Offline))
            Text("Pair a PC to run Claude Code", style = type.ui(12.sp, LauncherColors.TextMuted))
        }
    }
}
