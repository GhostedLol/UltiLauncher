package io.github.ghostedlol.ultilauncher.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.options.ThemeSwatch
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
import io.github.ghostedlol.ultilauncher.ui.theme.Motion
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** What the welcome flow shows; read fresh each time the launcher resumes. */
data class WelcomeState(
    val partOfDay: String = "evening",
    val isDefaultHome: Boolean = false,
    val theme: LauncherThemeChoice = LauncherThemeChoice.Default,
    val wallpaper: Boolean = false,
    val notificationAccess: Boolean = false,
    val calendarAccess: Boolean = false,
    val locationAccess: Boolean = false,
    val claudeKey: Boolean = false,
)

data class WelcomeCallbacks(
    val setDefaultHome: () -> Unit = {},
    val setTheme: (LauncherThemeChoice) -> Unit = {},
    val setWallpaper: (Boolean) -> Unit = {},
    val notificationAccess: () -> Unit = {},
    val calendarAccess: () -> Unit = {},
    val locationAccess: () -> Unit = {},
    val claudeKey: () -> Unit = {},
    val finish: () -> Unit = {},
)

private const val STEPS = 6

/**
 * First-run setup in the Claude apps' voice: serif greeting, terracotta spark, one decision per
 * page. Every step can be skipped and everything is reachable later from Launcher options.
 */
