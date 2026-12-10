package io.github.ghostedlol.ultilauncher.ui.home

import io.github.ghostedlol.ultilauncher.ui.theme.Motion
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.R
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.favourites.FavouritesRepository
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.data.surface.GridRect
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.ui.shade.verticalDragWithVelocity
import io.github.ghostedlol.ultilauncher.ui.surface.EdgeDrop
import io.github.ghostedlol.ultilauncher.ui.surface.EdgeDropStrip
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceDragState
import io.github.ghostedlol.ultilauncher.ui.surface.TileSurface
import io.github.ghostedlol.ultilauncher.ui.apps.AppActions
import io.github.ghostedlol.ultilauncher.ui.apps.AppPressable
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.appIconShape
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.autoFit
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileContent
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileEditActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileEditOverlay
import io.github.ghostedlol.ultilauncher.ui.home.tiles.SelectedTileActions
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Everything page 1 can trigger. Defaults are no-ops for previews and screenshot tests. */
data class HomeCallbacks(
    val openApp: (String) -> Unit = {},
    val openUrl: (String) -> Unit = {},
    val openSearch: () -> Unit = {},
    val openDrawer: () -> Unit = {},
    val voiceSearch: () -> Unit = {},
    val openOptions: () -> Unit = {},
    val startEditing: () -> Unit = {},
    val stopEditing: () -> Unit = {},
    val addTile: () -> Unit = {},
    val openTileSettings: (TileConfig) -> Unit = {},
    val appActions: AppActions = AppActions(),
    /** Pull the shade down from the grab handle: finger deltas in px, then the release velocity. */
    val openShade: () -> Unit = {},
    val shadeDrag: (Float) -> Unit = {},
    val shadeSettle: (Float) -> Unit = {},
    /** A tile was dropped on [GridRect] while editing. */
    /** Tile [id] was dragged to just before [beforeId] (null: to the end). */
    val moveTile: (id: String, beforeId: String?) -> Unit = { _, _ -> },
    val resizeTile: (String, io.github.ghostedlol.ultilauncher.data.surface.TileFootprint) -> Unit = { _, _ -> },
    /** Dragging a tile to the top edge hands it to the shade. */
    val edgeDrop: EdgeDrop? = null,
    /** Double tap on empty space (between tiles, the header, margins). */
    val doubleTap: () -> Unit = {},
)

/** Reserved space between the scrolling tiles and the favourites row. */
private val FavouritesGap = 12.dp

/** cubic-bezier(.2,.9,.15,1) from the mockup's expand script. */
val ExpandEasing = Motion.Emphasized
const val EXPAND_MS = Motion.EXPAND_MS

@OptIn(ExperimentalSharedTransitionApi::class)
val ExpandBounds = BoundsTransform { _, _ -> tween(EXPAND_MS, easing = ExpandEasing) }

fun sharedKey(tileId: String) = "tile-$tileId"

