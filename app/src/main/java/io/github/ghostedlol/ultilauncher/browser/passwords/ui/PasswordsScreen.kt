package io.github.ghostedlol.ultilauncher.browser.passwords.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.browser.passwords.SensitiveClipboard
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultEntry
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

@Composable
fun PasswordsScreen(state: PasswordsUiState, vm: PasswordsViewModel, actions: PasswordsActions, deviceSecure: Boolean) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf<VaultEntry?>(null) }
    var editing by remember { mutableStateOf<VaultEntry?>(null) }
    var confirmExport by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<VaultEntry?>(null) }
    var autofillOn by remember { mutableStateOf(actions.autofillEnabled()) }

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.consumeMessage()
        }
    }
    // Keep a detail dialog in step with edits.
    val current = selected?.let { s -> state.entries.firstOrNull { it.id == s.id } }

    ScreenFrame("Passwords", actions.back) {
        when {
            state.unavailable != null -> {
                Note(state.unavailable)
                if (state.keyLost) {
                    Spacer12()
                    AccentPill("Reset vault (deletes saved passwords)", vm::resetVault)
                }
            }
            !deviceSecure -> Note("Set a screen lock (PIN, pattern or password) first. The password vault's key is tied to it.")
            state.locked -> {
                Note("Saved passwords are encrypted on this phone and open only with your fingerprint, face or screen lock.")
                Spacer12()
                AccentPill("Unlock", actions.unlock)
                Spacer12()
                SettingsRows(actions, autofillOn, onAutofill = { actions.setAutofill() })
            }
            else -> {
                SearchField(state.query, vm::setQuery)
                Spacer12()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentPill("Add", { editing = VaultEntry(url = "", username = "", password = "") })
                    AccentPill("Import CSV", actions.pickCsv)
                    AccentPill("Export CSV", { confirmExport = true })
                }
                Spacer12()
                Note("Import the file Chrome exports (Google Password Manager → Settings → Export passwords). It's plain text: after importing, delete it.")
                Spacer12()
                SettingsRows(actions, autofillOn, onAutofill = { actions.setAutofill() })
                Spacer12()
                if (state.visible.isEmpty()) {
                    Note(if (state.entries.isEmpty()) "No saved passwords yet." else "Nothing matches your search.")
                } else {
                    Column(Modifier.fillMaxWidth().clip(LauncherShapes.Tile).background(LauncherColors.Tile)) {
                        state.visible.forEachIndexed { i, e ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 62.dp), color = LauncherColors.Divider)
                            EntryRow(e) { selected = e }
                        }
                    }
                }
            }
        }
    }

    current?.let { e ->
        DetailDialog(
            entry = e,
            onClose = { selected = null },
            onEdit = { editing = e; selected = null },
            onDelete = { confirmDelete = e; selected = null },
        )
    }
    editing?.let { e ->
        EditDialog(e, onDismiss = { editing = null }, onSave = { vm.save(it); editing = null })
    }
    confirmDelete?.let { e ->
        ConfirmDialog(
            title = "Delete ${e.title}?",
            text = "This removes the saved login for ${e.username.ifBlank { "this site" }}. It can't be undone.",
            action = "Delete",
            onConfirm = { vm.delete(e.id); confirmDelete = null },
            onDismiss = { confirmDelete = null },
        )
    }
    if (confirmExport) {
        ConfirmDialog(
            title = "Export passwords?",
            text = "The CSV file holds every password as plain text, readable by anyone who gets it. You'll be asked to unlock again. Delete the file when you're done.",
            action = "Continue",
            onConfirm = { confirmExport = false; actions.exportCsv() },
            onDismiss = { confirmExport = false },
        )
    }
    state.offerDelete?.let {
        ConfirmDialog(
            title = "Delete the ${state.offerDeleteWhat}?",
            text = "It is plain text and still contains everything you imported. Deleting it is strongly recommended.",
            action = "Delete file",
            dismissLabel = "Keep",
            onConfirm = { vm.deleteSource(true) },
            onDismiss = { vm.deleteSource(false) },
        )
    }
}

@Composable
private fun SettingsRows(actions: PasswordsActions, autofillOn: Boolean, onAutofill: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(LauncherShapes.Tile).background(LauncherColors.Tile)) {
        ActionRow(
            LineIcons.KEY, LauncherColors.IconPurple, "Autofill in other apps",
            if (autofillOn) "Pick UltiLauncher as the autofill service in Android settings" else "Set UltiLauncher as your autofill service",
            onAutofill,
        )
        HorizontalDivider(Modifier.padding(start = 62.dp), color = LauncherColors.Divider)
        ActionRow(LineIcons.GLOBE, LauncherColors.IconBlue, "Import cookies", "Sign in to sites in the launcher's browser", actions.openCookies)
    }
}

@Composable
private fun ActionRow(icon: String, color: androidx.compose.ui.graphics.Color, title: String, subtitle: String, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconChip(icon, color, size = 34.dp, iconSize = 17.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = type.ui(15.sp, weight = FontWeight.Medium))
            Text(subtitle, style = type.ui(12.sp, LauncherColors.TextMuted))
        }
        LineIcon(LineIcons.CHEVRON_RIGHT, LauncherColors.Placeholder, size = 14.dp)
    }
}