@Composable
fun WelcomeScreen(state: WelcomeState, callbacks: WelcomeCallbacks) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }
    Column(
        Modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Dots(step)
            Spacer(Modifier.weight(1f))
            if (step < STEPS - 1) {
                Text(
                    "Skip",
                    style = LauncherTheme.type.ui(14.sp, LauncherColors.TextMuted),
                    modifier = Modifier.clip(LauncherShapes.Pill).clickable(role = Role.Button, onClick = callbacks.finish).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(Motion.PAGE_MS, easing = Motion.Emphasized)) { it / 6 * dir } + fadeIn(tween(Motion.PAGE_MS))) togetherWith
                    (slideOutHorizontally(tween(Motion.PAGE_MS, easing = Motion.Emphasized)) { -it / 6 * dir } + fadeOut(tween(Motion.FADE_OUT_MS)))
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "welcome-step",
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
                when (s) {
                    0 -> Intro(state.partOfDay)
                    1 -> Page(LineIcons.HOME, "Make it your home", "Press Home and you land here. You can switch back to Pixel Launcher any time from Launcher options.") {
                        ActionRow("Set as home app", if (state.isDefaultHome) "Done" else "Choose UltiLauncher", state.isDefaultHome, callbacks.setDefaultHome)
                    }
                    2 -> Page(LineIcons.PALETTE, "Pick a look", "Warm Claude tones by default. Themes, icon shapes and wallpaper live in Launcher options too.") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LauncherThemeChoice.entries.forEach { choice ->
                                ThemeSwatch(choice, choice == state.theme, Modifier.weight(1f)) { callbacks.setTheme(choice) }
                            }
                        }
                        Row(
                            Modifier.padding(top = 18.dp).fillMaxWidth().clip(LauncherShapes.Tile).background(LauncherColors.Tile)
                                .clickable(role = Role.Switch) { callbacks.setWallpaper(!state.wallpaper) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Show my wallpaper", style = LauncherTheme.type.ui(15.sp, weight = FontWeight.Medium))
                                Text("Dimmed behind home so tiles stay readable", style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted))
                            }
                            Switch(checked = state.wallpaper, onCheckedChange = null)
                        }
                    }
                    3 -> Page(LineIcons.BELL, "Let it see what matters", "Each one is optional and stays on this phone.") {
                        ActionRow("Notifications", "Messages, dots on icons, now playing", state.notificationAccess, callbacks.notificationAccess)
                        ActionRow("Calendar", "Your next events on the Google tile", state.calendarAccess, callbacks.calendarAccess)
                        ActionRow("Approximate location", "Local weather", state.locationAccess, callbacks.locationAccess)
                    }
                    4 -> Page(LineIcons.SPARK, "Claude, built in", "Chat, summaries of your notifications and “ask about my screen” use your own Anthropic API key, stored encrypted on this phone. Without one, the Claude tile opens claude.ai.") {
                        ActionRow("Add an API key", if (state.claudeKey) "Key saved" else "Optional · you can do this later", state.claudeKey, callbacks.claudeKey)
                    }
                    else -> Done()
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) {
                Text(
                    "Back",
                    style = LauncherTheme.type.ui(15.sp, LauncherColors.TextMuted),
                    modifier = Modifier.clip(LauncherShapes.Pill).clickable(role = Role.Button) { step-- }.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            val last = step == STEPS - 1
            Box(
                Modifier
                    .height(52.dp)
                    .clip(LauncherShapes.Pill)
                    .background(LauncherColors.Accent)
                    .clickable(role = Role.Button) { if (last) callbacks.finish() else step++ }
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (step) { 0 -> "Get started"; STEPS - 1 -> "Start using UltiLauncher"; else -> "Continue" },
                    style = LauncherTheme.type.ui(15.sp, LauncherColors.OnAccent, FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun Dots(step: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(STEPS) { i ->
            val width by animateDpAsState(if (i == step) 20.dp else 6.dp, tween(Motion.PAGE_MS, easing = Motion.Emphasized), label = "dot")
            Box(
                Modifier.height(6.dp).width(width).clip(CircleShape)
                    .background(if (i <= step) LauncherColors.Accent else LauncherColors.Handle),
            )
        }
    }
}

/** Large terracotta starburst that turns slowly once on arrival. */
@Composable
private fun Spark(size: androidx.compose.ui.unit.Dp = 56.dp) {
    var started by rememberSaveable { mutableIntStateOf(0) }
    val angle by animateFloatAsState(if (started == 1) 45f else 0f, tween(1_400, easing = Motion.Emphasized), label = "spark")
    androidx.compose.runtime.LaunchedEffect(Unit) { started = 1 }
    LineIcon(LineIcons.SPARK, LauncherColors.Accent, Modifier.rotate(angle), size = size, strokeWidth = 2.4f)
}

@Composable
private fun Intro(partOfDay: String) {
    val type = LauncherTheme.type
    Column(Modifier.fillMaxWidth().padding(top = 40.dp)) {
        Spark(64.dp)
        Text(
            "Good $partOfDay.",
            style = type.serif(40.sp, lineHeight = 46.sp),
            modifier = Modifier.padding(top = 28.dp).semantics { heading() },
        )
        Text(
            "This is UltiLauncher: a calm home for your Pixel with Claude, your accounts and your PC one swipe away.",
            style = type.serif(20.sp, LauncherColors.TextMuted, lineHeight = 28.sp),
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            "A few quick choices and you're in. Everything here can be changed later.",
            style = type.ui(14.sp, LauncherColors.Placeholder),
            modifier = Modifier.padding(top = 22.dp),
        )
    }
}

@Composable
private fun Page(icon: String, title: String, body: String, content: @Composable ColumnScope.() -> Unit) {
    val type = LauncherTheme.type
    Column(Modifier.fillMaxWidth()) {
        IconChip(icon, LauncherColors.Accent, size = 48.dp, iconSize = 24.dp)
        Text(title, style = type.serif(32.sp, lineHeight = 38.sp), modifier = Modifier.padding(top = 22.dp).semantics { heading() })
        Text(body, style = type.ui(15.sp, LauncherColors.TextMuted), modifier = Modifier.padding(top = 10.dp, bottom = 24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String, done: Boolean, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier
            .fillMaxWidth()
            .clip(LauncherShapes.Tile)
            .background(LauncherColors.Tile)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type.ui(15.sp, weight = FontWeight.Medium))
            Text(subtitle, style = type.ui(12.sp, LauncherColors.TextMuted))
        }
        if (done) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(LauncherColors.Online.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                LineIcon(LineIcons.CHECK, LauncherColors.Online, size = 16.dp, strokeWidth = 2.2f, contentDescription = "Done")
            }
        } else {
            Text("Allow", style = type.ui(13.sp, LauncherColors.Accent, FontWeight.SemiBold))
        }
    }
}

@Composable
private fun Done() {
    val type = LauncherTheme.type
    val tips = listOf(
        Triple(LineIcons.ARROW_UP, "Pull down from the top", "Quick panel: toggles, brightness, notifications"),
        Triple(LineIcons.ARROW_LEFT, "Swipe right on home", "Workspace: tiles as floating windows"),
        Triple(LineIcons.GRID, "Swipe left on home", "All your apps, sorted into groups"),
        Triple(LineIcons.HAND, "Double tap empty space", "Locks the screen (change it in options)"),
        Triple(LineIcons.PENCIL, "Long-press anything", "Edit tiles, favourites and apps"),
        Triple(LineIcons.SEARCH, "Search does sums", "Try 15% of 80, or type wifi"),
    )
    Column(Modifier.fillMaxWidth()) {
        Spark(48.dp)
        Text("You're all set.", style = type.serif(34.sp, lineHeight = 40.sp), modifier = Modifier.padding(top = 22.dp, bottom = 20.dp).semantics { heading() })
        Column(Modifier.clip(LauncherShapes.Tile).background(LauncherColors.Tile).padding(vertical = 6.dp)) {
            tips.forEach { (icon, title, body) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(LauncherColors.IconTile), contentAlignment = Alignment.Center) {
                        LineIcon(icon, LauncherColors.IconLight, size = 16.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = type.ui(14.sp, weight = FontWeight.Medium))
                        Text(body, style = type.ui(12.sp, LauncherColors.TextMuted))
                    }
                }
            }
        }
    }
}
