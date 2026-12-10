package io.github.ghostedlol.ultilauncher.shell.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs

/**
 * A narrow invisible window on the right edge, over other apps: swiping it leftwards runs the
 * chosen shortcut. It asks Android to leave back gestures off itself, so the left edge (and the
 * rest of the right one) still goes back.
 */
class EdgeSwipeWindow(private val context: Context, private val windowManager: WindowManager) {
    private var view: View? = null

    fun show(onSwipe: () -> Unit) {
        hide()
        val density = context.resources.displayMetrics.density
        val travel = TRAVEL_DP * density
        val edge = object : View(context) {
            private var startX = 0f
            private var startY = 0f
            private var fired = false

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.rawX
                        startY = event.rawY
                        fired = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val left = startX - event.rawX
                        if (!fired && left > travel && left > abs(event.rawY - startY)) {
                            fired = true
                            onSwipe()
                        }
                    }
                }
                return true
            }

            override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
                super.onLayout(changed, l, t, r, b)
                systemGestureExclusionRects = listOf(Rect(0, 0, r - l, b - t))
            }
        }
        val height = context.resources.displayMetrics.heightPixels * HEIGHT_SHARE
        val params = WindowManager.LayoutParams(
            (WIDTH_DP * density).toInt(),
            height.toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Middle to lower screen, where a thumb reaches.
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            y = (height / 5).toInt()
            title = "UltiLauncher edge swipe"
        }
        runCatching { windowManager.addView(edge, params) }.onSuccess { view = edge }
    }

    fun hide() {
        val current = view ?: return
        view = null
        runCatching { windowManager.removeView(current) }
    }

    private companion object {
        const val WIDTH_DP = 18f
        const val HEIGHT_SHARE = 0.5f
        const val TRAVEL_DP = 40f
    }
}
