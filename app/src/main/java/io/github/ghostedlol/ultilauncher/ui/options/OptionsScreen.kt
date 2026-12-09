package io.github.ghostedlol.ultilauncher.ui.options

import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

data class OptionsState(
    val theme: LauncherThemeChoice = LauncherThemeChoice.Default,
    val showFavourites: Boolean = true,
    val haptics: Boolean = true,
    val notificationAccess: Boolean = false,
    val calendarAccess: Boolean = false,
    val locationAccess: Boolean = false,
    /** Shell tab bar on (false after safe mode). */
    val shellBar: Boolean = true,
    val usageAccess: Boolean = false,
    val overlayAccess: Boolean = false,
    /** Hide Android's own shade, recents and navigation bar via Shizuku. */
    val hideSystemUi: Boolean = false,
    /** One line saying what Shizuku needs next ("Start Shizuku", "Allow access", "Active"). */
    val hideSystemUiStatus: String = "",
    val googleConfigured: Boolean = false,
    val googleEmail: String? = null,
    val version: String = "",
    /** Microsoft: signed-in account name, null when signed out. */
    val microsoftAccount: String? = null,
    val microsoftConfigured: Boolean = true,
    /** Subtitle for the Claude API row, e.g. "Key saved · Opus 5.5 High". */
    val claudeSummary: String = "Add a key to chat in the launcher",
)

data class OptionsCallbacks(
    val close: () -> Unit = {},
    val setTheme: (LauncherThemeChoice) -> Unit = {},
    val setShowFavourites: (Boolean) -> Unit = {},
    val setHaptics: (Boolean) -> Unit = {},
    val editTiles: () -> Unit = {},
    val addTile: () -> Unit = {},
    val resetTiles: () -> Unit = {},
    val notificationAccess: () -> Unit = {},
    val permissionsTour: () -> Unit = {},
    val openSystemSettings: (io.github.ghostedlol.ultilauncher.system.SettingsShortcut) -> Unit = {},
    val calendarAccess: () -> Unit = {},
    val locationAccess: () -> Unit = {},
    val googleAccount: () -> Unit = {},
    val authenticator: () -> Unit = {},
    val defaultHome: () -> Unit = {},
    val toggleShellBar: () -> Unit = {},
    val usageAccess: () -> Unit = {},
    val overlayAccess: () -> Unit = {},
    val toggleHideSystemUi: () -> Unit = {},
    val safeMode: () -> Unit = {},
    val browserSettings: () -> Unit = {},
    val appInfo: () -> Unit = {},
    val passwords: () -> Unit = {},
    val importCookies: () -> Unit = {},
    /** Connect when signed out, disconnect when signed in, copy setup values when not configured. */
    val microsoftAccount: () -> Unit = {},
    val claudeSettings: () -> Unit = {},
)

