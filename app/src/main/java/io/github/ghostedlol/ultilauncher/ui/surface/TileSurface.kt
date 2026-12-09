package io.github.ghostedlol.ultilauncher.ui.surface

import io.github.ghostedlol.ultilauncher.ui.theme.Motion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.ghostedlol.ultilauncher.data.surface.GridRect
import io.github.ghostedlol.ultilauncher.data.surface.LayoutMode
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlin.math.roundToInt

/** Which side of the screen a tile is dragged to in order to hand it to another surface. */
enum class SurfaceEdge { Top, Bottom }

/** Dropping a tile in the strip at [edge] calls [onDrop] with the tile's id (e.g. Home to Shade). */
data class EdgeDrop(val edge: SurfaceEdge, val label: String, val onDrop: (String) -> Unit)

/** Drag progress, hoisted so the host can draw the [EdgeDropStrip] while a tile is picked up. */
@Stable
class SurfaceDragState {
    var draggingId by mutableStateOf<String?>(null)
        internal set

    /** The edge strip the pointer is over right now, if any. */
    var edge by mutableStateOf<SurfaceEdge?>(null)
        internal set
}

private val StripHeight = 56.dp
private val ScrollBand = 72.dp

/**
 * The one renderer for every tile surface (Home, Shade, and next Workspace).
 *
 * Lays [items] out on [spec]'s grid and draws each with [tile]. When [editing], every tile gets
 * [editOverlay] on top plus a long-press-and-drag gesture: while dragging, the other tiles move
 * to show where the drop would land (the engine's [SurfaceEngine.moveTo]), and on release
 * [onMove] is called with the snapped cell. Dragging into the [edgeDrop] strip calls its
 * `onDrop` instead. [onAutoScroll] scrolls the host's container (returns the px it scrolled)
 * while the finger is near the top or bottom of the screen.
 */
