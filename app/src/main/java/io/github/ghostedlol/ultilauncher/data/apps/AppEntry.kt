package io.github.ghostedlol.ultilauncher.data.apps

import android.content.pm.ApplicationInfo

/** One launchable activity, in one user profile. */
data class AppEntry(
    val packageName: String,
    val className: String,
    val label: String,
    val userSerial: Long,
    val category: AppCategory,
) {
    /** Stable id used for favourites and icon caching. */
    val key: String get() = "$packageName/$className#$userSerial"
}

/** Groups for the app drawer, from the category each app declares in its manifest. */
enum class AppCategory(val label: String) {
    Productivity("Productivity"),
    Social("Social"),
    Video("Video"),
    Audio("Music & audio"),
    Images("Photos"),
    Games("Games"),
    News("News"),
    Maps("Maps & travel"),
    Accessibility("Accessibility"),
    Other("Other"),
    ;

    companion object {
        fun from(code: Int): AppCategory = when (code) {
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> Productivity
            ApplicationInfo.CATEGORY_SOCIAL -> Social
            ApplicationInfo.CATEGORY_VIDEO -> Video
            ApplicationInfo.CATEGORY_AUDIO -> Audio
            ApplicationInfo.CATEGORY_IMAGE -> Images
            ApplicationInfo.CATEGORY_GAME -> Games
            ApplicationInfo.CATEGORY_NEWS -> News
            ApplicationInfo.CATEGORY_MAPS -> Maps
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> Accessibility
            else -> Other
        }
    }
}

/** Apps grouped for the drawer, in [AppCategory] order, empty groups dropped. */
fun groupByCategory(apps: List<AppEntry>): List<Pair<AppCategory, List<AppEntry>>> =
    apps.groupBy { it.category }
        .toSortedMap(compareBy { it.ordinal })
        .map { (category, list) -> category to list }
