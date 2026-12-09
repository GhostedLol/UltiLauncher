package io.github.ghostedlol.ultilauncher.data.settings

/** Appearance options that apply across home, the drawer and search. */
data class Look(
    /** Show the system wallpaper behind home, dimmed by [wallpaperDim]. */
    val wallpaper: Boolean = false,
    /** 0 = no dim, 0.85 = almost black. */
    val wallpaperDim: Float = DEFAULT_DIM,
    val iconShape: IconShape = IconShape.Squircle,
    /** Dot on app icons that have notifications. */
    val notificationDots: Boolean = true,
) {
    companion object {
        const val DEFAULT_DIM = 0.45f
    }
}

/** App icon mask. [radius] is the corner radius as a fraction of the icon size. */
enum class IconShape(val label: String, val radius: Float) {
    Squircle("Squircle", 15f / 52f),
    Circle("Circle", 0.5f),
    Rounded("Rounded", 0.18f),
    Square("Square", 0.08f),
    ;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: Squircle
    }
}

/** Double tap on an empty part of home. */
enum class DoubleTapAction(val label: String) {
    Off("Off"),
    Lock("Lock the screen"),
    Search("Open search"),
    Claude("Ask Claude"),
    Shade("Open the quick panel"),
    ;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: Lock
    }
}
