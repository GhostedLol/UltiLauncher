package io.github.ghostedlol.ultilauncher.shell.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import io.github.ghostedlol.ultilauncher.shell.ShellTab
import io.github.ghostedlol.ultilauncher.shell.moved
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Where a tab dragged up out of the bar is dropped: the left, middle or right third of the bar. */
enum class TabDrop(val label: String, val icon: String) {
    Pc("Send to PC", LineIcons.MONITOR),
    Close("Close", LineIcons.CLOSE),
    Tablet("Send to tablet", LineIcons.TABLET),
    ;

    companion object {
        /** The zone under [x] in a bar [width] wide. */
        fun at(x: Float, width: Float): TabDrop = when {
            width <= 0f -> Close
            x < width / 3f -> Pc
            x > width * 2f / 3f -> Tablet
            else -> Close
        }
    }
}

/** Height of the bar's tab row. */
val ShellBarHeight = 44.dp

/**
 * The shell's bottom bar: a fixed Home button, then one text/icon tab per open thing, in the
 * style of the Claude tile's tabs (flat, 2dp accent underline under the active one).
 *
 * Tap opens, X or swipe-up closes, long-press then drag reorders (reported once on release
 * through [onReorder]). Long-press then drag *up* lifts the tab into a floating pill and the bar
 * turns into three drop zones — Send to PC (left), Close (middle), Send to tablet (right) —
 * reported through [onDrop]; dragging back down cancels. The row scrolls sideways when there
 * are many tabs.
 *
 * Stateless so it can be drawn by the home screen, the accessibility overlay and screenshot
 * tests alike. [activeTabId] is the in-launcher tab in front, or null.
 */
@Composable
fun ShellTabBar(
    tabs: List<ShellTab>,
    activeTabId: String?,
    homeActive: Boolean,
    onHome: () -> Unit,
    onOpen: (String) -> Unit,
    onClose: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    onDrop: ((String, TabDrop) -> Unit)? = null,
    usagePrompt: Boolean = false,
    onUsageAllow: () -> Unit = {},
    onUsageDismiss: () -> Unit = {},
) {
    val haptics = LocalHaptics.current
    val tabIds = tabs.map { it.id }
    val order = remember { mutableStateListOf<String>().apply { addAll(tabIds) } }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragDx by remember { mutableFloatStateOf(0f) }
    val widths = remember { mutableStateMapOf<String, Float>() }
    val tabX = remember { mutableStateMapOf<String, Float>() }
    var barX by remember { mutableFloatStateOf(0f) }
    var barWidth by remember { mutableFloatStateOf(0f) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    var fingerX by remember { mutableFloatStateOf(0f) }
    var lifted by remember { mutableStateOf(false) }
    val liftThreshold = with(LocalDensity.current) { 22.dp.toPx() }

    // Follow the sources unless the user is in the middle of a drag.
    LaunchedEffect(tabIds, dragging) {
        if (dragging == null && order.toList() != tabIds) {
            order.clear()
            order.addAll(tabIds)
        }
    }
    val byId = tabs.associateBy { it.id }
    val shown = order.filter { it in byId } + tabIds.filter { it !in order }

    Column(modifier.fillMaxWidth().background(LauncherColors.Background)) {
        if (usagePrompt) UsagePrompt(onUsageAllow, onUsageDismiss)
        Box(
            Modifier.fillMaxWidth().height(ShellBarHeight).onGloballyPositioned {
                barX = it.positionInRoot().x
                barWidth = it.size.width.toFloat()
            },
        ) {
        Row(
            Modifier.fillMaxSize().graphicsLayer { alpha = if (lifted) 0f else 1f },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HomeButton(active = homeActive, onClick = onHome)
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                shown.forEach { id ->
                    val tab = byId[id] ?: return@forEach
                    key(id) {
                        BarTab(
                            tab = tab,
                            selected = id == activeTabId,
                            dragging = dragging == id,
                            dragDx = dragDx,
                            onOpen = { if (id != activeTabId) haptics.perform(HapticEvent.Switch); onOpen(id) },
                            onClose = { onClose(id) },
                            onDragStart = {
                                haptics.perform(HapticEvent.DragPickUp)
                                order.clear()
                                order.addAll(tabIds)
                                dragging = id
                                dragDx = 0f
                                dragDy = 0f
                                lifted = false
                            },
                            onDrag = { dx, dy, x ->
                                fingerX = (tabX[id] ?: 0f) + x - barX
                                dragDy += dy
                                if (onDrop != null) {
                                    val up = dragDy < -liftThreshold
                                    val back = dragDy > -liftThreshold / 2
                                    if (!lifted && up) {
                                        lifted = true
                                        haptics.perform(HapticEvent.DragPickUp)
                                    } else if (lifted && back) {
                                        lifted = false
                                    }
                                }
                                if (lifted) return@BarTab
                                dragDx += dx
                                val index = order.indexOf(id)
                                val nextWidth = order.getOrNull(index + 1)?.let { widths[it] } ?: 0f
                                val previousWidth = order.getOrNull(index - 1)?.let { widths[it] } ?: 0f
                                if (nextWidth > 0f && dragDx > nextWidth / 2) {
                                    swap(order, index, index + 1)
                                    haptics.perform(HapticEvent.Snap)
                                    dragDx -= nextWidth
                                } else if (previousWidth > 0f && dragDx < -previousWidth / 2) {
                                    swap(order, index, index - 1)
                                    haptics.perform(HapticEvent.Snap)
                                    dragDx += previousWidth
                                }
                            },
                            onDragEnd = { cancelled ->
                                val drop = if (lifted && !cancelled) TabDrop.at(fingerX, barWidth) else null
                                dragging = null
                                dragDx = 0f
                                dragDy = 0f
                                lifted = false
                                haptics.perform(HapticEvent.Drop)
                                if (drop != null) onDrop?.invoke(id, drop) else onReorder(order.toList())
                            },
                            modifier = Modifier
                                .onSizeChanged { widths[id] = it.width.toFloat() }
                                .onGloballyPositioned { tabX[id] = it.positionInRoot().x },
                        )
                    }
                }
            }
        }
        val liftedTab = dragging?.let { byId[it] }
        if (lifted && liftedTab != null) {
            DropZones(TabDrop.at(fingerX, barWidth), fingerX, liftedTab)
        }
        }
    }
}

