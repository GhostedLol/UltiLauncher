package io.github.ghostedlol.ultilauncher.ui.claude

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.claude.ChatMessage
import io.github.ghostedlol.ultilauncher.data.claude.ChatState
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeErrorKind
import io.github.ghostedlol.ultilauncher.data.claude.Markdown
import io.github.ghostedlol.ultilauncher.data.claude.MdBlock
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** One row of the chat list. Assistant replies are split into blocks so long answers scroll smoothly. */
private sealed interface Row_ {
    val key: String

    data class User(val msg: ChatMessage) : Row_ { override val key get() = msg.id }
    data class Block(val msgId: String, val index: Int, val block: MdBlock) : Row_ { override val key get() = "$msgId:$index" }
    data class Actions(val msg: ChatMessage) : Row_ { override val key get() = "${msg.id}:actions" }
    data class Note(val msg: ChatMessage) : Row_ { override val key get() = "${msg.id}:note" }
    data object Thinking : Row_ { override val key get() = "thinking" }
}

@Composable
internal fun ChatScreen(
    state: ChatState,
    chip: String,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onAttach: (android.net.Uri) -> Unit,
    onRemovePending: (io.github.ghostedlol.ultilauncher.data.claude.AttachmentRef) -> Unit,
    onMic: ((String) -> Unit) -> Unit,
    onChip: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val chat = state.chat
    var draft by remember { mutableStateOf("") }
    val rows = remember(chat?.messages, state.thinking) { buildRows(chat?.messages.orEmpty(), state.thinking) }
    val listState = rememberLazyListState()
    val nearBottom by remember { derivedStateOf { !listState.canScrollForward } }

    // Follow the stream unless the reader has scrolled up.
    LaunchedEffect(rows.size, rows.lastOrNull()?.let { (it as? Row_.Block)?.block }) {
        if (rows.isNotEmpty() && (nearBottom || state.streaming && rows.size <= 2)) listState.scrollToItem(rows.lastIndex)
    }
    LaunchedEffect(chat?.id) { if (rows.isNotEmpty()) listState.scrollToItem(rows.lastIndex) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
        Box(Modifier.weight(1f)) {
            if (rows.isEmpty()) {
                Text(
                    "Ask anything. Images and PDFs can be attached with +.",
                    style = LauncherTheme.type.ui(14.sp, LauncherColors.Placeholder),
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        is Row_.User -> UserBubble(row.msg)
                        is Row_.Block -> MarkdownBlockView(
                            row.block,
                            // Announce the finished reply politely; announcing every streamed token would flood the reader.
                            Modifier.fillMaxWidth().then(
                                if (!state.streaming && row == rows.lastOrNull()) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
                            ),
                        )
                        is Row_.Actions -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            SmallAction("Copy") { copyToClipboard(context, "Claude", row.msg.text) }
                        }
                        is Row_.Note -> NoteRow(row.msg, state, onRetry, onOpenSettings)
                        Row_.Thinking -> Text(
                            "Thinking…",
                            style = LauncherTheme.type.ui(14.sp, LauncherColors.Placeholder),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }
        }
        ClaudeComposer(
            text = draft,
            onText = { draft = it },
            placeholder = "Reply to Claude",
            pending = state.pending,
            chip = chip,
            streaming = state.streaming,
            onSend = {
                onSend(draft)
                draft = ""
            },
            onStop = onStop,
            onAttach = onAttach,
            onRemovePending = onRemovePending,
            onMic = { onMic { spoken -> draft = if (draft.isBlank()) spoken else "$draft $spoken" } },
            onChip = onChip,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

private fun buildRows(messages: List<ChatMessage>, thinking: Boolean): List<Row_> {
    val out = mutableListOf<Row_>()
    for (m in messages) {
        if (m.isUser) {
            out += Row_.User(m)
            continue
        }
        if (m.text.isNotBlank()) {
            Markdown.parse(m.text).forEachIndexed { i, b -> out += Row_.Block(m.id, i, b) }
        }
        if (m.error != null) out += Row_.Note(m)
        if (m.stop != null && m.text.isNotBlank()) out += Row_.Actions(m)
    }
    if (thinking) out += Row_.Thinking
    return out
}

@Composable
private fun UserBubble(msg: ChatMessage) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AttachmentChips(msg.attachments, null)
        if (msg.text.isNotBlank()) {
            Text(
                msg.text,
                style = LauncherTheme.type.ui(15.sp).copy(lineHeight = 22.sp),
                modifier = Modifier
                    .padding(start = 48.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    .background(LauncherColors.Tile)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun SmallAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp).minimumInteractiveComponentSize(),
    )
}

@Composable
private fun NoteRow(msg: ChatMessage, state: ChatState, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    val isLast = state.chat?.messages?.lastOrNull()?.id == msg.id
    val failed = msg.stop == "error"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            msg.error.orEmpty(),
            style = LauncherTheme.type.ui(13.sp, if (failed) LauncherColors.Down else LauncherColors.TextMuted),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (failed && isLast && !state.streaming) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (state.errorKind == ClaudeErrorKind.InvalidKey) {
                    SmallAction("Open Claude settings", onOpenSettings)
                } else if (state.errorKind != ClaudeErrorKind.TooLarge) {
                    SmallAction("Retry", onRetry)
                }
            }
        }
    }
}