/**
 * Home page 1: header and tiles scroll; favourites and search stay docked at the bottom.
 * [tiles] and [favourites] are null while loading.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeContent(
    header: HeaderState?,
    favourites: List<AppEntry>?,
    tiles: List<TileConfig>?,
    data: TileData,
    callbacks: HomeCallbacks,
    showFavourites: Boolean = true,
    tileActions: TileActions = TileActions(),
    editing: Boolean = false,
    edit: TileEditActions = TileEditActions(),
    expandedId: String? = null,
    liveWeb: Boolean = false,
    sharedScope: SharedTransitionScope? = null,
    battery: io.github.ghostedlol.ultilauncher.data.device.BatteryLevel? = null,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
) {
    val haptics = LocalHaptics.current
    val startEditing = {
        haptics.perform(HapticEvent.LongPress)
        callbacks.startEditing()
    }
    // The notifications tile only takes space while there is something to show (always while editing).
    val hideNotifications = !editing && (!data.notificationsReady || (data.notificationAccess && data.notifications.isEmpty()))
    val visibleTiles = remember(tiles, hideNotifications) {
        if (hideNotifications) tiles?.filterNot { it.type == TileType.Notifications } else tiles
    }
    val items = remember(visibleTiles) { visibleTiles?.let { SurfaceEngine.fromTiles(it, SurfaceSpec.Home) } }
    val favouritesVisible = showFavourites && (editing || !favourites.isNullOrEmpty())
    val dragState = remember { SurfaceDragState() }
    Box(
        Modifier
            .fillMaxSize()
            .background(io.github.ghostedlol.ultilauncher.ui.components.pageBackground())
            // Only taps nothing else consumed reach here: tiles, icons and buttons take theirs first.
            .pointerInput(editing) {
                if (!editing) detectTapGestures(onDoubleTap = { callbacks.doubleTap() })
            }
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).union(WindowInsets(bottom = 28.dp)),
                ),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HomeHeader(
                    header,
                    battery = battery,
                    onLongPress = callbacks.openOptions,
                    modifier = Modifier.padding(top = 22.dp, start = 4.dp, end = 4.dp, bottom = 0.dp).fillMaxWidth().heightIn(min = 64.dp),
                )
                GlanceLine(header, data, tileActions)
                if (editing) {
                    EditBar(callbacks)
                }
                if (items != null) {
                    val items = SurfaceEngine.applyAuto(items, SurfaceSpec.Home) { tile, cols -> autoFit(tile, data, cols) }
                    TileSurface(
                        spec = SurfaceSpec.Home,
                        items = items,
                        editing = editing,
                        dragState = dragState,
                        edgeDrop = callbacks.edgeDrop,
                        // Save the order the drag showed: the stored layout can differ from this one (auto
                        // sizes, a hidden notifications tile), so a grid cell would land elsewhere in it.
                        onMove = { id, target ->
                            val order = SurfaceEngine.moveTo(items, id, target, SurfaceSpec.Home)
                            callbacks.moveTile(id, order.getOrNull(order.indexOfFirst { it.id == id } + 1)?.id)
                        },
                        onResize = callbacks.resizeTile,
                        onAutoScroll = { scroll.dispatchRawDelta(it) },
                        arrange = true,
                        selectedOverlay = { item ->
                            SelectedTileActions(item.tileForDrawing(), edit, callbacks.openTileSettings, Modifier.align(Alignment.TopEnd))
                        },
                        editOverlay = { item ->
                            TileEditOverlay(
                                item.tileForDrawing(),
                                isFirst = items.firstOrNull()?.id == item.id,
                                isLast = items.lastOrNull()?.id == item.id,
                                edit = edit,
                                onSettings = callbacks.openTileSettings,
                            )
                        },
                    ) { item ->
                        val tile = item.tileForDrawing()
                        Box(
                            Modifier.fillMaxSize()
                                .semantics {
                                    customActions = listOf(CustomAccessibilityAction("Edit home layout") { startEditing(); true })
                                },
                        ) {
                            SharedTile(tile, data, tileActions, expandedId, liveWeb && !editing, startEditing, sharedScope)
                        }
                    }
                    if (tiles.isNullOrEmpty()) {
                        Text(
                            "No tiles. Long-press here or open options to add some.",
                            style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted),
                            modifier = Modifier.padding(8.dp).clickable(role = Role.Button, onClick = callbacks.addTile),
                        )
                    }
                }
            }
            if (favouritesVisible) {
                // Fixed gap: tiles scroll in the region above and never run under the row.
                Spacer(Modifier.height(FavouritesGap))
                FavouritesRow(favourites, editing, callbacks, Modifier.padding(horizontal = 20.dp).fillMaxWidth())
            }
            SearchRow(callbacks, Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp))
        }
        EdgeDropStrip(dragState, callbacks.edgeDrop, Modifier.align(Alignment.TopCenter))
        GrabHandle(callbacks, Modifier.align(Alignment.TopCenter))
    }
}

/** A tile that can expand: wrapped so it is the source of the shared-bounds transform. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun SharedTile(
    tile: TileConfig,
    data: TileData,
    actions: TileActions,
    expandedId: String?,
    liveWeb: Boolean,
    onLongPress: () -> Unit,
    sharedScope: SharedTransitionScope?,
) {
    if (sharedScope == null || !tile.type.expandable) {
        TileContent(tile, data, actions, liveWeb, onLongPress, Modifier.fillMaxSize())
        return
    }
    with(sharedScope) {
        AnimatedVisibility(
            visible = expandedId != tile.id,
            enter = fadeIn(tween(EXPAND_MS, easing = ExpandEasing)),
            exit = fadeOut(tween(EXPAND_MS / 2)),
        ) {
            TileContent(
                tile, data, actions, liveWeb, onLongPress,
                Modifier
                    .fillMaxSize()
                    .sharedBounds(
                        rememberSharedContentState(sharedKey(tile.id)),
                        animatedVisibilityScope = this@AnimatedVisibility,
                        boundsTransform = ExpandBounds,
                        clipInOverlayDuringTransition = OverlayClip(LauncherShapes.Tile),
                    ),
            )
        }
    }
}

@Composable
private fun EditBar(callbacks: HomeCallbacks) {
    val type = LauncherTheme.type
    Row(
        Modifier
            .fillMaxWidth()
            .clip(LauncherShapes.Tile)
            .background(LauncherColors.Accent.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Editing home", style = type.ui(14.sp, weight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
        BarPill("Add tile", LineIcons.PLUS, callbacks.addTile)
        BarPill("Options", LineIcons.SETTINGS, callbacks.openOptions)
        Box(
            Modifier.height(34.dp).clip(LauncherShapes.Pill).background(LauncherColors.Accent)
                .clickable(role = Role.Button, onClick = callbacks.stopEditing).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Done", style = type.ui(13.sp, LauncherColors.OnAccent, FontWeight.SemiBold))
        }
    }
}

@Composable
private fun BarPill(label: String, icon: String, onClick: () -> Unit) {
    Row(
        Modifier.height(34.dp).clip(LauncherShapes.Pill).background(LauncherColors.Tile)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 14.dp, strokeWidth = 1.7f)
        Text(label, style = LauncherTheme.type.ui(12.sp))
    }
}

/**
 * 40×4 handle, 6dp from the top. When the camera punch-hole sits over it, it moves just
 * below the hole. Pulling down from anywhere along the top edge drags the shade open; tapping
 * the handle opens it too.
 */
