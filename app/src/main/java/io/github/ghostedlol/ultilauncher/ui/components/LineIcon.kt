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

    val all = listOf(
        SEARCH, MIC, EXPAND, FOLDER, PLUS, CHEVRON_DOWN, CHEVRON_RIGHT, ARROW_UP, ARROW_UP_RIGHT, CLOSE,
        CHAT, PLAY, CALENDAR, MAIL, FILE, KEY, DOC, SHEET, SLIDES, FORM, PEOPLE, MONITOR, CLIPBOARD, SEND, PHONE,
    )
}
