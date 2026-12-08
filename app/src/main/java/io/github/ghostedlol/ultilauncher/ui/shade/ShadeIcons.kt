package io.github.ghostedlol.ultilauncher.ui.shade

import io.github.ghostedlol.ultilauncher.data.quick.QuickKind

/** Line icons for the shade, from docs/mockups/FinalShade.dc.html (arc flags spaced out). */
object ShadeIcons {
    const val WIFI = "M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0M12 19.5h.01"
    const val BLUETOOTH = "M7 7l10 10-5 5V2l5 5L7 17"
    const val FLASHLIGHT = "M8 3h8l-1 5H9zM9 8h6v13H9zM12 12v3"
    const val DND = "M12 21a9 9 0 1 1 0-18a9 9 0 0 1 0 18zM8 12h8"
    const val ROTATE = "M4 12a8 8 0 0 1 14-5.3M20 12a8 8 0 0 1-14 5.3M18 3v4h-4M6 21v-4h4"
    const val BATTERY_SAVER = "M3 8h16v8H3zM21 11v2"
    const val BRIGHTNESS = "M12 16a4 4 0 1 0 0-8a4 4 0 0 0 0 8zM12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.4 1.4M17.6 17.6L19 19M5 19l1.4-1.4M17.6 6.4L19 5"
    const val SCREENSHOT = "M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3"
    const val SUMMARISE = "M4 6h16M4 12h10M4 18h7"

    fun forKind(kind: QuickKind): String = when (kind) {
        QuickKind.Internet -> WIFI
        QuickKind.Bluetooth -> BLUETOOTH
        QuickKind.Flashlight -> FLASHLIGHT
        QuickKind.Dnd -> DND
        QuickKind.Rotate -> ROTATE
        QuickKind.Battery -> BATTERY_SAVER
    }
}