/** Launcher options: theme, home tiles, access and system settings. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun OptionsScreen(state: OptionsState, callbacks: OptionsCallbacks, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Column(
        modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Launcher options", style = type.serif(26.sp), modifier = Modifier.weight(1f).semantics { heading() })
            Box(
                Modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape).background(LauncherColors.SearchPill)
                    .clickable(onClickLabel = "Close options", role = Role.Button, onClick = callbacks.close),
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(LineIcons.CLOSE, LauncherColors.IconLight, size = 18.dp, contentDescription = "Close")
            }
        }

        Section("Theme")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LauncherThemeChoice.entries.forEach { choice ->
                ThemeSwatch(choice, selected = choice == state.theme, Modifier.weight(1f)) { callbacks.setTheme(choice) }
            }
        }

        Section("Home")
        Group {
            OptionRow(LineIcons.PENCIL, LauncherColors.IconOrange, "Edit tiles", "Move, resize, remove · or long-press any tile", onClick = callbacks.editTiles)
            Divider()
            OptionRow(LineIcons.PLUS, LauncherColors.IconGreen, "Add a tile", "Messages, video, stocks, web tab, weather…", onClick = callbacks.addTile)
            Divider()
            OptionRow(LineIcons.REFRESH, LauncherColors.IconRed, "Reset home layout", "Back to the default tiles", onClick = callbacks.resetTiles)
            Divider()
            OptionRow(
                LineIcons.HOME, LauncherColors.IconBlue, "Show favourites",
                "The app row above search · hidden while none are set",
                toggle = state.showFavourites, onClick = { callbacks.setShowFavourites(!state.showFavourites) },
            )
            Divider()
            OptionRow(
                LineIcons.PHONE, LauncherColors.IconPurple, "Haptics",
                "Vibration feedback for drags, long-presses and primary actions",
                toggle = state.haptics, onClick = { callbacks.setHaptics(!state.haptics) },
            )
        }

        Section("Browser")
        Group {
            OptionRow(LineIcons.GLOBE, LauncherColors.IconBlue, "Browser settings", "Ad blocker, pop-ups, desktop site, search engine, clear data", onClick = callbacks.browserSettings)
            Divider()
            OptionRow(LineIcons.KEY, LauncherColors.IconGreen, "Passwords", "Saved logins, Chrome import, autofill", onClick = callbacks.passwords)
            Divider()
            OptionRow(LineIcons.GLOBE, LauncherColors.IconBlue, "Import cookies", "From a cookie export file", onClick = callbacks.importCookies)
        }

        Section("Google")
        Group {
            OptionRow(
                LineIcons.PEOPLE, LauncherColors.IconBlue, "Google account",
                when {
                    state.googleEmail != null -> "${state.googleEmail} · tap to disconnect"
                    state.googleConfigured -> "Connect for unread Gmail and recent Drive files"
                    else -> "Google sign-in isn't configured (see docs/setup.md)"
                },
                onClick = callbacks.googleAccount,
            )
            Divider()
            OptionRow(LineIcons.KEY, LauncherColors.IconPurple, "Authenticator", "Codes behind your fingerprint or screen lock", onClick = callbacks.authenticator)
        }

        Section("Access")
        Group {
            OptionRow(LineIcons.CHECK, LauncherColors.IconGreen, "Permissions tour", "Every permission in one place, with what it unlocks", onClick = callbacks.permissionsTour)
            Divider()
            OptionRow(
                LineIcons.BELL, LauncherColors.IconYellow, "Notification access",
                "Messages, notifications, Gmail and now playing",
                status = state.notificationAccess, onClick = callbacks.notificationAccess,
            )
            Divider()
            OptionRow(LineIcons.CALENDAR, LauncherColors.IconBlue, "Calendar", "Events on the Google tile", status = state.calendarAccess, onClick = callbacks.calendarAccess)
            Divider()
            OptionRow(LineIcons.MAP, LauncherColors.IconTeal, "Approximate location", "Local weather", status = state.locationAccess, onClick = callbacks.locationAccess)
        }
        Text(
            "If Android says notification access is restricted: App info → ⋮ → Allow restricted settings, then try again.",
            style = type.ui(12.sp, LauncherColors.Placeholder),
            modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
        )

        Section("Tab bar")
        Group {
            OptionRow(
                LineIcons.HOME, LauncherColors.IconPurple, "Custom tab bar",
                "Hides Android's navigation bar in the launcher and draws open apps and tabs instead",
                status = state.shellBar, onClick = callbacks.toggleShellBar,
            )
            Divider()
            OptionRow(
                LineIcons.CLIPBOARD, LauncherColors.IconBlue, "Usage access",
                "Lists apps you open outside the launcher. Not needed for apps opened from here",
                status = state.usageAccess, onClick = callbacks.usageAccess,
            )
            Divider()
            OptionRow(
                LineIcons.MONITOR, LauncherColors.IconTeal, "Tab bar over other apps",
                "Optional accessibility service. Off by default; Android's own navigation stays",
                status = state.overlayAccess, onClick = callbacks.overlayAccess,
            )
            Divider()
            OptionRow(
                LineIcons.SETTINGS, LauncherColors.IconPurple, "Hide Android's shade, recents and nav bar",
                state.hideSystemUiStatus.ifEmpty { "Needs Shizuku running. Clears itself if Shizuku stops" },
                status = state.hideSystemUi, onClick = callbacks.toggleHideSystemUi,
            )
            Divider()
            OptionRow(
                LineIcons.REFRESH, LauncherColors.IconRed, "Safe mode: use Pixel Launcher",
                "Turns the custom bar off and opens Default home app settings",
                onClick = callbacks.safeMode,
            )
        }
        Text(
            "Without Shizuku, Android doesn't let a launcher remove gesture navigation or the system bar inside other apps.",
            style = type.ui(12.sp, LauncherColors.Placeholder),
            modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
        )
        Section("Claude")
        Group {
            OptionRow(LineIcons.KEY, LauncherColors.IconPurple, "Claude API key and model", state.claudeSummary, onClick = callbacks.claudeSettings)
        }

        Section("Accounts")
        Group {
            val account = state.microsoftAccount
            OptionRow(
                LineIcons.GRID, LauncherColors.IconBlue, "Microsoft account",
                when {
                    !state.microsoftConfigured -> "Not set up. Tap to copy this build's signature hash for Azure."
                    account != null -> account
                    else -> "Outlook unread and Teams meetings on the Microsoft tile"
                },
                trailing = when {
                    !state.microsoftConfigured -> "Copy"
                    account != null -> "Disconnect"
                    else -> "Connect"
                },
                onClick = callbacks.microsoftAccount,
            )
        }
        Section("System")
        Group {
            OptionRow(LineIcons.HOME, LauncherColors.IconPurple, "Default home app", "Choose UltiLauncher as your home screen", onClick = callbacks.defaultHome)
            Divider()
            OptionRow(LineIcons.SETTINGS, LauncherColors.IconLightStatic, "App info", "Permissions, storage, restricted settings", onClick = callbacks.appInfo)
        }
        Section("Android settings")
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            io.github.ghostedlol.ultilauncher.system.AndroidSettings.shortcuts.forEach { shortcut ->
                Row(
                    Modifier
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(LauncherColors.Tile)
                        .clickable(role = Role.Button, onClickLabel = "Open ${shortcut.label} settings") { callbacks.openSystemSettings(shortcut) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LineIcon(shortcut.icon, LauncherColors.IconLight, size = 15.dp)
                    Text(shortcut.label, style = type.ui(13.sp, LauncherColors.Text))
                }
            }
        }
        if (state.version.isNotEmpty()) {
            Text("UltiLauncher ${state.version}", style = type.ui(12.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 20.dp, start = 4.dp))
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(
        text,
        style = LauncherTheme.type.ui(13.sp, LauncherColors.Placeholder),
        modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(LauncherShapes.Tile).background(LauncherColors.Tile)) { content() }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 62.dp), thickness = 1.dp, color = LauncherColors.Divider)

@Composable
private fun OptionRow(icon: String, color: Color, title: String, subtitle: String, status: Boolean? = null, toggle: Boolean? = null, trailing: String? = null, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().clickable(role = if (toggle != null) Role.Switch else Role.Button, onClick = { if (toggle != null) haptics.toggle(!toggle); onClick() })
            .semantics { if (toggle != null) toggleableState = ToggleableState(toggle) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconChip(icon, color, size = 34.dp, iconSize = 17.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = type.ui(15.sp, weight = FontWeight.Medium))
            Text(subtitle, style = type.ui(12.sp, LauncherColors.TextMuted))
        }
        if (toggle != null) {
            Switch(checked = toggle, onCheckedChange = null)
        } else if (trailing != null) {
            Text(trailing, style = type.ui(12.sp, LauncherColors.Accent, FontWeight.Medium))
        } else when (status) {
            true -> Text("On", style = type.ui(12.sp, LauncherColors.Online, FontWeight.Medium))
            false -> Text("Allow", style = type.ui(12.sp, LauncherColors.Accent, FontWeight.Medium))
            null -> LineIcon(LineIcons.CHEVRON_RIGHT, LauncherColors.Placeholder, size = 14.dp)
        }
    }
}

@Composable
private fun ThemeSwatch(choice: LauncherThemeChoice, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = choice.palette
    Column(
        modifier
            .semantics { this.selected = selected }
            .clickable(onClickLabel = "Use ${choice.label} theme", role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(p.background)
                .border(if (selected) 2.dp else 1.dp, if (selected) p.accent else Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.width(20.dp).height(12.dp).clip(RoundedCornerShape(3.dp)).background(p.accent))
            Box(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(6.dp)).background(p.tile))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(6.dp)).background(p.tile))
                Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(6.dp)).background(p.tile))
            }
        }
        Text(choice.label, style = LauncherTheme.type.ui(12.sp, if (selected) LauncherColors.Text else LauncherColors.TextMuted))
    }
}
