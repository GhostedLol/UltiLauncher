package io.github.ghostedlol.ultilauncher.ui.workspace

import io.github.ghostedlol.ultilauncher.ui.theme.Motion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheet
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheetItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.ghostedlol.ultilauncher.data.surface.GridRect
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceId
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.data.surface.WorkspaceEngine
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.SharedTile
import io.github.ghostedlol.ultilauncher.ui.home.edit.look
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlin.math.roundToInt

/** What the Workspace page can ask the host to do. Ids are tile ids on [SurfaceId.WORKSPACE]. */
data class WorkspaceCallbacks(
    /** Restore (from the chip row or menu) and open the tile's related tiles. */
    val open: (String) -> Unit = {},
    val minimise: (String) -> Unit = {},
    /** The tile was touched: raise it above the others. */
    val focus: (String) -> Unit = {},
    /** A window was dropped on this (snapped) cell. */
    val move: (String, GridRect) -> Unit = { _, _ -> },
    val resize: (String, TileSize) -> Unit = { _, _ -> },
    val remove: (String) -> Unit = {},
    val openSettings: (TileConfig) -> Unit = {},
    val alsoOpen: (TileConfig) -> Unit = {},
    val moveToSurface: (String, SurfaceId) -> Unit = { _, _ -> },
    val addTile: () -> Unit = {},
    /** True while a window is being dragged, so the pager can stop swiping. */
    val dragging: (Boolean) -> Unit = {},
)

private val TitleBarHeight = 32.dp
private val ScrollBand = 56.dp
private val spec = SurfaceSpec.Workspace

