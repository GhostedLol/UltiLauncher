package io.github.ghostedlol.ultilauncher.browser.passwords

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/** Copies secrets with the "sensitive" flag (hidden from the clipboard preview) and clears them again. */
object SensitiveClipboard {
    private const val CLEAR_AFTER_MS = 60_000L
    private val handler = Handler(Looper.getMainLooper())
    private var clearTask: Runnable? = null

    fun copy(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text).apply {
            description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        cm.setPrimaryClip(clip)
        clearTask?.let(handler::removeCallbacks)
        val task = Runnable {
            // Only clear what we put there.
            if (cm.primaryClipDescription?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true) cm.clearPrimaryClip()
        }
        clearTask = task
        handler.postDelayed(task, CLEAR_AFTER_MS)
    }
}
