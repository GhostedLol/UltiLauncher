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
import androidx.compose.ui.draw.clip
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
import io.github.ghostedlol.ultilauncher.data.surface.MAX_TILE_ROWS
import io.github.ghostedlol.ultilauncher.data.surface.TileFootprint
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlin.math.abs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.positionChange
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import io.github.ghostedlol.ultilauncher.data.surface.sizesFor
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.VisibilityThreshold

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

    /** The tile showing resize handles after a hold-and-release, if any. Set null to dismiss. */
    var selectedId by mutableStateOf<String?>(null)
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
    /** Called when a tile's edge is dragged to a new allowed size; null hides the resize handles. */
    onResize: ((id: String, size: TileFootprint) -> Unit)? = null,
    /**
     * Home-screen style arranging outside edit mode: hold a tile and drag to move it; hold and let
     * go to show its resize handles (and [selectedOverlay]). The host should then not add its
     * own long-press on tiles.
     */
    arrange: Boolean = false,
    selectedOverlay: @Composable BoxScope.(SurfaceItem) -> Unit = {},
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
    // Edge resize: which tile, which handle, and how far the finger has pulled (px).
    var resizeId by remember { mutableStateOf<String?>(null) }
    var resizeHandle by remember { mutableStateOf(ResizeHandle.Corner) }
    var resizePull by remember { mutableStateOf(Offset.Zero) }
    // After a resize lands, keep showing the new size until the saved layout arrives.
    var resizeHeld by remember { mutableStateOf<Pair<String, TileFootprint>?>(null) }
    LaunchedEffect(items) { resizeHeld = null }
    LaunchedEffect(resizeHeld) {
        if (resizeHeld != null) {
            kotlinx.coroutines.delay(600)
            resizeHeld = null
        }
    }
    val latestOnResize by rememberUpdatedState(onResize)
    val selectedId = dragState.selectedId.takeIf { arrange && !editing && it != null && items.any { i -> i.id == it } }
    LaunchedEffect(editing, arrange) { if (editing || !arrange) dragState.selectedId = null }
    BackHandler(enabled = selectedId != null) { dragState.selectedId = null }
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

        @Composable
        fun BoxScope.ResizeHandles(itemId: String, baseItem: SurfaceItem) {
            if (latestOnResize != null && baseItem.tile.type.sizesFor(spec).size > 1 && dragId == null) {
                                ResizeHandle.entries.forEach { handle ->
                                    ResizeGrip(
                                        handle = handle,
                                        active = itemId == resizeId && resizeHandle == handle,
                                        modifier = Modifier.align(handle.alignment).pointerInput(itemId, handle) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    resizeId = itemId
                                                    resizeHandle = handle
                                                    resizePull = Offset.Zero
                                                    haptics.perform(HapticEvent.DragPickUp)
                                                },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    resizePull += amount
                                                },
                                                onDragEnd = {
                                                    val current = latestBase.firstOrNull { it.id == itemId }
                                                    val pitchPx = with(density) { latestPitch.dp.toPx() }
                                                    val rowPx = with(density) { (grid.rowUnitDp + grid.gapDp).dp.toPx() }
                                                    val size = current?.let { snapSize(it, spec, handle, resizePull.x / pitchPx, resizePull.y / rowPx) }
                                                    resizeId = null
                                                    resizePull = Offset.Zero
                                                    haptics.perform(HapticEvent.Drop)
                                                    if (current != null && size != null && (size.cols != current.rect.colSpan || size.rows != current.rect.rowSpan)) {
                                                        resizeHeld = itemId to size
                                                        latestOnResize?.invoke(itemId, size)
                                                    }
                                                },
                                                onDragCancel = {
                                                    resizeId = null
                                                    resizePull = Offset.Zero
                                                },
                                            )
                                        },
                                    )
                                }
                            }
        }

        // Handles hide after a while untouched, or on a touch anywhere outside the selected tile.
        LaunchedEffect(selectedId, resizeId) {
            if (selectedId != null && resizeId == null) {
                kotlinx.coroutines.delay(8_000)
                dragState.selectedId = null
            }
        }
        val selectedRect = selectedId?.let { id -> preview.firstOrNull { it.id == id }?.rect }
        val latestSelectedRect by rememberUpdatedState(selectedRect)
        val rows = SurfaceEngine.rowCount(preview)
        Box(
            Modifier
                .fillMaxWidth()
                .height(grid.heightDp(rows).dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val r = latestSelectedRect ?: return@awaitEachGesture
                        val pitch = latestPitch.dp.toPx()
                        val rowPitch = (grid.rowUnitDp + grid.gapDp).dp.toPx()
                        val slack = 24.dp.toPx()
                        val inside = down.position.x in (r.col * pitch - slack)..((r.col + r.colSpan) * pitch + slack) &&
                            down.position.y in (r.row * rowPitch - slack)..((r.row + r.rowSpan) * rowPitch + slack)
                        if (!inside) dragState.selectedId = null
                    }
                },
        ) {
            val drawOrder = remember(preview, dragId, spec.mode) {
                val visible = preview.filterNot { it.placement.minimised }
                val ordered = if (spec.mode == LayoutMode.Free) visible.sortedBy { it.placement.z } else visible
                ordered.sortedBy { if (it.id == dragId) 1 else 0 }
            }
            drawOrder.forEach { item ->
                key(item.id) {
                    val baseItem = base.firstOrNull { it.id == item.id } ?: item
                    val rowPitchPx = with(density) { (grid.rowUnitDp + grid.gapDp).dp.toPx() }
                    val pitchPx = with(density) { pitchX.dp.toPx() }
                    val resizing = item.id == resizeId
                    val resizeTarget: TileFootprint? = if (resizing) {
                        snapSize(baseItem, spec, resizeHandle, resizePull.x / pitchPx, resizePull.y / rowPitchPx)
                    } else {
                        null
                    }
                    LaunchedEffect(resizeTarget) { if (resizeTarget != null) haptics.perform(HapticEvent.Snap) }
                    val settledSize = resizeHeld?.takeIf { it.first == item.id }?.second
                    val rect = settledSize?.let { size ->
                        item.rect.copy(col = item.rect.col.coerceAtMost(grid.columns - size.cols).coerceAtLeast(0), colSpan = size.cols, rowSpan = size.rows)
                    } ?: item.rect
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
                    fun pickUp(start: Offset): Boolean {
                        val current = latestBase.firstOrNull { it.id == item.id } ?: return false
                        origin = Offset(
                            with(density) { (current.rect.col * latestPitch).dp.toPx() },
                            with(density) { (current.rect.row * (grid.rowUnitDp + grid.gapDp)).dp.toPx() },
                        )
                        delta = Offset.Zero
                        touch = start
                        dragState.selectedId = null
                        dragState.draggingId = item.id
                        haptics.perform(HapticEvent.DragPickUp)
                        return true
                    }
                    fun dragBy(amount: Offset) {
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
                    }
                    fun drop() {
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
                    }
                    fun cancelDrag() {
                        dragState.draggingId = null
                        dragState.edge = null
                    }
                    val dragModifier = when {
                        editing -> Modifier.pointerInput(item.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { pickUp(it) },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragBy(amount)
                                },
                                onDragEnd = { drop() },
                                onDragCancel = { cancelDrag() },
                            )
                        }
                        arrange -> Modifier.pointerInput(item.id) {
                            // Watches in the Initial pass so a hold works over the tile's own buttons,
                            // without taking their taps or the page's scrolling.
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val slop = viewConfiguration.touchSlop
                                val short = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    awaitLiftOrMove(down, slop)
                                    true
                                }
                                if (short != null) return@awaitEachGesture
                                haptics.perform(HapticEvent.LongPress)
                                var dragging = false
                                var canceled = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    // Read the movement before consuming: a consumed change reports none.
                                    val step = change?.positionChange() ?: Offset.Zero
                                    event.changes.forEach { it.consume() }
                                    if (change == null) {
                                        canceled = true
                                        break
                                    }
                                    if (!change.pressed) break
                                    if (!dragging) {
                                        val moved = change.position - down.position
                                        if (moved.getDistance() > slop && pickUp(down.position)) {
                                            dragging = true
                                            dragBy(moved)
                                        }
                                    } else {
                                        dragBy(step)
                                    }
                                }
                                when {
                                    dragging && canceled -> cancelDrag()
                                    dragging -> drop()
                                    !canceled -> {
                                        val sizes = latestBase.firstOrNull { it.id == item.id }?.tile?.type?.sizesFor(spec).orEmpty()
                                        dragState.selectedId = item.id
                                        if (sizes.size < 2 || latestOnResize == null) haptics.perform(HapticEvent.Snap)
                                    }
                                }
                            }
                        }
                        else -> Modifier
                    }
                    // While a handle is held the tile follows the finger freely; it snaps on release.
                    val baseW = (rect.colSpan * cellW + (rect.colSpan - 1) * grid.gapDp).dp
                    val baseH = grid.heightDp(rect.rowSpan).dp
                    val minW = cellW.dp
                    val minH = grid.heightDp(1).dp
                    val maxW = (grid.columns * cellW + (grid.columns - 1) * grid.gapDp).dp
                    val freeW = if (resizing && resizeHandle != ResizeHandle.Bottom) (baseW + with(density) { resizePull.x.toDp() }).coerceIn(minW, maxW) else baseW
                    val freeH = if (resizing && resizeHandle != ResizeHandle.Right) (baseH + with(density) { resizePull.y.toDp() }).coerceAtLeast(minH) else baseH
                    // While a handle is held the size follows the finger; on release it glides on from
                    // there (animating from the old size here made the tile jump back and flicker).
                    val wAnim = remember { Animatable(w, Dp.VectorConverter) }
                    val hAnim = remember { Animatable(h, Dp.VectorConverter) }
                    LaunchedEffect(resizing, freeW, freeH, w, h) {
                        if (resizing) {
                            wAnim.snapTo(freeW)
                            hAnim.snapTo(freeH)
                        } else {
                            launch { wAnim.animateTo(w, Motion.dragSnap(Dp.VisibilityThreshold)) }
                            launch { hAnim.animateTo(h, Motion.dragSnap(Dp.VisibilityThreshold)) }
                        }
                    }
                    val shownW = if (resizing) freeW else wAnim.value
                    val shownH = if (resizing) freeH else hAnim.value
                    if (resizing && resizeTarget != null) {
                        // Where it will land: a faint outline at the snapped size.
                        val tw = (resizeTarget.cols * cellW + (resizeTarget.cols - 1) * grid.gapDp).dp
                        val th = grid.heightDp(resizeTarget.rows).dp
                        Box(
                            Modifier
                                .offset { offset }
                                .size(tw, th)
                                .zIndex(2f)
                                .border(2.dp, LauncherColors.Accent.copy(alpha = 0.55f), LauncherShapes.Tile),
                        )
                    }
                    Box(
                        Modifier
                            .offset { offset }
                            .size(shownW, shownH)
                            .zIndex(if (isDragged || item.id == resizeId) 1f else 0f)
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
                                    ) + resizeActions(item.id, baseItem, spec, latestOnResize)
                                },
                            ) { editOverlay(baseItem) }
                            ResizeHandles(item.id, baseItem)
                        } else {
                            Box(Modifier.fillMaxSize().then(dragModifier)) { tile(baseItem) }
                            if (item.id == selectedId) {
                                Box(Modifier.fillMaxSize().border(2.dp, LauncherColors.Accent, LauncherShapes.Tile))
                                selectedOverlay(baseItem)
                                ResizeHandles(item.id, baseItem)
                            }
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

/** Returns when the finger lifts, moves past [slop], or something else takes the gesture. */
private suspend fun AwaitPointerEventScope.awaitLiftOrMove(down: PointerInputChange, slop: Float) {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return
        if (!change.pressed || change.isConsumed) return
        if ((change.position - down.position).getDistance() > slop) return
    }
}

