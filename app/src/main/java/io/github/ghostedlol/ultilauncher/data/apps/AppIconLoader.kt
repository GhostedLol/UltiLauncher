package io.github.ghostedlol.ultilauncher.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Renders app icons as full-bleed squares; the UI clips them to the launcher's 15/52 squircle
 * so every icon shares the mockups' shape instead of the system mask.
 */
@Singleton
class AppIconLoader @Inject constructor(@ApplicationContext private val context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val cache = LruCache<String, ImageBitmap>(400)

    fun cached(entry: AppEntry, sizePx: Int): ImageBitmap? = cache.get(cacheKey(entry, sizePx))

    suspend fun load(entry: AppEntry, sizePx: Int): ImageBitmap? {
        cached(entry, sizePx)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val user = userManager.getUserForSerialNumber(entry.userSerial) ?: return@runCatching null
                val intent = Intent(Intent.ACTION_MAIN).setClassName(entry.packageName, entry.className)
                val info = launcherApps.resolveActivity(intent, user) ?: return@runCatching null
                val density = context.resources.displayMetrics.densityDpi
                // Work-profile icons need the system badge, which only the badged drawable carries.
                val drawable = if (user == Process.myUserHandle()) info.getIcon(density) else info.getBadgedIcon(density)
                render(drawable, sizePx).asImageBitmap().also { cache.put(cacheKey(entry, sizePx), it) }
            }.getOrNull()
        }
    }

    fun clear() = cache.evictAll()

    private fun cacheKey(entry: AppEntry, sizePx: Int) = "${entry.key}@$sizePx"

    private fun render(drawable: Drawable, size: Int): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        if (drawable is AdaptiveIconDrawable) {
            // Adaptive layers are 108dp with the middle 72dp visible: overhang a quarter each side.
            val inset = size / 4
            val bounds = Rect(-inset, -inset, size + inset, size + inset)
            drawable.background?.apply { setBounds(bounds); draw(canvas) }
            drawable.foreground?.apply { setBounds(bounds); draw(canvas) }
        } else {
            canvas.drawColor(LEGACY_BACKGROUND)
            val pad = size / 8
            drawable.setBounds(pad, pad, size - pad, size - pad)
            drawable.draw(canvas)
        }
        return bitmap
    }

    private companion object {
        const val LEGACY_BACKGROUND = 0xFF2A2A2A.toInt()
    }
}
