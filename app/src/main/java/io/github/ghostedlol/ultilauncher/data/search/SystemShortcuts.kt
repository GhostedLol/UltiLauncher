package io.github.ghostedlol.ultilauncher.data.search

import android.provider.Settings

/** A system settings page that search can open directly ("wifi", "battery", "dark"…). */
enum class SystemShortcut(val label: String, val action: String, val keywords: List<String>) {
    Wifi("Wi-Fi", Settings.ACTION_WIFI_SETTINGS, listOf("wifi", "wi-fi", "wireless", "network", "internet")),
    Bluetooth("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, listOf("bluetooth", "headphones", "pair")),
    MobileData("Mobile network", Settings.ACTION_NETWORK_OPERATOR_SETTINGS, listOf("mobile", "data", "sim", "cellular", "carrier")),
    Hotspot("Hotspot & tethering", "android.settings.TETHER_SETTINGS", listOf("hotspot", "tether")),
    Display("Display", Settings.ACTION_DISPLAY_SETTINGS, listOf("display", "brightness", "screen", "dark", "refresh")),
    Sound("Sound & vibration", Settings.ACTION_SOUND_SETTINGS, listOf("sound", "volume", "ringtone", "vibration", "vibrate")),
    Battery("Battery", Intent_BATTERY, listOf("battery", "power", "charging", "saver")),
    Storage("Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, listOf("storage", "space", "files")),
    Apps("Apps", Settings.ACTION_APPLICATION_SETTINGS, listOf("apps", "applications", "default apps")),
    Notifications("Notifications", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS, listOf("notifications", "alerts")),
    Wallpaper("Wallpaper & style", Intent_WALLPAPER, listOf("wallpaper", "style", "background", "theme")),
    Security("Security & privacy", Settings.ACTION_SECURITY_SETTINGS, listOf("security", "privacy", "lock", "fingerprint", "face")),
    Location("Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS, listOf("location", "gps")),
    Accessibility("Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS, listOf("accessibility")),
    DateTime("Date & time", Settings.ACTION_DATE_SETTINGS, listOf("date", "time", "clock", "timezone")),
    Language("Languages & input", Settings.ACTION_LOCALE_SETTINGS, listOf("language", "keyboard", "locale")),
    Developer("Developer options", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, listOf("developer", "usb debugging", "adb")),
    About("About phone", Settings.ACTION_DEVICE_INFO_SETTINGS, listOf("about", "phone", "build", "version", "android version")),
    Dnd("Do Not Disturb", Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, listOf("dnd", "do not disturb", "silent", "focus")),
    Nfc("NFC & payments", Settings.ACTION_NFC_SETTINGS, listOf("nfc", "payment", "tap to pay")),
    ;

    companion object {
        /** Shortcuts whose label or a keyword starts with [query] (at least 3 letters), best first. */
        fun match(query: String, limit: Int = 3): List<SystemShortcut> {
            val q = query.trim().lowercase()
            if (q.length < 3) return emptyList()
            return entries.mapNotNull { s ->
                val label = s.label.lowercase()
                val score = when {
                    label == q -> 0
                    label.startsWith(q) -> 1
                    s.keywords.any { it == q } -> 2
                    s.keywords.any { it.startsWith(q) } -> 3
                    label.split(' ', '-').any { it.startsWith(q) } -> 4
                    else -> null
                }
                score?.let { s to it }
            }.sortedBy { it.second }.take(limit).map { it.first }
        }
    }
}

private const val Intent_BATTERY = "android.intent.action.POWER_USAGE_SUMMARY"
private const val Intent_WALLPAPER = "android.intent.action.SET_WALLPAPER"
