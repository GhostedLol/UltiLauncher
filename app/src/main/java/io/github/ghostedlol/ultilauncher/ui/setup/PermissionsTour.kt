package io.github.ghostedlol.ultilauncher.ui.setup

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.ghostedlol.ultilauncher.notifications.LauncherNotificationListener
import io.github.ghostedlol.ultilauncher.shell.overlay.ShellAccessibilityService
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** How a permission is granted: a runtime prompt, a system settings page, or the home role. */
sealed interface Grant {
    data class Runtime(val permissions: List<String>) : Grant
    data class SettingsPage(val intent: (Context) -> Intent, val fallback: (Context) -> Intent) : Grant
    data object HomeRole : Grant
}

/** One row of the tour: everything the launcher can ask for, and why. */
data class TourPermission(
    val id: String,
    val title: String,
    val reason: String,
    val icon: String,
    val color: Color,
    val grant: Grant,
    val granted: (Context) -> Boolean,
    /** Only for extras most people skip (shown under "Optional"). */
    val optional: Boolean = false,
)

object TourPermissions {
    private fun runtimeGranted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun packageUri(context: Context) = Uri.fromParts("package", context.packageName, null)

    val photoPermissions: List<String> =
        if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.READ_MEDIA_IMAGES) else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    /** Every permission and special access in the manifest that the user has to allow. */
    val all: List<TourPermission> = listOf(
        TourPermission(
            "home", "Default home app", "Makes UltiLauncher your Home button and home screen",
            LineIcons.HOME, LauncherColors.IconPurple, Grant.HomeRole,
            granted = { it.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true },
        ),
        TourPermission(
            "notifications", "Notification access", "Messages, People, notifications, replies and now playing",
            LineIcons.BELL, LauncherColors.IconYellow,
            Grant.SettingsPage(
                intent = { c ->
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, LauncherNotificationListener.component(c).flattenToString())
                },
                fallback = { Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
            ),
            granted = LauncherNotificationListener::hasAccess,
        ),
        TourPermission(
            "usage", "Usage access", "Recent apps, the tab bar and the Continue list",
            LineIcons.CHART, LauncherColors.IconTeal,
            Grant.SettingsPage(
                intent = { c -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri(c)) },
                fallback = { Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS) },
            ),
            granted = { c ->
                c.getSystemService(AppOpsManager::class.java)
                    ?.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
            },
        ),
        TourPermission(
            "calendar", "Calendar", "Upcoming events on the Google and calendar tiles",
            LineIcons.CALENDAR, LauncherColors.IconBlue, Grant.Runtime(listOf(Manifest.permission.READ_CALENDAR)),
            granted = { runtimeGranted(it, Manifest.permission.READ_CALENDAR) },
        ),
        TourPermission(
            "location", "Approximate location", "Local weather",
            LineIcons.MAP, LauncherColors.IconGreen, Grant.Runtime(listOf(Manifest.permission.ACCESS_COARSE_LOCATION)),
            granted = { runtimeGranted(it, Manifest.permission.ACCESS_COARSE_LOCATION) },
        ),
        TourPermission(
            "photos", "Photos", "Your newest pictures on the Photos tile",
            LineIcons.CAMERA, LauncherColors.IconPink, Grant.Runtime(photoPermissions),
            granted = { c ->
                photoPermissions.all { runtimeGranted(c, it) } ||
                    (Build.VERSION.SDK_INT >= 34 && runtimeGranted(c, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
            },
        ),
        TourPermission(
            "system_settings", "Modify system settings", "Brightness and auto-rotate in the shade",
            LineIcons.SUN, LauncherColors.IconOrange,
            Grant.SettingsPage(
                intent = { c -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri(c)) },
                fallback = { Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS) },
            ),
            granted = { Settings.System.canWrite(it) },
        ),
        TourPermission(
            "dnd", "Do Not Disturb access", "The Do Not Disturb toggle in the shade",
            LineIcons.BELL, LauncherColors.IconRed,
            Grant.SettingsPage(
                intent = { Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) },
                fallback = { Intent(Settings.ACTION_SETTINGS) },
            ),
            granted = { it.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true },
        ),
        TourPermission(
            "accessibility", "Tab bar over other apps", "Shows your tab bar on top of other apps (accessibility service)",
            LineIcons.GRID, LauncherColors.IconLightStatic,
            Grant.SettingsPage(
                intent = { Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                fallback = { Intent(Settings.ACTION_SETTINGS) },
            ),
            granted = ShellAccessibilityService::isEnabled,
            optional = true,
        ),
    )
}

