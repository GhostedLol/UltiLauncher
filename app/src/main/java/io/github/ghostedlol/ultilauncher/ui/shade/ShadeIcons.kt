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
    const val MOBILE_DATA = "M6 20v-5M10 20v-8M14 20V9M18 20V5"
    const val AIRPLANE = "M2 16l8-3V5a2 2 0 0 1 4 0v8l8 3v2l-8-2v4l3 2v1l-5-1-5 1v-1l3-2v-4l-8 2z"
    const val LOCATION = "M12 22s7-6.5 7-12a7 7 0 0 0-14 0c0 5.5 7 12 7 12zM12 12.5a2.5 2.5 0 1 0 0-5a2.5 2.5 0 0 0 0 5z"
    const val HOTSPOT = "M12 13a1 1 0 1 0 0-2a1 1 0 0 0 0 2zM8.5 15.5a5 5 0 0 1 0-7M15.5 8.5a5 5 0 0 1 0 7M5.6 18.4a9 9 0 0 1 0-12.8M18.4 5.6a9 9 0 0 1 0 12.8"
    const val DARK_THEME = "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"
    const val NFC = "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM9 16V8l6 8V8"
    const val SOUND = "M4 9h4l5-4v14l-5-4H4zM16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12"
    const val CAST = "M3 8V6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-6M3 12a8 8 0 0 1 8 8M3 16a4 4 0 0 1 4 4M3 20h.01"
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
        QuickKind.MobileData -> MOBILE_DATA
        QuickKind.Airplane -> AIRPLANE
        QuickKind.Location -> LOCATION
        QuickKind.Hotspot -> HOTSPOT
        QuickKind.DarkTheme -> DARK_THEME
        QuickKind.Nfc -> NFC
        QuickKind.Sound -> SOUND
        QuickKind.Cast -> CAST
    }
}
