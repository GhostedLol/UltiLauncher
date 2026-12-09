package io.github.ghostedlol.ultilauncher.data.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.data.settings.SettingsRepository
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import io.github.ghostedlol.ultilauncher.shell.apps.AppManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.text.Collator
import javax.inject.Inject
import javax.inject.Singleton

/** Launchable apps in every profile, kept current through LauncherApps callbacks. */
@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val iconLoader: AppIconLoader,
    settings: SettingsRepository,
    private val appManager: AppManager,
    @ApplicationScope scope: CoroutineScope,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    /** Installed apps as the system reports them, before user category overrides. */
    private val installed = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackageAdded(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackageChanged(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                trySend(Unit)
            }
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                trySend(Unit)
            }
        }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        trySend(Unit)
        awaitClose { launcherApps.unregisterCallback(callback) }
    }
        .conflate()
        .map {
            iconLoader.clear()
            load()
        }
        .flowOn(Dispatchers.IO)

    /** Null while the first load runs. Categories include the user's overrides. */
    val apps: StateFlow<List<AppEntry>?> = combine(installed, settings.categoryOverrides) { apps, overrides ->
        if (overrides.isEmpty()) apps else apps.map { app -> overrides[app.key]?.let { app.copy(category = it) } ?: app }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private fun load(): List<AppEntry> {
        val collator = Collator.getInstance()
        return launcherApps.profiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user)
                .filter { it.componentName.packageName != context.packageName }
                .map { info ->
                    val pkg = info.componentName.packageName
                    val label = info.label.toString()
                    val declared = info.applicationInfo.category
                    AppEntry(
                        packageName = pkg,
                        className = info.componentName.className,
                        label = label,
                        userSerial = serial,
                        category = AppClassifier.classify(pkg, label, declared),
                        declaredCategory = declared,
                    )
                }
        }.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    fun user(entry: AppEntry): UserHandle? = userManager.getUserForSerialNumber(entry.userSerial)

    fun component(entry: AppEntry) = ComponentName(entry.packageName, entry.className)

    fun launch(entry: AppEntry, sourceBounds: Rect? = null) {
        val user = user(entry) ?: return
        val (origin, options) = io.github.ghostedlol.ultilauncher.system.LaunchOrigin.take()
        val started = runCatching {
            launcherApps.startMainActivity(component(entry), user, sourceBounds ?: origin, options)
        }.recoverCatching {
            // A ROM that rejects the custom animation still gets a plain launch.
            launcherApps.startMainActivity(component(entry), user, sourceBounds, null)
        }.isSuccess
        // Every app launch from home, drawer, search and favourites ends up here: tell the app manager.
        if (started) appManager.recordLaunch(entry.packageName, entry.className, entry.userSerial, entry.label)
    }

    fun openAppInfo(entry: AppEntry) {
        val user = user(entry) ?: return
        runCatching { launcherApps.startAppDetailsActivity(component(entry), user, null, null) }
    }

    fun uninstall(entry: AppEntry) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", entry.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
