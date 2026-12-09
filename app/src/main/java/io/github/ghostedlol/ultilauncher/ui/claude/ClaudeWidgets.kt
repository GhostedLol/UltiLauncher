package io.github.ghostedlol.ultilauncher.ui.claude

import io.github.ghostedlol.ultilauncher.shell.ui.LocalShellBarShown
import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import androidx.compose.ui.semantics.selected
import androidx.compose.material3.minimumInteractiveComponentSize
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheet
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheetItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.claude.AttachmentRef
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEffort
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeModel
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

internal const val STOP_ICON = "M7 7h10v10H7z"

/** Status-bar-aware page with a Home pill (top level) or a back arrow (inside Claude). */
@Composable
internal fun ClaudeFrame(
    title: String,
    onBack: (() -> Unit)?,
    onHome: () -> Unit,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onBack == null) {
                if (!LocalShellBarShown.current) Row(
                    Modifier.height(36.dp).clip(LauncherShapes.Pill).background(LauncherColors.SearchPill)
                        .clickable(onClickLabel = "Back to home", role = Role.Button, onClick = onHome).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LineIcon(LineIcons.HOME, LauncherColors.IconLight, size = 15.dp)
                    Text("Home", style = LauncherTheme.type.ui(13.sp))
                }
            } else {
                TopButton(LineIcons.ARROW_LEFT, "Back", onClick = onBack)
            }
            Text(
                title,
                style = LauncherTheme.type.ui(16.sp, weight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            trailing()
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
internal fun TopButton(icon: String, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.minimumInteractiveComponentSize().size(36.dp).clip(CircleShape).clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconLight.copy(alpha = if (enabled) 1f else 0.35f), size = 17.dp, contentDescription = label)
    }
}

