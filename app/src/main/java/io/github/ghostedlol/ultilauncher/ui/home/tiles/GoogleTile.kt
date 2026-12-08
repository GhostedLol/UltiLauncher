package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.system.Packages
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

private data class GoogleRow(val text: String, val trailing: String, val color: Color, val icon: String, val pkg: String)

private val rows = listOf(
    GoogleRow("Connect Google to see your calendar", "Calendar", LauncherColors.IconBlue, LineIcons.CALENDAR, Packages.CALENDAR),
    GoogleRow("Connect Google to see your mail", "Gmail", LauncherColors.IconRed, LineIcons.MAIL, Packages.GMAIL),
    GoogleRow("Connect Google to see recent files", "Drive", LauncherColors.IconGreen, LineIcons.FILE, Packages.DRIVE),
    GoogleRow("Authenticator", "View codes", LauncherColors.IconPurple, LineIcons.KEY, Packages.AUTHENTICATOR),
)

private data class CreateItem(val label: String, val color: Color, val icon: String, val url: String)

private val createItems = listOf(
    CreateItem("Doc", LauncherColors.IconBlue, LineIcons.DOC, "https://docs.new"),
    CreateItem("Sheet", LauncherColors.IconGreen, LineIcons.SHEET, "https://sheets.new"),
    CreateItem("Slides", LauncherColors.IconOrange, LineIcons.SLIDES, "https://slides.new"),
    CreateItem("Form", LauncherColors.IconPurple, LineIcons.FORM, "https://forms.new"),
)

/**
 * Google tile (380×272). Phase 2: empty states that open each app; live data in phase 4,
 * expand transformation in phase 3 (the header opens the Google app until then).
 */
@Composable
fun GoogleTile(
    onOpenApp: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clickable(onClickLabel = "Open Google", role = Role.Button) { onOpenApp(Packages.GOOGLE) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Google", style = type.ui(14.sp, weight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                LineIcon(LineIcons.EXPAND, LauncherColors.TextMuted, size = 16.dp)
            }
            Column(Modifier.padding(top = 6.dp)) {
                rows.forEachIndexed { index, row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clickable(role = Role.Button) { onOpenApp(row.pkg) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LineIcon(row.icon, row.color, size = 18.dp, strokeWidth = 1.7f)
                        Text(
                            row.text,
                            style = type.ui(14.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(row.trailing, style = type.ui(12.sp, LauncherColors.TextMuted))
                    }
                    if (index < rows.lastIndex) HorizontalDivider(thickness = 1.dp, color = LauncherColors.Divider)
                }
            }
            Row(
                Modifier.padding(top = 12.dp).fillMaxWidth().height(28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                createItems.forEach { item ->
                    Row(
                        Modifier.clickable(onClickLabel = "New ${item.label}", role = Role.Button) { onOpenUrl(item.url) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LineIcon(item.icon, item.color, size = 16.dp, strokeWidth = 1.7f)
                        Text(item.label, style = type.ui(13.sp, LauncherColors.IconLight))
                    }
                }
            }
        }
    }
}