/** The three grips on a tile in edit mode: right edge (width), bottom edge (height), corner (both). */
internal enum class ResizeHandle(val alignment: Alignment, val label: String) {
    Right(Alignment.CenterEnd, "Drag to change width"),
    Bottom(Alignment.BottomCenter, "Drag to change height"),
    Corner(Alignment.BottomEnd, "Drag to resize"),
}

/**
 * The allowed size closest to where the finger has pulled the [handle] to. [pullCols] and
 * [pullRows] are the pull in grid cells (fractions allowed). An edge only changes its own
 * direction when the tile has a size that does; otherwise the nearest size by area wins.
 */
internal fun snapSize(item: SurfaceItem, spec: SurfaceSpec, handle: ResizeHandle, pullCols: Float, pullRows: Float): TileFootprint {
    val r = item.rect
    val wantCols = r.colSpan + if (handle == ResizeHandle.Bottom) 0f else pullCols
    val wantRows = r.rowSpan + if (handle == ResizeHandle.Right) 0f else pullRows
    // Any size: snap to the nearest whole cell in each direction the handle moves.
    return TileFootprint(
        cols = wantCols.roundToInt().coerceIn(1, spec.grid.columns),
        rows = wantRows.roundToInt().coerceIn(1, MAX_TILE_ROWS),
    )
}