/** The bar while a tab is lifted: three zones and the tab as a pill under the finger. */
@Composable
private fun DropZones(hover: TabDrop, fingerX: Float, tab: ShellTab) {
    val type = LauncherTheme.type
    val density = LocalDensity.current
    var pillWidth by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TabDrop.entries.forEach { zone ->
                val on = zone == hover
                val tint = when {
                    !on -> LauncherColors.Placeholder
                    zone == TabDrop.Close -> LauncherColors.Down
                    else -> LauncherColors.Accent
                }
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (on) tint.copy(alpha = 0.18f) else LauncherColors.Tile)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (zone == TabDrop.Pc) Arrangement.Start else if (zone == TabDrop.Tablet) Arrangement.End else Arrangement.Center,
                ) {
                    LineIcon(zone.icon, tint, size = 16.dp)
                    Text(
                        zone.label,
                        style = type.ui(12.sp, tint, if (on) FontWeight.SemiBold else FontWeight.Normal),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
        // The lifted tab, centred under the finger.
        Row(
            Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer { translationX = fingerX - pillWidth / 2 }
                .onSizeChanged { pillWidth = it.width.toFloat() }
                .clip(RoundedCornerShape(16.dp))
                .background(LauncherColors.Text)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when {
                tab.packageName != null -> PackageIcon(tab.packageName, 16.dp)
                tab.icon != null -> LineIcon(tab.icon, LauncherColors.Background, size = 14.dp)
            }
            Text(
                tab.title,
                style = type.ui(12.sp, LauncherColors.Background, FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = with(density) { 96.dp }),
            )
        }
    }
}

private fun swap(order: SnapshotStateList<String>, from: Int, to: Int) {
    val moved = order.toList().moved(from, to)
    order.clear()
    order.addAll(moved)
}

@Composable
private fun HomeButton(active: Boolean, onClick: () -> Unit) {
    val accent = LauncherColors.Accent
    Box(
        Modifier
            .height(ShellBarHeight)
            .padding(start = 8.dp)
            .semantics {
                selected = active
                contentDescription = "Home"
            }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp)
            .underline(active, accent),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(LineIcons.HOME, if (active) LauncherColors.Text else LauncherColors.Placeholder, size = 20.dp)
    }
}