@Composable
fun TileSurface(
    spec: SurfaceSpec,
    items: List<SurfaceItem>,
    editing: Boolean,
    modifier: Modifier = Modifier,
    dragState: SurfaceDragState = remember { SurfaceDragState() },
    edgeDrop: EdgeDrop? = null,
    onMove: (id: String, target: GridRect) -> Unit = { _, _ -> },
    onAutoScroll: (Float) -> Float = { 0f },
    editOverlay: @Composable BoxScope.(SurfaceItem) -> Unit = {},
    tile: @Composable BoxScope.(SurfaceItem) -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHaptics.current
    val view = LocalView.current
    val grid = spec.grid

    // After a drop the list is kept as previewed until the saved layout arrives.
    var held by remember { mutableStateOf<List<SurfaceItem>?>(null) }
    LaunchedEffect(items) { held = null }
    LaunchedEffect(held) {
        if (held != null) {
            kotlinx.coroutines.delay(600)
            held = null
        }
    }
    val base = held ?: items

    val dragId = dragState.draggingId
    var origin by remember { mutableStateOf(Offset.Zero) }
    var delta by remember { mutableStateOf(Offset.Zero) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    var rootInWindow by remember { mutableStateOf(Offset.Zero) }

    val stripPx = with(density) { StripHeight.toPx() }
    val bandPx = with(density) { ScrollBand.toPx() }

    fun pointerY() = rootInWindow.y + origin.y + touch.y + delta.y

    BoxWithConstraints(modifier.fillMaxWidth().onGloballyPositioned { rootInWindow = it.positionInWindow() }) {
        val widthDp = maxWidth.value
        val cellW = grid.cellWidthDp(widthDp)
        val pitchX = cellW + grid.gapDp

        val dragged = dragId?.let { id -> base.firstOrNull { it.id == id } }
        val target: GridRect? = dragged?.let {
            val p = origin + delta
            SurfaceEngine.snap(spec, widthDp, p.x / density.density, p.y / density.density, it.rect.colSpan, it.rect.rowSpan)
        }
        val preview = remember(base, dragged?.id, target) {
            if (dragged != null && target != null) SurfaceEngine.moveTo(base, dragged.id, target, spec) else base
        }
        LaunchedEffect(target) {
            if (target != null && target != dragged?.rect) haptics.perform(HapticEvent.Snap)
        }
        val latestPreview by rememberUpdatedState(preview)
        val latestBase by rememberUpdatedState(base)
        val latestTarget by rememberUpdatedState(target)
        val latestEdgeDrop by rememberUpdatedState(edgeDrop)
        val latestOnMove by rememberUpdatedState(onMove)
        val latestPitch by rememberUpdatedState(pitchX)

        val rows = SurfaceEngine.rowCount(preview)
        Box(Modifier.fillMaxWidth().height(grid.heightDp(rows).dp)) {
            val drawOrder = remember(preview, dragId, spec.mode) {
                val visible = preview.filterNot { it.placement.minimised }
                val ordered = if (spec.mode == LayoutMode.Free) visible.sortedBy { it.placement.z } else visible
                ordered.sortedBy { if (it.id == dragId) 1 else 0 }
            }
            drawOrder.forEach { item ->
                key(item.id) {
                    val baseItem = base.firstOrNull { it.id == item.id } ?: item
                    val rect = item.rect
                    val xPx = with(density) { (rect.col * pitchX).dp.toPx() }.roundToInt()
                    val yPx = with(density) { (rect.row * (grid.rowUnitDp + grid.gapDp)).dp.toPx() }.roundToInt()
                    val w = (rect.colSpan * cellW + (rect.colSpan - 1) * grid.gapDp).dp
                    val h = grid.heightDp(rect.rowSpan).dp
                    val isDragged = item.id == dragId
                    val animated by animateIntOffsetAsState(IntOffset(xPx, yPx), Motion.dragSnap(IntOffset(1, 1)), label = "tile-offset")
                    val offset = if (isDragged) {
                        IntOffset((origin.x + delta.x).roundToInt(), (origin.y + delta.y).roundToInt())
                    } else {
                        animated
                    }
                    val dragModifier = if (editing) {
                        Modifier.pointerInput(item.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { start ->
                                    val current = latestBase.firstOrNull { it.id == item.id } ?: return@detectDragGesturesAfterLongPress
                                    origin = Offset(
                                        with(density) { (current.rect.col * latestPitch).dp.toPx() },
                                        with(density) { (current.rect.row * (grid.rowUnitDp + grid.gapDp)).dp.toPx() },
                                    )
                                    delta = Offset.Zero
                                    touch = start
                                    dragState.draggingId = item.id
                                    haptics.perform(HapticEvent.DragPickUp)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    delta += amount
                                    val drop = latestEdgeDrop
                                    val y = pointerY()
                                    val windowH = view.rootView.height
                                    dragState.edge = when {
                                        drop == null -> null
                                        drop.edge == SurfaceEdge.Top && y < stripPx -> SurfaceEdge.Top
                                        drop.edge == SurfaceEdge.Bottom && y > windowH - stripPx -> SurfaceEdge.Bottom
                                        else -> null
                                    }
                                },
                                onDragEnd = {
                                    val id = dragState.draggingId
                                    val edgeNow = dragState.edge
                                    val tgt = latestTarget
                                    val changed = latestPreview != latestBase
                                    dragState.draggingId = null
                                    dragState.edge = null
                                    if (id != null) {
                                        haptics.perform(HapticEvent.Drop)
                                        if (edgeNow != null) {
                                            latestEdgeDrop?.onDrop?.invoke(id)
                                        } else if (tgt != null && changed) {
                                            held = latestPreview
                                            latestOnMove(id, tgt)
                                        }
                                    }
                                },
                                onDragCancel = {
                                    dragState.draggingId = null
                                    dragState.edge = null
                                },
                            )
                        }
                    } else {
                        Modifier
                    }
                    Box(
                        Modifier
                            .offset { offset }
                            .size(w, h)
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer {
                                if (isDragged) {
                                    scaleX = 1.03f
                                    scaleY = 1.03f
                                    alpha = 0.94f
                                }
                            },
                    ) {
                        if (editing) {
                            // The overlay owns the semantics while editing; the tile underneath is blocked.
                            Box(Modifier.fillMaxSize().clearAndSetSemantics {}) { tile(baseItem) }
                            Box(
                                Modifier.fillMaxSize().then(dragModifier).semantics {
                                    // Screen-reader alternative to dragging: nudge the tile one cell.
                                    val r = baseItem.rect
                                    val maxCol = grid.columns - r.colSpan
                                    customActions = listOf(
                                        CustomAccessibilityAction("Move left") {
                                            if (r.col > 0) latestOnMove(item.id, r.copy(col = r.col - 1))
                                            r.col > 0
                                        },
                                        CustomAccessibilityAction("Move right") {
                                            if (r.col < maxCol) latestOnMove(item.id, r.copy(col = r.col + 1))
                                            r.col < maxCol
                                        },
                                        CustomAccessibilityAction("Move up") {
                                            if (r.row > 0) latestOnMove(item.id, r.copy(row = r.row - 1))
                                            r.row > 0
                                        },
                                        CustomAccessibilityAction("Move down") {
                                            latestOnMove(item.id, r.copy(row = r.row + 1))
                                            true
                                        },
                                    )
                                },
                            ) { editOverlay(baseItem) }
                        } else {
                            tile(baseItem)
                        }
                    }
                }
            }
        }

        // Auto-scroll the host's container when the finger rests near the top or bottom of the screen.
        LaunchedEffect(dragId) {
            if (dragId == null) return@LaunchedEffect
            while (true) {
                androidx.compose.runtime.withFrameNanos { }
                val y = pointerY()
                val windowH = view.rootView.height
                val topStrip = if (latestEdgeDrop?.edge == SurfaceEdge.Top) stripPx else 0f
                val bottomStrip = if (latestEdgeDrop?.edge == SurfaceEdge.Bottom) stripPx else 0f
                val direction = when {
                    y > topStrip && y < topStrip + bandPx -> -1
                    y < windowH - bottomStrip && y > windowH - bottomStrip - bandPx -> 1
                    else -> 0
                }
                if (direction != 0) {
                    val consumed = onAutoScroll(direction * with(density) { 10.dp.toPx() })
                    delta += Offset(0f, consumed)
                }
            }
        }
    }
}

/** The drop strip shown at the screen edge while a tile is being dragged. Place it in a Box at the matching edge. */
@Composable
fun EdgeDropStrip(state: SurfaceDragState, edgeDrop: EdgeDrop?, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = edgeDrop != null && state.draggingId != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120)),
        modifier = modifier,
    ) {
        val active = state.edge != null
        Row(
            Modifier
                .fillMaxWidth()
                .height(StripHeight)
                .background(LauncherColors.Accent.copy(alpha = if (active) 0.55f else 0.22f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            LineIcon(LineIcons.ARROW_UP_RIGHT, if (active) LauncherColors.OnAccent else LauncherColors.Text, size = 18.dp)
            Text(
                edgeDrop?.label.orEmpty(),
                style = LauncherTheme.type.ui(14.sp, if (active) LauncherColors.OnAccent else LauncherColors.Text, FontWeight.SemiBold),
            )
        }
    }
}