/**
 * The permissions tour: shown on first run and from Launcher options. Lists every permission
 * the launcher uses with what it unlocks, its state, and a button to allow it.
 */
@Composable
fun PermissionsTour(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val type = LauncherTheme.type
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose { }
    }
    val runtime = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { checks++ }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { checks++ }
    val states = remember(checks) { TourPermissions.all.associate { it.id to it.granted(context) } }

    fun request(p: TourPermission) {
        when (val g = p.grant) {
            is Grant.Runtime -> runtime.launch(g.permissions.toTypedArray())
            Grant.HomeRole -> {
                val rm = context.getSystemService(RoleManager::class.java)
                val intent = if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) rm.createRequestRoleIntent(RoleManager.ROLE_HOME) else Intent(Settings.ACTION_HOME_SETTINGS)
                runCatching { role.launch(intent) }.onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
            is Grant.SettingsPage -> {
                val ok = runCatching { context.startActivity(g.intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
                if (!ok) runCatching { context.startActivity(g.fallback(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }

    val needed = TourPermissions.all.filterNot { it.optional }
    val next = needed.firstOrNull { states[it.id] != true }
    val on = needed.count { states[it.id] == true }
    BackHandler(onBack = onDone)
    Column(
        modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp),
    ) {
        Text("Set up UltiLauncher", style = type.serif(28.sp), modifier = Modifier.padding(top = 24.dp))
        Text(
            "Allow what you want to use. Each one is optional and can be changed later in Launcher options.",
            style = type.ui(13.sp, LauncherColors.TextMuted),
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
        )
        Text("$on of ${needed.size} allowed", style = type.ui(12.sp, LauncherColors.Accent, FontWeight.Medium), modifier = Modifier.padding(bottom = 12.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(needed, key = { it.id }) { p -> PermissionRow(p, states[p.id] == true) { request(p) } }
            item { Text("Optional", style = type.ui(12.sp, LauncherColors.TextMuted, FontWeight.Medium), modifier = Modifier.padding(top = 10.dp, start = 4.dp)) }
            items(TourPermissions.all.filter { it.optional }, key = { it.id }) { p -> PermissionRow(p, states[p.id] == true) { request(p) } }
            item {
                Text(
                    "If Android says a setting is restricted: App info → ⋮ → Allow restricted settings, then try again.",
                    style = type.ui(12.sp, LauncherColors.Placeholder),
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp, bottom = 8.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (next == null) "" else "Skip",
                style = type.ui(14.sp, LauncherColors.TextMuted),
                modifier = Modifier.clip(CircleShape).clickable(enabled = next != null, role = Role.Button, onClick = onDone).padding(horizontal = 14.dp, vertical = 10.dp),
            )
            if (next != null) AccentPill("Allow ${next.title.lowercase()}", { request(next) }) else AccentPill("Done", onDone)
        }
    }
}

@Composable
private fun PermissionRow(p: TourPermission, granted: Boolean, onAllow: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LauncherColors.Tile)
            .clickable(enabled = !granted, role = Role.Button, onClickLabel = "Allow ${p.title}", onClick = onAllow)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(p.color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            LineIcon(p.icon, p.color, size = 18.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(p.title, style = type.ui(14.sp, LauncherColors.Text, FontWeight.Medium))
            Text(p.reason, style = type.ui(12.sp, LauncherColors.TextMuted))
        }
        if (granted) {
            LineIcon(LineIcons.CHECK, LauncherColors.Online, size = 18.dp, contentDescription = "Allowed")
        } else {
            Text("Allow", style = type.ui(13.sp, LauncherColors.Accent, FontWeight.Medium))
        }
    }
}
