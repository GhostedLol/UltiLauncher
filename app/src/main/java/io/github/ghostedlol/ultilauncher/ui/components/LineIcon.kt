package io.github.ghostedlol.ultilauncher.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A line icon from SVG path data on the mockups' 24×24 viewBox.
 * Decorative by default; pass [contentDescription] when it is the only label.
 */
@Composable
fun LineIcon(
    pathData: String,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Float = 1.8f,
    filled: Boolean = false,
    contentDescription: String? = null,
) {
    val vector = remember(pathData, strokeWidth, filled) { lineVector(pathData, strokeWidth, filled) }
    Icon(imageVector = vector, contentDescription = contentDescription, tint = tint, modifier = modifier.size(size))
}

fun lineVector(pathData: String, strokeWidth: Float, filled: Boolean = false): ImageVector =
    ImageVector.Builder(
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(pathData).toNodes(),
        fill = if (filled) SolidColor(Color.Black) else null,
        stroke = if (filled) null else SolidColor(Color.Black),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

/** Icon paths copied from docs/mockups (circles and rects rewritten as paths, arc flags spaced out). */
object LineIcons {
    const val SEARCH = "M4 11a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M20 20l-4-4"
    const val MIC = "M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1 -6 0zM5 11a7 7 0 0 0 14 0M12 18v3"
    const val EXPAND = "M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7"
    const val FOLDER = "M3 7h6l2 2h10v10H3z"
    const val PLUS = "M12 5v14M5 12h14"
    const val CHEVRON_DOWN = "M6 9l6 6 6-6"
    const val CHEVRON_RIGHT = "M9 6l6 6-6 6"
    const val ARROW_UP = "M12 19V5M5 12l7-7 7 7"
    const val ARROW_UP_RIGHT = "M7 17L17 7M8 7h9v9"
    const val CLOSE = "M6 6l12 12M18 6L6 18"
    const val CHAT = "M4 5h16v11H9l-5 4z"
    const val PLAY = "M8 5v14l11-7z"
    const val CALENDAR = "M4 6h16v14H4zM4 10h16M9 3v4M15 3v4"
    const val MAIL = "M3 6h18v12H3zM3 7l9 6 9-6"
    const val FILE = "M6 3h8l4 4v14H6zM14 3v4h4"
    const val KEY = "M7 14a4 4 0 1 1 0-8a4 4 0 0 1 0 8zM10.5 10H21M17 10v4M20 10v3"
    const val DOC = "M6 3h8l4 4v14H6zM9 12h6M9 16h6"
    const val SHEET = "M4 4h16v16H4zM4 10h16M4 15h16M10 4v16"
    const val SLIDES = "M3 4h18v12H3zM12 16v4M8 20h8"
    const val FORM = "M5 4h14v16H5zM8 9h8M8 13h8M8 17h5"
    const val PEOPLE = "M9 11a3 3 0 1 0 0-6a3 3 0 0 0 0 6zM3 20a6 6 0 0 1 12 0M16 11a3 3 0 1 0 0-6M21 20a6 6 0 0 0 -4-5.7"
    const val MONITOR = "M3 4h18v12H3zM8 20h8M12 16v4"
    const val CLIPBOARD = "M9 4h6v3H9zM7 5H5v16h14V5h-2"
    const val SEND = "M12 16V4M6 10l6-6 6 6M4 20h16"
    const val PHONE = "M7 3h10v18H7zM11 18h2"

    const val SETTINGS = "M12 15a3 3 0 1 0 0-6a3 3 0 0 0 0 6zM19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1 -2.8 2.8l-.1-.1a1.7 1.7 0 0 0 -1.8-.3a1.7 1.7 0 0 0 -1 1.5V21a2 2 0 1 1 -4 0v-.1a1.7 1.7 0 0 0 -1.1-1.5a1.7 1.7 0 0 0 -1.8.3l-.1.1a2 2 0 1 1 -2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8a1.7 1.7 0 0 0 -1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1a1.7 1.7 0 0 0 -.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5a1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0 -.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0 -1.5 1z"
    const val BELL = "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9M13.7 21a2 2 0 0 1 -3.4 0"
    const val PENCIL = "M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"
    const val CHART = "M3 17l6-6 4 4 8-8M14 7h7v7"
    const val SUN = "M12 17a5 5 0 1 0 0-10a5 5 0 0 0 0 10zM12 1v2M12 21v2M4.2 4.2l1.4 1.4M18.4 18.4l1.4 1.4M1 12h2M21 12h2M4.2 19.8l1.4-1.4M18.4 5.6l1.4-1.4"
    const val CLOUD = "M18 10h-1.3A8 8 0 1 0 9 20h9a5 5 0 0 0 0-10z"
    const val BATTERY = "M2 7h16v10H2zM22 11v2"
    const val GLOBE = "M12 21a9 9 0 1 0 0-18a9 9 0 0 0 0 18zM3 12h18M12 3a14 14 0 0 1 0 18a14 14 0 0 1 0-18z"
    const val REFRESH = "M21 12a9 9 0 1 1 -2.6-6.4M21 3v6h-6"
    const val ARROW_LEFT = "M19 12H5M12 19l-7-7 7-7"
    const val ARROW_RIGHT = "M5 12h14M12 5l7 7-7 7"
    const val CHEVRON_UP = "M6 15l6-6 6 6"
    const val TRASH = "M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14"
    const val RESIZE = "M4 4h16v16H4zM4 14h6v6"
    const val CODE = "M8 6l-6 6 6 6M16 6l6 6-6 6"
    const val MUSIC = "M9 18V5l12-2v13M9 18a3 3 0 1 1 -6 0a3 3 0 0 1 6 0zM21 16a3 3 0 1 1 -6 0a3 3 0 0 1 6 0z"
    const val PAUSE = "M7 5h3v14H7zM14 5h3v14h-3z"
    const val SKIP_NEXT = "M5 5l10 7-10 7zM17 5h2v14h-2z"
    const val SKIP_PREV = "M19 5L9 12l10 7zM5 5h2v14H5z"
    const val HOME = "M3 11l9-8 9 8M5 10v10h14V10"
    const val GRID = "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z"
    const val CHECK = "M5 12l5 5 9-10"
    const val TV = "M3 6h18v12H3zM8 21h8M8 2l4 4 4-4"
    const val CLOCK = "M12 7v5l3 2M12 21a9 9 0 1 1 0-18a9 9 0 0 1 0 18z"
    const val PALETTE = "M12 3a9 9 0 1 0 0 18c1 0 1.5-.7 1.5-1.5c0-1.2-1-1.5-1-2.5s.8-1.5 2-1.5H17a4 4 0 0 0 4-4c0-4.4-4-8.5-9-8.5zM7.5 11h.01M10 7.5h.01M14.5 7.5h.01"
    const val DATA = "M5 20V10M10 20V4M15 20v-7M20 20V8M3 20h18"
    const val BOARD = "M4 4h9v9H4zM11 11a5 5 0 1 0 9 3"
    const val ARTIFACT = "M8 4h11v13H8zM5 7v13h11"
    const val PROJECTS = "M5 7h14M7 4h10M4 10h16v10H4z"
    const val BULB = "M9 18h6M10 21h4M12 3a6 6 0 0 0 -3.5 10.9V16h7v-2.1A6 6 0 0 0 12 3z"
    const val EVENT = "M4 6h16v14H4zM4 10h16M12 13v5M9.5 15.5h5"
    const val WALLET = "M3 7h18v12H3zM3 7l3-3h12l3 3M16 13h2"
    const val CART = "M3 4h2l2 12h11l2-8H6M9 20a1 1 0 1 0 0-2a1 1 0 0 0 0 2zM17 20a1 1 0 1 0 0-2a1 1 0 0 0 0 2z"
    const val CAMERA = "M3 7h4l2-3h6l2 3h4v13H3zM12 17a4 4 0 1 0 0-8a4 4 0 0 0 0 8z"
    const val GAME = "M6 8h12a4 4 0 0 1 0 8H6a4 4 0 0 1 0-8zM8 10v4M6 12h4M15 11h.01M17 13h.01"
    const val FOOD = "M7 3v8M5 3v5a2 2 0 0 0 4 0V3M7 11v10M17 3c-2 0-3 2-3 5v5h3v8"
    const val MAP = "M9 4L3 6v14l6-2 6 2 6-2V4l-6 2zM9 4v14M15 6v14"
    const val HEART = "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z"
    const val BOOK = "M4 5a2 2 0 0 1 2-2h14v16H6a2 2 0 0 0 -2 2zM4 19V5"
    const val CUBE = "M12 3l8 4.5v9L12 21l-8-4.5v-9zM12 12l8-4.5M12 12v9M12 12L4 7.5"
    const val TOOLS = "M4 20l7-7M14 4a6 6 0 0 0 6 6l-3 3-6-6z"
    const val GRAD = "M2 9l10-5 10 5-10 5zM6 11v5c3 2 9 2 12 0v-5"
    const val DOTS = "M5 12h.01M12 12h.01M19 12h.01"
    const val OPEN_EXTERNAL = "M14 4h6v6M20 4l-9 9M18 14v6H4V6h6"
    /** Claude-style starburst, for welcome and Claude moments. */
    const val SPARK = "M12 3v18M3 12h18M5.6 5.6l12.8 12.8M18.4 5.6L5.6 18.4"
    const val IMAGE = "M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15 9h.01"
    const val HAND = "M8 13V5a1.5 1.5 0 013 0v6M11 11V4a1.5 1.5 0 013 0v7M14 11V6a1.5 1.5 0 013 0v8a6 6 0 01-6 6h-1a6 6 0 01-5-3l-2-4a1.5 1.5 0 012.6-1.5L8 13"
    const val EYE_OFF = "M3 3l18 18M10.6 6.1A9.8 9.8 0 0112 6c5 0 9 6 9 6a15 15 0 01-3 3.4M6.6 6.6C4.2 8.2 3 12 3 12s4 6 9 6a9 9 0 004.4-1.1M9.9 9.9a3 3 0 004.2 4.2"
    const val UPLOAD = "M12 16V4M7 9l5-5 5 5M4 16v4h16v-4"
    const val DOWNLOAD = "M12 4v12M7 11l5 5 5-5M4 16v4h16v-4"
    const val LOCK = "M6 11h12v9H6zM8 11V8a4 4 0 018 0v3"

    val all = listOf(
        SEARCH, MIC, EXPAND, FOLDER, PLUS, CHEVRON_DOWN, CHEVRON_RIGHT, ARROW_UP, ARROW_UP_RIGHT, CLOSE,
        CHAT, PLAY, CALENDAR, MAIL, FILE, KEY, DOC, SHEET, SLIDES, FORM, PEOPLE, MONITOR, CLIPBOARD, SEND, PHONE,
        SETTINGS, BELL, PENCIL, CHART, SUN, CLOUD, BATTERY, GLOBE, REFRESH, ARROW_LEFT, ARROW_RIGHT, CHEVRON_UP,
        TRASH, RESIZE, CODE, MUSIC, PAUSE, SKIP_NEXT, SKIP_PREV, HOME, GRID, CHECK, TV, CLOCK, PALETTE, DATA,
        BOARD, ARTIFACT, PROJECTS, BULB, EVENT, WALLET, CART, CAMERA, GAME, FOOD, MAP, HEART, BOOK, CUBE,
        TOOLS, GRAD, DOTS, OPEN_EXTERNAL, SPARK, IMAGE, HAND, EYE_OFF, UPLOAD, DOWNLOAD, LOCK,
    )
}
