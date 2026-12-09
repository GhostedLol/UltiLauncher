package io.github.ghostedlol.ultilauncher.browser.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.browser.SearchEngine
import io.github.ghostedlol.ultilauncher.browser.adblock.AdBlockStatus
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import java.text.NumberFormat

/** Browser options: ad blocker, pop-ups, desktop site, search engine and clearing data. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowserSettingsSheet(onDismiss: () -> Unit, viewModel: BrowserViewModel = hiltViewModel()) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val status by viewModel.adBlockStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val type = LauncherTheme.type
    var confirmSiteData by remember { mutableStateOf(false) }
    var custom by remember(prefs.customSearch) { mutableStateOf(prefs.customSearch) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LauncherColors.Tile,
        contentColor = LauncherColors.Text,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Browser", style = type.serif(22.sp), modifier = Modifier.padding(start = 8.dp, bottom = 8.dp).semantics { heading() })

            MenuRow(
                BrowserIcons.SHIELD, LauncherColors.IconGreen, "Ad blocker",
                subtitle = adBlockSubtitle(status, prefs.adBlock),
                trailing = { Toggle(prefs.adBlock) { viewModel.setAdBlock(it) } },
                toggled = prefs.adBlock,
                onClick = { viewModel.setAdBlock(!prefs.adBlock) },
            )
            if (prefs.adBlock) {
                MenuRow(
                    LineIcons.REFRESH, LauncherColors.IconBlue, "Update filter lists now",
                    subtitle = "EasyList and EasyPrivacy from easylist.to; also refreshed every 4 days when you browse",
                    onClick = {
                        viewModel.updateLists()
                        Toast.makeText(context, "Updating filter lists", Toast.LENGTH_SHORT).show()
                    },
                )
            }
            MenuRow(
                LineIcons.CLOSE, LauncherColors.IconOrange, "Block pop-ups",
                subtitle = "Pop-ups a page opens without a tap are blocked; you can allow one",
                trailing = { Toggle(prefs.blockPopups) { viewModel.setBlockPopups(it) } },
                toggled = prefs.blockPopups,
                onClick = { viewModel.setBlockPopups(!prefs.blockPopups) },
            )
            MenuRow(
                LineIcons.MONITOR, LauncherColors.IconTeal, "Desktop site by default",
                subtitle = "New tabs ask sites for their desktop version",
                trailing = { Toggle(prefs.desktopByDefault) { viewModel.setDesktopByDefault(it) } },
                toggled = prefs.desktopByDefault,
                onClick = { viewModel.setDesktopByDefault(!prefs.desktopByDefault) },
            )

            Text("Search engine", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 6.dp))
            FlowRow(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchEngine.entries.forEach { engine ->
                    val selected = prefs.searchTemplate == null && prefs.engine == engine
                    Text(
                        engine.label,
                        style = type.ui(13.sp, if (selected) LauncherColors.OnAccent else LauncherColors.Text, FontWeight.Medium),
                        modifier = Modifier
                            .clip(LauncherShapes.Pill)
                            .background(if (selected) LauncherColors.Accent else LauncherColors.Input)
                            .semantics { this.selected = selected }
                            .clickable(role = Role.RadioButton, onClickLabel = "Use ${engine.label}") {
                                viewModel.setCustomSearch("")
                                viewModel.setEngine(engine)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
            Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Custom search URL (use %s for the search words)", style = type.ui(12.sp, LauncherColors.TextMuted))
                Column(Modifier.clip(LauncherShapes.Input).background(LauncherColors.Input).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    BasicTextField(
                        value = custom,
                        onValueChange = {
                            custom = it
                            if (it.isBlank() || (it.contains("%s") && it.startsWith("http"))) viewModel.setCustomSearch(it)
                        },
                        singleLine = true,
                        textStyle = type.ui(14.sp),
                        cursorBrush = SolidColor(LauncherColors.Accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                }
            }

            Text("Default browser", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp))
            MenuRow(
                LineIcons.GLOBE, LauncherColors.IconPurple, "Make UltiLauncher your browser",
                subtitle = "Opens Android's default apps; pick UltiLauncher under Browser app",
                onClick = {
                    val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
            )

            Text("Clear data", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp))
            MenuRow(
                LineIcons.CLOCK, LauncherColors.IconBlue, "Clear browsing history",
                onClick = {
                    viewModel.controller.clearHistory()
                    Toast.makeText(context, "History cleared", Toast.LENGTH_SHORT).show()
                },
            )
            MenuRow(
                LineIcons.TRASH, LauncherColors.IconRed,
                if (confirmSiteData) "Tap again to clear cookies and site data" else "Clear cookies and site data",
                subtitle = "Shared by every web view in the launcher, so mini Claude and web tiles sign out too",
                onClick = {
                    if (confirmSiteData) {
                        viewModel.controller.clearSiteData()
                        confirmSiteData = false
                        Toast.makeText(context, "Cookies and site data cleared", Toast.LENGTH_SHORT).show()
                    } else {
                        confirmSiteData = true
                    }
                },
            )
        }
    }
}

private fun adBlockSubtitle(status: AdBlockStatus, enabled: Boolean): String {
    if (!enabled) return "Off"
    val count = NumberFormat.getIntegerInstance()
    return when (status) {
        AdBlockStatus.Off -> "Starts with your first page"
        AdBlockStatus.Loading -> "Loading filter lists"
        is AdBlockStatus.Ready -> {
            val age = DateUtils.getRelativeTimeSpanString(status.updated, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            "${count.format(status.networkRules)} blocking rules, ${count.format(status.cosmeticRules)} hiding rules, updated $age"
        }
        is AdBlockStatus.Failed -> "Couldn't get filter lists: ${status.message}"
    }
}

@Composable
private fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = LauncherColors.OnAccent,
            checkedTrackColor = LauncherColors.Accent,
            uncheckedThumbColor = LauncherColors.TextMuted,
            uncheckedTrackColor = LauncherColors.Input,
            uncheckedBorderColor = LauncherColors.InputBorder,
        ),
        modifier = Modifier.padding(end = 4.dp).clearAndSetSemantics {}, // the row carries the label and state
    )
}
