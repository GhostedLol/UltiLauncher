package io.github.ghostedlol.ultilauncher.system

import android.content.Intent
import android.provider.Settings
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeIcons

/** A page of Android's own Settings app that the launcher can jump straight to. */
data class SettingsShortcut(val label: String, val icon: String, val action: String, val fallback: String = Settings.ACTION_SETTINGS) {
    fun intent(): Intent = Intent(action)
    fun fallbackIntent(): Intent = Intent(fallback)
}

/** Android settings shortcuts, most used first (the tile shows as many as fit). */
object AndroidSettings {
    val shortcuts = listOf(
        SettingsShortcut("Wi-Fi", ShadeIcons.WIFI, Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS),
        SettingsShortcut("Bluetooth", ShadeIcons.BLUETOOTH, Settings.ACTION_BLUETOOTH_SETTINGS),
        SettingsShortcut("Display", ShadeIcons.BRIGHTNESS, Settings.ACTION_DISPLAY_SETTINGS),
        SettingsShortcut("Sound", LineIcons.MUSIC, Settings.ACTION_SOUND_SETTINGS),
        SettingsShortcut("Battery", LineIcons.BATTERY, Intent.ACTION_POWER_USAGE_SUMMARY, Settings.ACTION_BATTERY_SAVER_SETTINGS),
        SettingsShortcut("Apps", LineIcons.GRID, Settings.ACTION_APPLICATION_SETTINGS),
        SettingsShortcut("Notifications", LineIcons.BELL, "android.settings.ALL_APPS_NOTIFICATION_SETTINGS", Settings.ACTION_SETTINGS),
        SettingsShortcut("Storage", LineIcons.FOLDER, Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        SettingsShortcut("Network", LineIcons.GLOBE, Settings.ACTION_WIRELESS_SETTINGS),
        SettingsShortcut("Data usage", LineIcons.DATA, Settings.ACTION_DATA_USAGE_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS),
        SettingsShortcut("Location", LineIcons.MAP, Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        SettingsShortcut("Security", LineIcons.KEY, Settings.ACTION_SECURITY_SETTINGS),
        SettingsShortcut("Privacy", LineIcons.HEART, Settings.ACTION_PRIVACY_SETTINGS),
        SettingsShortcut("Accessibility", LineIcons.PEOPLE, Settings.ACTION_ACCESSIBILITY_SETTINGS),
        SettingsShortcut("Date & time", LineIcons.CLOCK, Settings.ACTION_DATE_SETTINGS),
        SettingsShortcut("Language", LineIcons.BOOK, Settings.ACTION_LOCALE_SETTINGS),
        SettingsShortcut("Developer", LineIcons.CODE, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        SettingsShortcut("About phone", LineIcons.PHONE, Settings.ACTION_DEVICE_INFO_SETTINGS),
        SettingsShortcut("All settings", LineIcons.SETTINGS, Settings.ACTION_SETTINGS),
    )
}
