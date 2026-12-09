package io.github.ghostedlol.ultilauncher.ui.claude

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.claude.MdBlock
import io.github.ghostedlol.ultilauncher.data.claude.Span
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

fun copyToClipboard(context: Context, label: String, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
}

/** One markdown block as a composable; the chat list shows each block as its own row. */
@Composable
fun MarkdownBlockView(block: MdBlock, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val body = type.ui(15.sp)
    val lineHeight = 22.sp
    when (block) {
        is MdBlock.Paragraph -> Text(styled(block.spans), style = body.copy(lineHeight = lineHeight), modifier = modifier)
        is MdBlock.Heading -> Text(
            styled(block.spans),
            style = type.ui(
                size = when (block.level) { 1 -> 20.sp; 2 -> 18.sp; else -> 16.sp },
                weight = FontWeight.SemiBold,
            ),
            modifier = modifier.padding(top = 4.dp),
        )
        is MdBlock.Quote -> Text(
            styled(block.spans),
            style = body.copy(lineHeight = lineHeight, color = LauncherColors.TextMuted),
            modifier = modifier.padding(start = 12.dp),
        )
        MdBlock.Rule -> HorizontalDivider(modifier.padding(vertical = 6.dp), color = LauncherColors.Divider)
        is MdBlock.Bullets -> Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.items.forEach { item ->
                Row {
                    Text("•", style = body.copy(color = LauncherColors.TextMuted), modifier = Modifier.width(20.dp))
                    Text(styled(item), style = body.copy(lineHeight = lineHeight), modifier = Modifier.weight(1f))
                }
            }
        }
        is MdBlock.Numbered -> Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.items.forEachIndexed { i, item ->
                Row {
                    Text("${block.start + i}.", style = body.copy(color = LauncherColors.TextMuted), modifier = Modifier.width(28.dp))
                    Text(styled(item), style = body.copy(lineHeight = lineHeight), modifier = Modifier.weight(1f))
                }
            }
        }
        is MdBlock.Code -> CodeBlock(block, modifier)
    }
}

@Composable
private fun CodeBlock(block: MdBlock.Code, modifier: Modifier) {
    val context = LocalContext.current
    val type = LauncherTheme.type
    Column(modifier.fillMaxWidth().clip(LauncherShapes.Input).background(LauncherColors.Input)) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp)) {
            Text(block.language.ifBlank { "code" }, style = type.ui(11.sp, LauncherColors.Placeholder), modifier = Modifier.weight(1f))
            Text(
                "Copy",
                style = type.ui(11.sp, LauncherColors.Accent),
                modifier = Modifier.clickable(role = Role.Button) { copyToClipboard(context, "code", block.text) }.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Text(
            block.text,
            style = type.ui(13.sp).copy(fontFamily = FontFamily.Monospace, lineHeight = 19.sp),
            softWrap = false,
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 2.dp),
        )
    }
}

@Composable
private fun styled(spans: List<Span>): AnnotatedString {
    val codeBg = LauncherColors.Input
    val accent = LauncherColors.Accent
    return buildAnnotatedString {
        for (s in spans) {
            val style = SpanStyle(
                fontWeight = if (s.bold) FontWeight.SemiBold else null,
                fontStyle = if (s.italic) FontStyle.Italic else null,
                fontFamily = if (s.code) FontFamily.Monospace else null,
                background = if (s.code) codeBg else androidx.compose.ui.graphics.Color.Unspecified,
                fontSize = if (s.code) 13.5.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
            )
            if (s.link != null) {
                withLink(LinkAnnotation.Url(s.link, TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)))) {
                    withStyle(style) { append(s.text) }
                }
            } else {
                withStyle(style) { append(s.text) }
            }
        }
    }
}
