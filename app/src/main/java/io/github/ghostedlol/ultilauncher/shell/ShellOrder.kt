package io.github.ghostedlol.ultilauncher.shell

/** Most ids kept in the saved tab order; the oldest positions drop first. */
const val MAX_SAVED_ORDER = 200

/**
 * Merges every source's tabs into the bar's order.
 *
 * Position comes from [savedOrder] (the user's reorder, persisted), then [ShellTab.order].
 * Tabs in neither list follow, oldest [ShellTab.lastUsed] first, so a newly opened tab appears
 * at the right and the bar doesn't reshuffle every time a tab is used. Duplicate ids keep the
 * first occurrence.
 */
fun mergeShellTabs(tabs: List<ShellTab>, savedOrder: List<String>): List<ShellTab> {
    val unique = tabs.distinctBy { it.id }
    val saved = savedOrder.withIndex().associate { (index, id) -> id to index }
    val (known, fresh) = unique.partition { it.id in saved }
    val (hinted, unplaced) = fresh.partition { it.order != null }
    return known.sortedBy { saved.getValue(it.id) } +
        hinted.sortedWith(compareBy<ShellTab> { it.order }.thenBy { it.lastUsed }) +
        unplaced.sortedBy { it.lastUsed }
}

/** Moves the item at [from] to [to] (both clamped); returns the same list when nothing moves. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices) return this
    val target = to.coerceIn(0, lastIndex)
    if (target == from) return this
    return toMutableList().apply { add(target, removeAt(from)) }
}

/**
 * The order to save after the visible tabs became [visibleIds]: those first, then saved ids
 * that aren't open right now (so a closed tab keeps its slot if it comes back), capped.
 */
fun nextSavedOrder(visibleIds: List<String>, savedOrder: List<String>): List<String> =
    (visibleIds + savedOrder.filterNot { it in visibleIds }).distinct().take(MAX_SAVED_ORDER)
