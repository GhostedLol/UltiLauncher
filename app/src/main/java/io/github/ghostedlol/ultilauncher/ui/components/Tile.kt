package io.github.ghostedlol.ultilauncher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Tile surface: 22dp radius, a faint accent wash from the top and a hairline edge. Dips slightly when pressed. */
@Composable
fun Tile(modifier: Modifier = Modifier, pressable: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val tile = LauncherColors.Tile
    val accent = LauncherColors.Accent
    val wash = remember(tile, accent) {
        Brush.verticalGradient(listOf(accent.copy(alpha = 0.07f), Color.Transparent), endY = 260f)
    }
    Box(
        modifier
            .then(if (pressable) Modifier.pressScale() else Modifier)
            .clip(LauncherShapes.Tile)
            .background(tile)
            .background(wash)
            .border(1.dp, Color.White.copy(alpha = 0.045f), LauncherShapes.Tile),
        content = content,
    )
}

/** A line icon on a rounded chip tinted with its own colour. */
@Composable
fun IconChip(icon: String, color: Color, modifier: Modifier = Modifier, size: Dp = 28.dp, iconSize: Dp = 16.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, color, size = iconSize, strokeWidth = 1.9f)
    }
}

/** Title row used by most tiles: chip, title, then optional trailing content. */
@Composable
fun TileHeader(
    title: String,
    icon: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 26.dp)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Open $title", role = Role.Button, onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconChip(icon, color, size = 24.dp, iconSize = 14.dp)
        Text(
            title,
            style = LauncherTheme.type.ui(14.sp, weight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing()
    }
}

/** Small pill button with an accent tint. */
@Composable
fun AccentPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = LauncherColors.Accent
    Box(
        modifier
            .height(30.dp)
            .clip(LauncherShapes.Pill)
            .background(accent.copy(alpha = 0.16f))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = LauncherTheme.type.ui(12.sp, accent, FontWeight.Medium),
            modifier = Modifier.padding14(),
        )
    }
}

private fun Modifier.padding14() = this.then(Modifier.padding(horizontal = 14.dp))

/** Line chart of [points], scaled to fill the box. */
@Composable
fun Sparkline(points: List<Double>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val min = points.min()
        val max = points.max()
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        val stepX = size.width / (points.size - 1)
        val path = Path()
        points.forEachIndexed { i, v ->
            val x = i * stepX
            val y = (size.height - ((v - min) / range * size.height)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), Color.Transparent)))
        drawPath(path, color, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = 2.5.dp.toPx(), center = Offset(size.width, (size.height - ((points.last() - min) / range * size.height)).toFloat()))
    }
}
