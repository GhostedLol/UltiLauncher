package io.github.ghostedlol.ultilauncher.claude.summary

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommand
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommands
import javax.inject.Inject

@HiltViewModel
class SummaryViewModel @Inject constructor(val summarizer: NotificationSummarizer) : ViewModel()

/**
 * [ClaudeSummaryCard] wired to the shared summarizer. Drop this into the notifications view or the shade.
 * [onOpenKeySettings] defaults to asking the launcher to open Claude settings.
 */
@Composable
fun ClaudeSummaryHost(
    onGrantAccess: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenKeySettings: () -> Unit = { LauncherCommands.post(LauncherCommand.OpenClaudeSettings) },
    viewModel: SummaryViewModel = hiltViewModel(),
) {
    val state by viewModel.summarizer.state.collectAsStateWithLifecycle()
    ClaudeSummaryCard(
        state = state,
        onSummarise = viewModel.summarizer::summarise,
        onAcceptConsent = viewModel.summarizer::acceptConsent,
        onOpenKeySettings = onOpenKeySettings,
        onGrantAccess = onGrantAccess,
        onClear = viewModel.summarizer::reset,
        modifier = modifier,
    )
}
