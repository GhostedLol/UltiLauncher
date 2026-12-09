package io.github.ghostedlol.ultilauncher.data.quick

import androidx.compose.runtime.Immutable

/** The quick toggles the shade offers. [key] is stored in the tile's settings. */
enum class QuickKind(val key: String, val label: String) {
    Internet("internet", "Internet"),
    Bluetooth("bluetooth", "Bluetooth"),
    Flashlight("flashlight", "Flashlight"),
    Dnd("dnd", "Do Not Disturb"),
    Rotate("rotate", "Auto-rotate"),
    Battery("battery", "Battery saver"),
    MobileData("data", "Mobile data"),
    Airplane("airplane", "Airplane mode"),
    Location("location", "Location"),
    Hotspot("hotspot", "Hotspot"),
    DarkTheme("dark", "Dark theme"),
    Nfc("nfc", "NFC"),
    Sound("sound", "Sound"),
    Cast("cast", "Screen cast"),
    ;

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: Internet
    }
}

/** What one toggle shows. [subtitle] is honest about what the app can tell: never a made-up Wi-Fi name. */
@Immutable
data class QuickToggleState(val on: Boolean = false, val subtitle: String = "")

/** What tapping a toggle did, so the UI can say so. */
sealed interface QuickOutcome {
    /** The app changed the setting itself. */
    data object Toggled : QuickOutcome

    /** The system doesn't allow that from an app: its settings screen or panel was opened. */
    data class OpenedSettings(val message: String) : QuickOutcome

    /** A one-time grant is needed first: [message] is the one-line reason, the grant screen was opened. */
    data class NeedsGrant(val message: String) : QuickOutcome

    data class Unavailable(val message: String) : QuickOutcome
}

@Immutable
data class QuickState(
    val toggles: Map<QuickKind, QuickToggleState> = emptyMap(),
    /** 0..1 screen brightness. */
    val brightness: Float = 0.5f,
    /** Whether "Modify system settings" is granted, so brightness and rotation can be changed for real. */
    val canWriteSettings: Boolean = false,
) {
    fun toggle(kind: QuickKind) = toggles[kind] ?: QuickToggleState()
}