@Composable
private fun GrabHandle(callbacks: HomeCallbacks, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val view = LocalView.current
    // Reading the cutout inset recomposes this when the window's insets arrive or change.
    val cutoutInset = WindowInsets.displayCutout.getTop(density)
    // While the status bar is shown (Android's navigation hidden), start below it: touches on it
    // go to Android, not the launcher.
    val statusInset = WindowInsets.statusBars.getTop(density)
    val top = remember(cutoutInset, statusInset, view.width) {
        val rect = view.rootWindowInsets?.displayCutout?.boundingRectTop
        val centre = view.width / 2
        val belowCutout = if (rect == null || rect.isEmpty || centre !in rect.left..rect.right) {
            6.dp
        } else {
            with(density) { rect.bottom.toDp() } + 4.dp
        }
        maxOf(belowCutout, with(density) { statusInset.toDp() } + 2.dp)
    }
    val description = stringResource(R.string.cd_quick_settings)
    Box(
        modifier
            .fillMaxWidth()
            .height(top + 22.dp)
            .verticalDragWithVelocity(onDelta = callbacks.shadeDrag, onEnd = callbacks.shadeSettle),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .padding(top = top)
                .size(width = 72.dp, height = 20.dp)
                .clickable(role = Role.Button, onClick = callbacks.openShade)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(LauncherColors.Handle))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeHeader(
    state: HeaderState?,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    battery: io.github.ghostedlol.ultilauncher.data.device.BatteryLevel? = null,
) {
    val type = LauncherTheme.type
    Row(
        modifier.combinedClickable(
            interactionSource = null,
            indication = null,
            onClickLabel = null,
            onLongClickLabel = "Launcher options",
            onLongClick = onLongPress,
            onClick = {},
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state == null) return@Row
        Text(state.day, style = type.dayNumber)
        Column {
            Text(state.weekday, style = type.dateLabel)
            Text(state.month, style = type.dateLabel.copy(color = LauncherColors.TextMuted))
        }
        Spacer(Modifier.weight(1f))
        Column(
            Modifier.align(Alignment.Top).padding(top = 6.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(state.time, style = type.clock)
            if (battery != null) BatteryReadout(battery)
        }
    }
}

/** "84%" with a small battery glyph; accent while charging, red at 15% or less. */
@Composable
private fun BatteryReadout(battery: io.github.ghostedlol.ultilauncher.data.device.BatteryLevel) {
    val type = LauncherTheme.type
    val color = when {
        battery.charging -> LauncherColors.Online
        battery.percent <= 15 -> LauncherColors.Down
        else -> LauncherColors.TextMuted
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Battery ${battery.percent} percent" + if (battery.charging) ", charging" else ""
        },
    ) {
        Canvas(Modifier.size(width = 20.dp, height = 10.dp)) {
            val stroke = 1.3.dp.toPx()
            val nub = 2.dp.toPx()
            val bodyW = size.width - nub
            drawRoundRect(
                color = color,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(bodyW - stroke, size.height - stroke),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
            )
            val inset = stroke * 2
            val fillW = (bodyW - inset * 2) * battery.percent / 100f
            drawRoundRect(
                color = color,
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(fillW.coerceAtLeast(0f), size.height - inset * 2),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()),
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(bodyW, size.height * 0.3f),
                size = androidx.compose.ui.geometry.Size(nub, size.height * 0.4f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()),
            )
        }
        Text("${battery.percent}%", style = type.ui(12.sp, color))
    }
}

