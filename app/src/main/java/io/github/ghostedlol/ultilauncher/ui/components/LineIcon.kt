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
 * A stroked line icon from SVG path data on the mockups' 24×24 viewBox.
 * Decorative by default; pass [contentDescription] when it is the only label.
 */
@Composable
fun LineIcon(
    pathData: String,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Float = 1.8f,
    contentDescription: String? = null,
) {
    val vector = remember(pathData, strokeWidth) { lineVector(pathData, strokeWidth) }
    Icon(imageVector = vector, contentDescription = contentDescription, tint = tint, modifier = modifier.size(size))
}

fun lineVector(pathData: String, strokeWidth: Float): ImageVector =
    ImageVector.Builder(
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(pathData).toNodes(),
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

/** Icon paths copied from docs/mockups (circles and rects rewritten as paths). */
object LineIcons {
    const val SEARCH = "M4 11a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M20 20l-4-4"
    const val MIC = "M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1 -6 0zM5 11a7 7 0 0 0 14 0M12 18v3"
}
