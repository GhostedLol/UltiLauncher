package io.github.ghostedlol.ultilauncher.system

import android.app.ActivityOptions
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import java.lang.ref.WeakReference

/**
 * Where the last app launch was tapped, so the app can grow out of its icon (like Pixel Launcher)
 * instead of appearing from nowhere. The UI marks the icon's on-screen bounds just before it asks
 * to launch; [AppRepository][io.github.ghostedlol.ultilauncher.data.apps.AppRepository] takes it.
 * A mark older than [MAX_AGE_MS] is ignored, so a stale tap never animates a later launch.
 */
object LaunchOrigin {
    private var view: WeakReference<View>? = null
    private var bounds: Rect? = null
    private var at = 0L

    /** [bounds] are in window coordinates of [view]'s window. */
    fun mark(view: View, bounds: Rect) {
        this.view = WeakReference(view)
        this.bounds = bounds
        at = SystemClock.uptimeMillis()
    }

    /** Source bounds on screen and an options bundle that scales the app up from them, or nulls. */
    fun take(): Pair<Rect?, Bundle?> {
        val v = view?.get()
        val b = bounds
        val fresh = SystemClock.uptimeMillis() - at <= MAX_AGE_MS
        view = null
        bounds = null
        if (v == null || b == null || !fresh || b.isEmpty) return null to null
        val loc = IntArray(2)
        v.rootView.getLocationOnScreen(loc)
        val screen = Rect(b).apply { offset(loc[0], loc[1]) }
        // Coordinates for makeScaleUpAnimation are relative to the given view; use the root view.
        val options = runCatching {
            ActivityOptions.makeScaleUpAnimation(v.rootView, b.left, b.top, b.width(), b.height()).toBundle()
        }.getOrNull()
        return screen to options
    }

    private const val MAX_AGE_MS = 1_000L
}