/**
 * The Workspace page (left of Home): tiles that behave like windows.
 *
 * Each window has a title bar with a minimise button, a resize button (cycles the sizes the tile
 * type allows) and a menu. Drag a window by its title bar; the others move aside as it hovers
 * (the engine's collision push-down) and it snaps to the grid on release. Touching a window raises
 * it. Minimised windows collapse into the chip row at the bottom; tapping a chip restores the
 * window and its related tiles. All of this is always on (no edit mode); only the title bar
 * takes drags, so taps and scrolling inside tiles and the pager swipe are untouched.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun WorkspacePage(
    items: List<SurfaceItem>?,
    data: TileData,
    actions: TileActions,
    callbacks: WorkspaceCallbacks,
    modifier: Modifier = Modifier,
    expandedId: String? = null,
    liveWeb: Boolean = false,
    sharedScope: SharedTransitionScope? = null,
) {
    val type = LauncherTheme.type
    Box(
        modifier
            .fillMaxSize()
            .background(io.github.ghostedlol.ultilauncher.ui.components.pageBackground())
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).union(WindowInsets(bottom = 28.dp))),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 10.dp).height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Workspace", style = type.serif(26.sp))
                    val open = items?.count { !it.placement.minimised } ?: 0
                    Text(
                        if (items.isNullOrEmpty()) "Your own set of tiles" else "$open open · ${items.size - open} minimised",
                        style = type.ui(12.sp, LauncherColors.TextMuted),
                    )
                }
                AccentPill("Add tile", callbacks.addTile)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    items == null -> Unit
                    items.isEmpty() -> EmptyWorkspace(callbacks.addTile)
                    else -> WorkspaceSurface(items, data, actions, callbacks, expandedId, liveWeb, sharedScope)
                }
            }
            val chips = remember(items) { items?.let(WorkspaceEngine::chips).orEmpty() }
            if (chips.isNotEmpty()) ChipRow(chips, callbacks.open)
        }
    }
}

@Composable
private fun EmptyWorkspace(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Nothing open", style = LauncherTheme.type.serif(20.sp))
        Text(
            "Add tiles here to work with them side by side. Drag them by their title bar, resize them, or minimise them to the row below.",
            style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted),
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        AccentPill("Add a tile", onAdd)
    }
}

/** Minimised windows as small chips; tap to restore. */
@Composable
private fun ChipRow(chips: List<SurfaceItem>, onOpen: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { item ->
            val (icon, color) = item.tile.type.look()
            Row(
                Modifier
                    .minimumInteractiveComponentSize()
                    .height(36.dp)
                    .clip(LauncherShapes.Pill)
                    .background(LauncherColors.Tile)
                    .clickable(onClickLabel = "Restore ${windowTitle(item.tile)}", role = Role.Button) { onOpen(item.id) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LineIcon(icon, color, size = 15.dp, strokeWidth = 1.8f)
                Text(windowTitle(item.tile), style = LauncherTheme.type.ui(12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun WorkspaceSurface(
    items: List<SurfaceItem>,
    data: TileData,
    actions: TileActions,
    callbacks: WorkspaceCallbacks,
    expandedId: String?,
    liveWeb: Boolean,
    sharedScope: SharedTransitionScope?,
) {
    val density = LocalDensity.current
    val haptics = LocalHaptics.current
    val grid = spec.grid
    val scroll = rememberScrollState()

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

    var dragId by remember { mutableStateOf<String?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var delta by remember { mutableStateOf(Offset.Zero) }
    var touchY by remember { mutableStateOf(0f) }
    DisposableEffect(Unit) { onDispose { callbacks.dragging(false) } }

    val latestBase by rememberUpdatedState(base)
    val latestCallbacks by rememberUpdatedState(callbacks)

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val widthDp = maxWidth.value
        val viewportPx = with(density) { maxHeight.toPx() }
        val cellW = grid.cellWidthDp(widthDp)
        val pitchX = cellW + grid.gapDp
        val pitchY = (grid.rowUnitDp + grid.gapDp)

        val dragged = dragId?.let { id -> base.firstOrNull { it.id == id } }
        val target: GridRect? = dragged?.let {
            val p = origin + delta
            SurfaceEngine.snap(spec, widthDp, p.x / density.density, p.y / density.density, it.rect.colSpan, it.rect.rowSpan)
        }
        val preview = remember(base, dragged?.id, target) {
            if (dragged != null && target != null) SurfaceEngine.moveTo(base, dragged.id, target, spec) else base
        }
        val latestPreview by rememberUpdatedState(preview)
        val latestTarget by rememberUpdatedState(target)
        LaunchedEffect(target) {
            if (target != null && target != dragged?.rect) haptics.perform(HapticEvent.Snap)
        }

        // Keep two spare rows below the lowest window, and always fill the viewport.
        val rows = SurfaceEngine.rowCount(preview) + 2
        val surfaceHeight = maxOf(grid.heightDp(rows).dp, maxHeight)
        val windows = WorkspaceEngine.windows(preview)
        val topId = WorkspaceEngine.windows(base).lastOrNull()?.id

        Column(Modifier.fillMaxSize().verticalScroll(scroll, enabled = dragId == null)) {
            Box(Modifier.fillMaxWidth().height(surfaceHeight)) {
                windows.forEachIndexed { index, item ->
                    key(item.id) {
                        val baseItem = base.firstOrNull { it.id == item.id } ?: item
                        val rect = item.rect
                        val xPx = with(density) { (rect.col * pitchX).dp.toPx() }.roundToInt()
                        val yPx = with(density) { (rect.row * pitchY).dp.toPx() }.roundToInt()
                        val w = (rect.colSpan * cellW + (rect.colSpan - 1) * grid.gapDp).dp
                        val h = grid.heightDp(rect.rowSpan).dp
                        val isDragged = item.id == dragId
                        val animated by animateIntOffsetAsState(IntOffset(xPx, yPx), Motion.dragSnap(IntOffset(1, 1)), label = "window-offset")
                        val offset = if (isDragged) IntOffset((origin.x + delta.x).roundToInt(), (origin.y + delta.y).roundToInt()) else animated
                        val tile = baseItem.tileForDrawing()
                        val related = WorkspaceEngine.relatedIds(baseItem, base)

                        Box(
                            Modifier
                                .offset { offset }
                                .size(w, h)
                                .zIndex(if (isDragged) 1000f else index.toFloat())
                                .graphicsLayer {
                                    if (isDragged) {
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                        alpha = 0.95f
                                    }
                                }
                                .clip(LauncherShapes.Tile)
                                .background(LauncherColors.Tile)
                                // Screen-reader alternative to dragging: nudge the window one cell.
                                .semantics {
                                    val r = baseItem.rect
                                    val maxCol = grid.columns - r.colSpan
                                    customActions = listOf(
                                        CustomAccessibilityAction("Move ${windowTitle(tile)} left") {
                                            if (r.col > 0) latestCallbacks.move(item.id, r.copy(col = r.col - 1))
                                            r.col > 0
                                        },
                                        CustomAccessibilityAction("Move ${windowTitle(tile)} right") {
                                            if (r.col < maxCol) latestCallbacks.move(item.id, r.copy(col = r.col + 1))
                                            r.col < maxCol
                                        },
                                        CustomAccessibilityAction("Move ${windowTitle(tile)} up") {
                                            if (r.row > 0) latestCallbacks.move(item.id, r.copy(row = r.row - 1))
                                            r.row > 0
                                        },
                                        CustomAccessibilityAction("Move ${windowTitle(tile)} down") {
                                            latestCallbacks.move(item.id, r.copy(row = r.row + 1))
                                            true
                                        },
                                    )
                                }
                                .pointerInput(item.id, topId) {
                                    // Raise on touch without consuming, so taps inside the tile still work.
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        if (item.id != topId) latestCallbacks.focus(item.id)
                                    }
                                },
                        ) {
                            Column(Modifier.fillMaxSize()) {
                                TitleBar(
                                    tile = tile,
                                    related = related.isNotEmpty(),
                                    callbacks = callbacks,
                                    dragModifier = Modifier.pointerInput(item.id) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val current = latestBase.firstOrNull { it.id == item.id } ?: return@detectDragGestures
                                                origin = Offset(
                                                    with(density) { (current.rect.col * pitchX).dp.toPx() },
                                                    with(density) { (current.rect.row * pitchY).dp.toPx() },
                                                )
                                                delta = Offset.Zero
                                                touchY = start.y
                                                dragId = item.id
                                                latestCallbacks.dragging(true)
                                                haptics.perform(HapticEvent.DragPickUp)
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                delta += amount
                                            },
                                            onDragEnd = {
                                                val id = dragId
                                                val tgt = latestTarget
                                                val changed = latestPreview != latestBase
                                                dragId = null
                                                latestCallbacks.dragging(false)
                                                if (id != null) haptics.perform(HapticEvent.Drop)
                                                if (id != null && tgt != null && changed) {
                                                    held = latestPreview
                                                    latestCallbacks.move(id, tgt)
                                                }
                                            },
                                            onDragCancel = {
                                                dragId = null
                                                latestCallbacks.dragging(false)
                                            },
                                        )
                                    },
                                )
                                Box(Modifier.weight(1f).fillMaxWidth()) {
                                    SharedTile(tile, data, actions, expandedId, liveWeb && dragId == null, {}, sharedScope)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scroll when the finger rests near the top or bottom of the page while dragging.
        LaunchedEffect(dragId) {
            if (dragId == null) return@LaunchedEffect
            val band = with(density) { ScrollBand.toPx() }
            while (true) {
                withFrameNanos { }
                val inViewport = origin.y + delta.y + touchY - scroll.value
                val direction = when {
                    inViewport < band -> -1
                    inViewport > viewportPx - band -> 1
                    else -> 0
                }
                if (direction != 0) {
                    val consumed = scroll.dispatchRawDelta(direction * with(density) { 10.dp.toPx() })
                    delta += Offset(0f, consumed)
                }
            }
        }
    }
}

/** Window chrome: grab area (drag), title, minimise, resize and menu. */
@Composable
private fun TitleBar(tile: TileConfig, related: Boolean, callbacks: WorkspaceCallbacks, dragModifier: Modifier) {
    val type = LauncherTheme.type
    val (icon, color) = tile.type.look()
    var menuOpen by remember { mutableStateOf(false) }
    val sizes = tile.type.sizes.filter { it.cols <= spec.grid.columns }
    Row(
        Modifier.fillMaxWidth().height(TitleBarHeight).background(Color.Black.copy(alpha = 0.22f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            dragModifier.weight(1f).fillMaxSize().padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LineIcon(icon, color, size = 14.dp, strokeWidth = 1.8f)
            Text(
                windowTitle(tile),
                style = type.ui(12.sp, LauncherColors.TextMuted, FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        }
        BarButton(LineIcons.CHEVRON_DOWN, "Minimise ${windowTitle(tile)}") { callbacks.minimise(tile.id) }
        if (sizes.size > 1) {
            val current = TileSize.fromFootprint(tile.size.cols, tile.size.rows)
            BarButton(LineIcons.RESIZE, "Resize ${windowTitle(tile)}") {
                callbacks.resize(tile.id, sizes[(sizes.indexOf(current) + 1) % sizes.size])
            }
        }
        Box {
            BarButton(LineIcons.DOTS, "Window menu") { menuOpen = true }
            ActionSheet(menuOpen, { menuOpen = false }, containerColor = LauncherColors.Tile) {
                val item = @Composable { label: String, onClick: () -> Unit ->
                    ActionSheetItem(
                        text = { Text(label, style = type.ui(14.sp)) },
                        onClick = {
                            menuOpen = false
                            onClick()
                        },
                    )
                }
                if (sizes.size > 1) {
                    sizes.forEach { size ->
                        item("Size: ${size.label} (${size.cols}×${size.rows})") { callbacks.resize(tile.id, size) }
                    }
                }
                if (related) item("Open with related") { callbacks.open(tile.id) }
                item("Also open…") { callbacks.alsoOpen(tile) }
                item("Tile settings") { callbacks.openSettings(tile) }
                item("Move to Home") { callbacks.moveToSurface(tile.id, SurfaceId.HOME) }
                item("Move to Shade") { callbacks.moveToSurface(tile.id, SurfaceId.SHADE) }
                item("Remove") { callbacks.remove(tile.id) }
            }
        }
    }
}

@Composable
private fun BarButton(icon: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(TitleBarHeight).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 14.dp, strokeWidth = 1.8f, contentDescription = label)
    }
}

/** What a window is called in its title bar and chip. */
fun windowTitle(tile: TileConfig): String = when (tile.type) {
    TileType.Web -> tile.setting(TileDefaults.URL)?.substringAfter("://")?.substringBefore('/')?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: tile.type.label
    TileType.AppFolder -> tile.setting(TileDefaults.TITLE)?.takeIf { it.isNotBlank() } ?: tile.type.label
    else -> tile.type.label
}
