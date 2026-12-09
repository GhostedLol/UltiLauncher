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
    const val HOTSPOT = "M12 14a2 2 0 1 0 0-4a2 2 0 0 0 0 4zM12 14v7M8.5 8.5a5 5 0 0 0 0 7M15.5 8.5a5 5 0 0 1 0 7M5.6 5.6a9 9 0 0 0 0 12.8M18.4 5.6a9 9 0 0 1 0 12.8"
    const val LOCATION = "M12 21s7-6.2 7-11.5a7 7 0 1 0-14 0C5 14.8 12 21 12 21zM12 12a2.5 2.5 0 1 0 0-5a2.5 2.5 0 0 0 0 5z"
    const val AIRPLANE = "M10.5 13.5L3 11l1-1.5 8 .5 4-6 2 .5-2 6.5 5 .5v2l-6.5.5-2.5 6-1.5-.5z"
    const val SOUND = "M4 9v6h4l5 4V5L8 9zM16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12"
    const val DARK = "M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z"
    const val THERMOMETER = "M14 14.8V5a2 2 0 1 0-4 0v9.8a4 4 0 1 0 4 0zM12 9v7"

    fun forKind(kind: QuickKind): String = when (kind) {
        QuickKind.Internet -> WIFI
        QuickKind.Bluetooth -> BLUETOOTH
        QuickKind.Flashlight -> FLASHLIGHT
        QuickKind.Dnd -> DND
        QuickKind.Rotate -> ROTATE
        QuickKind.Battery -> BATTERY_SAVER
        QuickKind.Hotspot -> HOTSPOT
        QuickKind.Location -> LOCATION
        QuickKind.Airplane -> AIRPLANE
        QuickKind.Sound -> SOUND
        QuickKind.DarkTheme -> DARK
        QuickKind.Temperature -> THERMOMETER
    }
}