@Composable
private fun BarTab(
    tab: ShellTab,
    selected: Boolean,
    dragging: Boolean,
    dragDx: Float,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    onDragStart: () -> Unit,
    /** dx, dy and the finger's x inside the tab. */
    onDrag: (Float, Float, Float) -> Unit,
    /** true when the gesture was cancelled rather than released. */
    onDragEnd: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    val accent = LauncherColors.Accent
    val closeThreshold = with(LocalDensity.current) { 28.dp.toPx() }
    val dragStart by rememberUpdatedState(onDragStart)
    val dragMove by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val close by rememberUpdatedState(onClose)
    var swipe by remember { mutableFloatStateOf(0f) }
    Row(
        modifier
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                translationX = if (dragging) dragDx else 0f
                translationY = swipe.coerceAtMost(0f)
                alpha = if (swipe < 0f) (1f - abs(swipe) / (closeThreshold * 3)).coerceIn(0.3f, 1f) else 1f
                if (dragging) {
                    scaleX = 1.04f
                    scaleY = 1.04f
                }
            }
            .height(ShellBarHeight)
            .semantics {
                this.selected = selected
                contentDescription = tab.title
            }
            .pointerInput(tab.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragStart() },
                    onDrag = { change, amount ->
                        change.consume()
                        dragMove(amount.x, amount.y, change.position.x)
                    },
                    onDragEnd = { dragEnd(false) },
                    onDragCancel = { dragEnd(true) },
                )
            }
            .pointerInput(tab.id) {
                detectVerticalDragGestures(
                    onDragStart = { swipe = 0f },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        swipe += amount
                    },
                    onDragEnd = {
                        val closing = swipe < -closeThreshold
                        swipe = 0f
                        if (closing) close()
                    },
                    onDragCancel = { swipe = 0f },
                )
            }
            .clickable(role = Role.Tab, onClick = onOpen)
            .padding(start = 12.dp, end = 4.dp)
            .underline(selected, accent),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            tab.packageName != null -> PackageIcon(tab.packageName, 20.dp)
            tab.icon != null -> LineIcon(tab.icon, if (selected) LauncherColors.Text else LauncherColors.Placeholder, size = 18.dp)
        }
        Text(
            tab.title,
            style = type.ui(
                14.sp,
                color = if (selected) LauncherColors.Text else LauncherColors.Placeholder,
                weight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 104.dp),
        )
        if (tab.badge > 0) {
            Box(
                Modifier.size(16.dp).clip(RoundedCornerShape(8.dp)).background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (tab.badge > 9) "9+" else tab.badge.toString(),
                    style = type.ui(9.sp, LauncherColors.OnAccent, FontWeight.SemiBold),
                )
            }
        }
        Box(
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .semantics { contentDescription = "Close ${tab.title}" }
                .clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(LineIcons.CLOSE, LauncherColors.Placeholder, size = 12.dp, strokeWidth = 2f)
        }
    }
}

/** The 2dp accent underline of the Claude tile's tabs. */
private fun Modifier.underline(visible: Boolean, color: androidx.compose.ui.graphics.Color): Modifier =
    drawBehind {
        if (visible) {
            val y = size.height - 1.dp.toPx()
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
        }
    }

@Composable
private fun UsagePrompt(onAllow: () -> Unit, onDismiss: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "To list apps you open outside the launcher, allow usage access.",
            style = type.ui(12.sp, LauncherColors.TextMuted),
            modifier = Modifier.weight(1f),
        )
        Text(
            "Allow",
            style = type.ui(13.sp, LauncherColors.Accent, FontWeight.SemiBold),
            modifier = Modifier.clickable(role = Role.Button, onClick = onAllow).padding(8.dp),
        )
        Text(
            "Not now",
            style = type.ui(13.sp, LauncherColors.Placeholder),
            modifier = Modifier.clickable(role = Role.Button, onClick = onDismiss).padding(8.dp),
        )
    }
}

/** An installed app's icon, loaded off the main thread; a quiet placeholder until then or when missing. */
@Composable
fun PackageIcon(packageName: String, size: Dp) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    var bitmap: ImageBitmap? by remember(packageName, px) { mutableStateOf(null) }
    LaunchedEffect(packageName, px) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(px, px).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(LauncherColors.IconTile)) {
        bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.size(size)) }
    }
}