@Composable
internal fun PillText(text: String, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val accent = LauncherColors.Accent
    Box(
        Modifier.height(34.dp).clip(LauncherShapes.Pill)
            .background(if (filled) accent else accent.copy(alpha = 0.16f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = LauncherTheme.type.ui(13.sp, if (filled) LauncherColors.OnAccent else accent, FontWeight.Medium),
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/** Text field on a rounded input background. */
@Composable
internal fun ClaudeField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minHeight: Dp = 46.dp,
    visual: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
) {
    Box(
        modifier.fillMaxWidth().height(minHeight).clip(LauncherShapes.Input).background(LauncherColors.Input)
            .border(1.dp, LauncherColors.InputBorder, LauncherShapes.Input).padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (value.isEmpty()) Text(placeholder, style = LauncherTheme.type.ui(14.sp, LauncherColors.Placeholder))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = LauncherTheme.type.ui(14.sp),
            cursorBrush = SolidColor(LauncherColors.Accent),
            visualTransformation = visual,
            keyboardOptions = keyboard,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

/** Model and effort picker, shared by the tile chip, the full view and chats. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelEffortSheet(model: ClaudeModel, effort: ClaudeEffort, onPick: (ClaudeModel, ClaudeEffort) -> Unit, onDismiss: () -> Unit) {
    val type = LauncherTheme.type
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LauncherColors.Tile) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).windowInsetsPadding(WindowInsets.navigationBars)) {
            Text("Model", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.semantics { heading() })
            ClaudeModel.entries.forEach { m ->
                OptionLine(m.label, m.blurb, m == model) { onPick(m, effort) }
            }
            Text("Effort", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 16.dp).semantics { heading() })
            ClaudeEffort.entries.forEach { e ->
                OptionLine(e.label, e.blurb, e == effort) { onPick(model, e) }
            }
            Text(
                "Higher effort thinks longer and uses more of your API credit.",
                style = type.ui(12.sp, LauncherColors.Placeholder),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun OptionLine(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().semantics { this.selected = selected }.clickable(role = Role.RadioButton, onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type.ui(15.sp, weight = FontWeight.Medium))
            Text(subtitle, style = type.ui(12.sp, LauncherColors.TextMuted))
        }
        if (selected) LineIcon(LineIcons.CHECK, LauncherColors.Accent, size = 18.dp)
    }
}

/** "+" button with a menu: photo picker or document picker. Images and PDFs only. */
@Composable
internal fun AttachButton(onPicked: (Uri) -> Unit, size: Dp = 30.dp) {
    var open by remember { mutableStateOf(false) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(onPicked) }
    val doc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onPicked) }
    Box {
        Box(
            Modifier.minimumInteractiveComponentSize().size(size).clip(CircleShape).clickable(onClickLabel = "Attach an image or PDF", role = Role.Button) { open = true },
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(LineIcons.PLUS, LauncherColors.IconLight, size = 18.dp, contentDescription = "Attach an image or PDF")
        }
        ActionSheet(open, { open = false }, containerColor = LauncherColors.Tile) {
            ActionSheetItem(
                text = { Text("Photo", style = LauncherTheme.type.ui(14.sp)) },
                onClick = {
                    open = false
                    photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            ActionSheetItem(
                text = { Text("PDF or image file", style = LauncherTheme.type.ui(14.sp)) },
                onClick = {
                    open = false
                    doc.launch(arrayOf("application/pdf", "image/*"))
                },
            )
            Text("Images and PDFs only", style = LauncherTheme.type.ui(11.sp, LauncherColors.Placeholder), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
    }
}

@Composable
internal fun AttachmentChips(items: List<AttachmentRef>, onRemove: ((AttachmentRef) -> Unit)?, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { a ->
            Row(
                Modifier.height(28.dp).clip(LauncherShapes.Pill).background(LauncherColors.SearchPill).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LineIcon(LineIcons.FILE, LauncherColors.IconLight, size = 13.dp)
                Text(a.name, style = LauncherTheme.type.ui(12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
                if (onRemove != null) {
                    Box(Modifier.size(18.dp).clickable(onClickLabel = "Remove ${a.name}", role = Role.Button) { onRemove(a) }, contentAlignment = Alignment.Center) {
                        LineIcon(LineIcons.CLOSE, LauncherColors.TextMuted, size = 10.dp, contentDescription = "Remove ${a.name}")
                    }
                }
            }
        }
    }
}

/**
 * Composer used by the Claude home and by chats. The model chip opens the picker;
 * while [streaming] the send button becomes Stop.
 */
@Composable
internal fun ClaudeComposer(
    text: String,
    onText: (String) -> Unit,
    placeholder: String,
    pending: List<AttachmentRef>,
    chip: String,
    streaming: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttach: (Uri) -> Unit,
    onRemovePending: (AttachmentRef) -> Unit,
    onMic: () -> Unit,
    onChip: () -> Unit,
    modifier: Modifier = Modifier,
    big: Boolean = false,
) {
    val type = LauncherTheme.type
    val canSend = text.isNotBlank() || pending.isNotEmpty()
    val haptics = LocalHaptics.current
    Column(
        modifier.fillMaxWidth().clip(LauncherShapes.InputLarge).background(LauncherColors.Input)
            .border(1.dp, LauncherColors.InputBorder, LauncherShapes.InputLarge)
            .padding(start = 18.dp, top = 14.dp, end = 10.dp, bottom = 10.dp),
    ) {
        AttachmentChips(pending, onRemovePending, Modifier.padding(bottom = 8.dp))
        Box(Modifier.fillMaxWidth().height(if (big) 56.dp else 40.dp).padding(end = 6.dp)) {
            if (text.isEmpty()) Text(placeholder, style = type.ui(16.sp, LauncherColors.Placeholder))
            BasicTextField(
                value = text,
                onValueChange = onText,
                textStyle = type.ui(16.sp),
                cursorBrush = SolidColor(LauncherColors.Accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 6,
                modifier = Modifier.fillMaxSize().semantics { contentDescription = "Message Claude" },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            AttachButton(onAttach, size = 34.dp)
            Spacer(Modifier.weight(1f))
            Text(
                chip,
                style = type.ui(12.sp, LauncherColors.TextMuted),
                modifier = Modifier.clip(LauncherShapes.Pill).clickable(onClickLabel = "Choose model and effort", role = Role.Button, onClick = onChip)
                    .padding(horizontal = 10.dp, vertical = 8.dp).minimumInteractiveComponentSize(),
            )
            Box(Modifier.minimumInteractiveComponentSize().size(34.dp).clip(CircleShape).clickable(onClickLabel = "Speak your message", role = Role.Button, onClick = onMic), contentAlignment = Alignment.Center) {
                LineIcon(LineIcons.MIC, LauncherColors.IconLight, size = 18.dp, contentDescription = "Speak your message")
            }
            Box(
                Modifier.padding(start = 6.dp).minimumInteractiveComponentSize().size(34.dp).clip(CircleShape)
                    .background(LauncherColors.Accent.copy(alpha = if (streaming || canSend) 1f else 0.4f))
                    .clickable(enabled = streaming || canSend, onClickLabel = if (streaming) "Stop" else "Send to Claude", role = Role.Button) {
                        if (streaming) onStop() else { haptics.perform(HapticEvent.Confirm); onSend() }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (streaming) {
                    LineIcon(STOP_ICON, LauncherColors.OnAccent, size = 15.dp, filled = true, contentDescription = "Stop")
                } else {
                    LineIcon(LineIcons.ARROW_UP, LauncherColors.OnAccent, size = 16.dp, strokeWidth = 2.4f, contentDescription = "Send to Claude")
                }
            }
        }
    }
}
