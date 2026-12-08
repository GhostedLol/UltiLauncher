package io.github.ghostedlol.ultilauncher.ui.claude

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEffort
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEngine
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeModel
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlinx.coroutines.launch

private sealed interface KeyStatus {
    data object Idle : KeyStatus
    data object Testing : KeyStatus
    data class Ok(val text: String) : KeyStatus
    data class Bad(val text: String) : KeyStatus
}

/** API key entry, default model and effort. The key is masked and never shown again after saving. */
@Composable
internal fun ClaudeSettingsScreen(
    engine: ClaudeEngine,
    hasKey: Boolean?,
    model: ClaudeModel,
    effort: ClaudeEffort,
    openUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val type = LauncherTheme.type
    var key by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<KeyStatus>(KeyStatus.Idle) }
    var picker by remember { mutableStateOf(false) }
    LaunchedEffect(hasKey) { saved = engine.maskedKey() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 32.dp)) {
        Text("Anthropic API key", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
        if (saved != null) {
            Text("Key saved: $saved", style = type.ui(14.sp, LauncherColors.Online), modifier = Modifier.padding(bottom = 8.dp))
        }
        ClaudeField(
            value = key,
            onChange = {
                key = it
                status = KeyStatus.Idle
            },
            label = "API key",
            placeholder = if (saved != null) "Paste a new key to replace it" else "sk-ant-…",
            visual = PasswordVisualTransformation(),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillText("Paste") { key = clipboardText(context).trim() }
            PillText("Test key", enabled = key.isNotBlank() && status != KeyStatus.Testing) {
                status = KeyStatus.Testing
                scope.launch {
                    val problem = engine.testKey(key)
                    status = if (problem == null) KeyStatus.Ok("The key works.") else KeyStatus.Bad(problem.userMessage)
                }
            }
            PillText("Save", filled = true, enabled = key.isNotBlank()) {
                scope.launch {
                    engine.saveKey(key)
                    key = ""
                    status = KeyStatus.Ok("Saved.")
                    saved = engine.maskedKey()
                }
            }
        }
        when (val s = status) {
            KeyStatus.Idle -> Unit
            KeyStatus.Testing -> Text("Checking with Anthropic…", style = type.ui(13.sp, LauncherColors.TextMuted), modifier = Modifier.padding(top = 10.dp))
            is KeyStatus.Ok -> Text(s.text, style = type.ui(13.sp, LauncherColors.Online), modifier = Modifier.padding(top = 10.dp))
            is KeyStatus.Bad -> Text(s.text, style = type.ui(13.sp, LauncherColors.Down), modifier = Modifier.padding(top = 10.dp))
        }
        if (saved != null) {
            Text(
                "Remove key",
                style = type.ui(13.sp, LauncherColors.Down),
                modifier = Modifier.padding(top = 14.dp).clickable(role = Role.Button) {
                    scope.launch {
                        engine.removeKey()
                        saved = null
                        status = KeyStatus.Ok("Key removed from this phone.")
                    }
                }.padding(vertical = 6.dp),
            )
        }
        Text(
            "Get a key at console.anthropic.com/settings/keys",
            style = type.ui(13.sp, LauncherColors.Accent),
            modifier = Modifier.padding(top = 14.dp).clickable(role = Role.Button) { openUrl("https://console.anthropic.com/settings/keys") }.padding(vertical = 6.dp),
        )
        Text(
            "Chats are sent straight from this phone to api.anthropic.com. Usage is billed to your Anthropic account (not your claude.ai subscription). The key is stored encrypted on this phone and never leaves it except in those requests.",
            style = type.ui(12.sp, LauncherColors.TextMuted),
            modifier = Modifier.padding(top = 8.dp),
        )

        Text("New chats use", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 26.dp, bottom = 8.dp))
        Row(
            Modifier.clickable(onClickLabel = "Choose default model and effort", role = Role.Button) { picker = true }.padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("${model.label} · ${effort.label} effort", style = type.ui(15.sp))
            Text("Change", style = type.ui(13.sp, LauncherColors.Accent))
        }
        Text(
            "Chats are kept as files on this phone. claude.ai chats and projects are separate and can't be synced: Anthropic offers no public API for them.",
            style = type.ui(12.sp, LauncherColors.TextMuted),
            modifier = Modifier.padding(top = 20.dp),
        )
    }
    if (picker) {
        ModelEffortSheet(model, effort, onPick = { m, e -> engine.setModelAndEffort(m, e) }, onDismiss = { picker = false })
    }
}

private fun clipboardText(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
}
