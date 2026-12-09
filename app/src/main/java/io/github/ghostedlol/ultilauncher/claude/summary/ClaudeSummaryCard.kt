package io.github.ghostedlol.ultilauncher.claude.summary

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/**
 * "Summarise with Claude" card for the shade and the notifications view. Never summarises
 * by itself: [onSummarise] runs only from the button.
 */
@Composable
fun ClaudeSummaryCard(
    state: SummaryState,
    onSummarise: () -> Unit,
    onAcceptConsent: () -> Unit,
    onOpenKeySettings: () -> Unit,
    onGrantAccess: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    val body = type.ui(13.sp, LauncherColors.TextMuted)
    Column(
        modifier.fillMaxWidth().clip(LauncherShapes.Tile).background(LauncherColors.Tile).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Claude summary", style = type.ui(13.sp, LauncherColors.Placeholder))
        when (state) {
            is SummaryState.Idle -> if (state.count == 0) {
                Text("No notifications to summarise.", style = body)
            } else {
                ActionRow("Summarise ${state.count} notification${if (state.count == 1) "" else "s"}", "Summarise", onSummarise)
            }
            SummaryState.NeedsKey -> ActionRow("Add your Anthropic API key to use summaries.", "Add key", onOpenKeySettings)
            SummaryState.NeedsAccess -> ActionRow("Allow notification access to summarise.", "Allow", onGrantAccess)
            SummaryState.NeedsConsent -> {
                Text(
                    "Summaries send the text of your current notifications (app, title, message, time) to Anthropic's API. " +
                        "That can include private messages. Nothing is sent until you tap Send, and never automatically.",
                    style = body,
                )
                SecondaryRow("Send and summarise", onAcceptConsent, "Cancel", onClear)
            }
            SummaryState.Loading -> Text("Reading your notifications…", style = body)
            is SummaryState.Streaming -> Text(state.text, style = type.ui(14.sp, LauncherColors.IconLight))
            is SummaryState.Done -> {
                Text(state.text, style = type.ui(14.sp, LauncherColors.IconLight))
                SecondaryRow("Summarise again", onSummarise, "Clear", onClear)
            }
            is SummaryState.Error -> {
                Text(state.message, style = body)
                SecondaryRow("Try again", onSummarise, "Dismiss", onClear)
            }
        }
    }
}

@Composable
private fun ActionRow(text: String, button: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text, style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted), modifier = Modifier.weight(1f))
        AccentPill(button, onClick)
    }
}

@Composable
private fun SecondaryRow(primary: String, onPrimary: () -> Unit, secondary: String, onSecondary: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AccentPill(primary, onPrimary)
        Text(
            secondary,
            style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted),
            modifier = Modifier.clickable(role = Role.Button, onClick = onSecondary).padding(8.dp),
        )
    }
}