/** Five favourite slots; while editing, empty slots show a placeholder that opens the app drawer, where long-press adds a favourite. */
@Composable
private fun FavouritesRow(favourites: List<AppEntry>?, editing: Boolean, callbacks: HomeCallbacks, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        // Each frame is a little wider than its icon but always leaves a gap to its neighbours,
        // so the frames read as separate shapes and never join into a bar.
        val slot = maxWidth / FavouritesRepository.MAX
        val frame = (slot - 12.dp).coerceIn(48.dp, 64.dp)
        val icon = frame - 16.dp
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(FavouritesRepository.MAX) { index ->
                val app = favourites?.getOrNull(index)
                Box(Modifier.width(slot), contentAlignment = Alignment.Center) {
                    when {
                        app != null -> AppPressable(app, callbacks.appActions, isFavourite = true) {
                            FavouriteFrame(frame) { AppIcon(app, size = icon, showBadge = true) }
                        }
                        favourites == null -> FavouriteFrame(frame) { Box(Modifier.size(icon).clip(appIconShape(icon)).background(LauncherColors.IconTile)) }
                        !editing -> Spacer(Modifier.size(frame))
                        else -> FavouriteFrame(
                            frame,
                            Modifier.clickable(onClickLabel = "Add a favourite from all apps", role = Role.Button, onClick = callbacks.openDrawer),
                        ) {
                            LineIcon(LineIcons.PLUS, LauncherColors.Placeholder, size = 18.dp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * One favourite's frame: the icon shape, larger than the icon, with a thin border. There is no
 * bar behind the row.
 */
@Composable
private fun FavouriteFrame(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = appIconShape(size)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(LauncherColors.Tile.copy(alpha = 0.6f))
            .border(1.dp, LauncherColors.InputBorder.copy(alpha = 0.6f), shape),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun SearchRow(callbacks: HomeCallbacks, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .weight(1f)
                .height(52.dp)
                .clip(LauncherShapes.Pill)
                .background(LauncherColors.SearchPill)
                .clickable(onClickLabel = "Search", role = Role.Button, onClick = callbacks.openSearch)
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LineIcon(LineIcons.SEARCH, tint = LauncherColors.Placeholder, size = 17.dp, strokeWidth = 1.9f)
            Text(
                stringResource(R.string.search_hint),
                style = LauncherTheme.type.search,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .size(44.dp)
                    .clip(LauncherShapes.Pill)
                    .clickable(role = Role.Button, onClick = callbacks.voiceSearch),
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(
                    LineIcons.MIC,
                    tint = LauncherColors.IconMuted,
                    size = 17.dp,
                    contentDescription = stringResource(R.string.cd_voice_search),
                )
            }
        }
        AllAppsButton(callbacks.openDrawer)
    }
}

@Composable
private fun AllAppsButton(onClick: () -> Unit) {
    val description = stringResource(R.string.cd_all_apps)
    val dot = LauncherColors.IconLight
    Box(
        Modifier
            .size(52.dp)
            .clip(LauncherShapes.Pill)
            .background(LauncherColors.SearchPill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(19.dp)) {
            val unit = size.minDimension / 24f
            for (y in listOf(6f, 12f, 18f)) for (x in listOf(6f, 12f, 18f)) {
                drawCircle(dot, radius = 1.7f * unit, center = Offset(x * unit, y * unit))
            }
        }
    }
}

/** Next event or what's playing, under the date. Tapping opens it. Hidden when there's nothing. */
@Composable
private fun GlanceLine(header: HeaderState?, data: TileData, actions: TileActions) {
    if (header == null) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val events = (data.calendar as? io.github.ghostedlol.ultilauncher.ui.home.tiles.CalendarState.Ready)?.events.orEmpty()
    val playing = data.nowPlaying?.takeIf { it.isPlaying }?.let { it.title to it.artist }
    // header changes every minute, so this re-evaluates with the clock.
    val glance = remember(header, events, playing) {
        GlanceRules.pick(events, playing, System.currentTimeMillis(), android.text.format.DateFormat.is24HourFormat(context))
    }
    androidx.compose.animation.AnimatedVisibility(
        glance != null,
        enter = fadeIn(tween(Motion.SHADE_MS)) + androidx.compose.animation.expandVertically(tween(Motion.SHADE_MS, easing = Motion.Emphasized)),
        exit = fadeOut(tween(Motion.FADE_OUT_MS)) + androidx.compose.animation.shrinkVertically(tween(Motion.SHADE_MS)),
    ) {
        val g = glance ?: return@AnimatedVisibility
        val (icon, tint) = when (g) {
            is Glance.Event -> LineIcons.CALENDAR to LauncherColors.Accent
            is Glance.Playing -> LineIcons.MUSIC to LauncherColors.IconPink
        }
        Row(
            Modifier
                .padding(start = 4.dp, end = 4.dp)
                .clip(LauncherShapes.Pill)
                .clickable(role = Role.Button, onClickLabel = "Open") {
                    when (g) {
                        is Glance.Event -> actions.openCalendarEvent(g.event)
                        is Glance.Playing -> actions.mediaOpen()
                    }
                }
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LineIcon(icon, tint, size = 15.dp, strokeWidth = 1.9f)
            Text(g.text, style = LauncherTheme.type.ui(14.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
