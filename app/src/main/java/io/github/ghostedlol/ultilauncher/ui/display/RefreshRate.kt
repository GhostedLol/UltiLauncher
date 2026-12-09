package io.github.ghostedlol.ultilauncher.ui.display

import android.view.Display
import android.view.Window

/** A display mode reduced to what the choice needs. */
data class ModeInfo(val id: Int, val width: Int, val height: Int, val refreshRate: Float)

object RefreshRate {
    /**
     * The id of the fastest mode with the same resolution as [current], or null when [current] is
     * already (about) the fastest, so there is nothing to request. Other resolutions are never
     * chosen, so the panel does not change size.
     */
    fun pickHighest(current: ModeInfo, modes: List<ModeInfo>): Int? {
        val best = modes
            .filter { it.width == current.width && it.height == current.height }
            .maxByOrNull { it.refreshRate }
            ?: return null
        return if (best.refreshRate > current.refreshRate + 0.5f) best.id else null
    }

    private fun Display.Mode.info() = ModeInfo(modeId, physicalWidth, physicalHeight, refreshRate)

    /**
     * Asks for the display's fastest mode while this window is visible. The panel and ROM still
     * decide the real rate (adaptive refresh, battery saver and thermal limits can lower it).
     */
    fun request(window: Window, display: Display?) {
        display ?: return
        val id = pickHighest(display.mode.info(), display.supportedModes.map { it.info() }) ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = id }
    }

    /** Hands the choice back to the system. */
    fun clear(window: Window) {
        if (window.attributes.preferredDisplayModeId != 0) {
            window.attributes = window.attributes.apply { preferredDisplayModeId = 0 }
        }
    }
}