/** Screen-reader alternative to the edge handles: grow or shrink the tile one cell at a time. */
private fun resizeActions(
    id: String,
    item: SurfaceItem,
    spec: SurfaceSpec,
    onResize: ((String, TileFootprint) -> Unit)?,
): List<CustomAccessibilityAction> {
    if (onResize == null || item.tile.type.sizesFor(spec).size < 2) return emptyList()
    val r = item.rect
    fun change(label: String, cols: Int, rows: Int): CustomAccessibilityAction {
        val c = cols.coerceIn(1, spec.grid.columns)
        val rw = rows.coerceIn(1, MAX_TILE_ROWS)
        return CustomAccessibilityAction(label) {
            val changed = c != r.colSpan || rw != r.rowSpan
            if (changed) onResize(id, TileFootprint(c, rw))
            changed
        }
    }
    return listOf(
        change("Wider", r.colSpan + 1, r.rowSpan),
        change("Narrower", r.colSpan - 1, r.rowSpan),
        change("Taller", r.colSpan, r.rowSpan + 1),
        change("Shorter", r.colSpan, r.rowSpan - 1),
    )
}

@Composable
private fun ResizeGrip(handle: ResizeHandle, active: Boolean, modifier: Modifier = Modifier) {
    val color = if (active) LauncherColors.Accent else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f)
    val (gw, gh) = when (handle) {
        ResizeHandle.Right -> 6.dp to 36.dp
        ResizeHandle.Bottom -> 36.dp to 6.dp
        ResizeHandle.Corner -> 14.dp to 14.dp
    }
    // A generous touch target around a small visible grip.
    Box(modifier.size(if (handle == ResizeHandle.Bottom) 72.dp else 36.dp, if (handle == ResizeHandle.Right) 72.dp else 36.dp).semantics { contentDescription = handle.label }, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(gw, gh)
                .clip(if (handle == ResizeHandle.Corner) androidx.compose.foundation.shape.RoundedCornerShape(topStart = 14.dp, topEnd = 3.dp, bottomStart = 3.dp, bottomEnd = 6.dp) else CircleShape)
                .background(color),
        )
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