@Composable
private fun EntryRow(e: VaultEntry, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconChip(LineIcons.KEY, LauncherColors.IconGreen, size = 34.dp, iconSize = 17.dp)
        Column(Modifier.weight(1f)) {
            Text(e.title, style = type.ui(15.sp, weight = FontWeight.Medium), maxLines = 1)
            Text(e.username.ifBlank { "No username" }, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1)
        }
    }
}

@Composable
private fun DetailDialog(entry: VaultEntry, onClose: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    val type = LauncherTheme.type
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = LauncherColors.Tile,
        title = { Text(entry.title, style = type.serif(22.sp)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(entry.url, style = type.ui(12.sp, LauncherColors.TextMuted))
                LabeledValue("Username", entry.username.ifBlank { "None" }, "Copy") {
                    SensitiveClipboard.copy(context, "Username", entry.username)
                    Toast.makeText(context, "Username copied", Toast.LENGTH_SHORT).show()
                }
                LabeledValue("Password", if (show) entry.password else "•".repeat(10), "Copy") {
                    SensitiveClipboard.copy(context, "Password", entry.password)
                    Toast.makeText(context, "Password copied. It clears in a minute.", Toast.LENGTH_SHORT).show()
                }
                TextButton(onClick = { show = !show }) { Text(if (show) "Hide password" else "Show password", color = LauncherColors.Accent) }
                if (entry.note.isNotBlank()) {
                    Text("Note", style = type.ui(12.sp, LauncherColors.Placeholder))
                    Text(entry.note, style = type.ui(14.sp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onEdit) { Text("Edit", color = LauncherColors.Accent) } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete", color = LauncherColors.IconRed) }
                TextButton(onClick = onClose) { Text("Close", color = LauncherColors.TextMuted) }
            }
        },
    )
}

@Composable
private fun LabeledValue(label: String, value: String, action: String, onAction: () -> Unit) {
    val type = LauncherTheme.type
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = type.ui(12.sp, LauncherColors.Placeholder))
            Text(value, style = type.ui(15.sp), maxLines = 2)
        }
        TextButton(onClick = onAction) { Text(action, color = LauncherColors.Accent) }
    }
}

@Composable
private fun EditDialog(entry: VaultEntry, onDismiss: () -> Unit, onSave: (VaultEntry) -> Unit) {
    var name by remember { mutableStateOf(entry.name) }
    var url by remember { mutableStateOf(entry.url) }
    var user by remember { mutableStateOf(entry.username) }
    var pass by remember { mutableStateOf(entry.password) }
    var note by remember { mutableStateOf(entry.note) }
    var reveal by remember { mutableStateOf(false) }
    val isNew = entry.url.isEmpty() && entry.password.isEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LauncherColors.Tile,
        title = { Text(if (isNew) "Add password" else "Edit password", style = LauncherTheme.type.serif(22.sp)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Name", name) { name = it }
                Field("Website or app", url, placeholder = "https://example.com") { url = it }
                Field("Username", user) { user = it }
                Field(
                    "Password", pass,
                    transformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                ) { pass = it }
                TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide" else "Show", color = LauncherColors.Accent) }
                Field("Note", note, singleLine = false) { note = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = url.isNotBlank() && pass.isNotEmpty(),
                onClick = { onSave(entry.copy(name = name.trim(), url = url.trim(), username = user, password = pass, note = note)) },
            ) { Text("Save", color = LauncherColors.Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = LauncherColors.TextMuted) } },
    )
}

@Composable
private fun Field(
    label: String,
    value: String,
    placeholder: String? = null,
    singleLine: Boolean = true,
    transformation: VisualTransformation = VisualTransformation.None,
    onChange: (String) -> Unit,
) {
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        visualTransformation = transformation,
        shape = LauncherShapes.Input,
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = LauncherColors.Input,
    unfocusedContainerColor = LauncherColors.Input,
    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
    cursorColor = LauncherColors.Accent,
)

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    TextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Search passwords") },
        singleLine = true,
        shape = LauncherShapes.Input,
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LauncherColors.Tile,
        title = { Text(title, style = LauncherTheme.type.serif(20.sp)) },
        text = { Text(text, style = LauncherTheme.type.ui(14.sp, LauncherColors.TextMuted)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action, color = LauncherColors.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel, color = LauncherColors.TextMuted) } },
    )
}

@Composable
internal fun Note(text: String) {
    Text(text, style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted), modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
internal fun Spacer12() = Box(Modifier.height(12.dp))

/** Header with a back button, then scrolling content. */
@Composable
internal fun ScreenFrame(title: String, back: () -> Unit, content: @Composable () -> Unit) {
    val type = LauncherTheme.type
    Column(
        Modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(LauncherColors.SearchPill)
                    .clickable(onClickLabel = "Back", role = Role.Button, onClick = back),
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(LineIcons.ARROW_LEFT, LauncherColors.IconLight, size = 18.dp, contentDescription = "Back")
            }
            Text(title, style = type.serif(26.sp), modifier = Modifier.padding(start = 14.dp).semantics { heading() })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) { content() }
    }
}
