package io.github.ghostedlol.ultilauncher.data.apps

/** One launchable activity, in one user profile. */
data class AppEntry(
    val packageName: String,
    val className: String,
    val label: String,
    val userSerial: Long,
    val category: AppCategory,
    /** Category the app declares in its manifest (ApplicationInfo.category). */
    val declaredCategory: Int = -1,
) {
    /** Stable id used for favourites, category overrides and icon caching. */
    val key: String get() = "$packageName/$className#$userSerial"
}

/** Drawer groups, in display order. */
enum class AppCategory(val label: String) {
    /** The drawer's first card: the last apps you opened, newest first. Never assigned to an app. */
    Recent("Recent"),
    Communication("Communication"),
    Social("Social"),
    Google("Google"),
    Microsoft("Microsoft"),
    Design("Design & 3D"),
    Money("Money"),
    Productivity("Productivity"),
    Video("Video"),
    Music("Music & audio"),
    Photos("Photos & camera"),
    Games("Games"),
    Shopping("Shopping"),
    Food("Food"),
    Travel("Travel & maps"),
    Health("Health & fitness"),
    News("News & reading"),
    Education("Learning"),
    Tools("Tools"),
    Other("Other"),
    ;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name }
    }
}

/** Categories an app can be put in (everything except [AppCategory.Recent]). */
val assignableCategories: List<AppCategory> get() = AppCategory.entries.filter { it != AppCategory.Recent }

/** Apps grouped for the drawer, in [AppCategory] order, empty groups dropped. */
fun groupByCategory(apps: List<AppEntry>): List<Pair<AppCategory, List<AppEntry>>> =
    apps.groupBy { it.category }
        .toSortedMap(compareBy { it.ordinal })
        .map { (category, list) -> category to list }

/**
 * The drawer: a Recent card on top ([recent] package names, newest first, at most [limit]),
 * then [groupByCategory]. A package with several launcher entries shows its main-profile one.
 */
fun drawerGroups(apps: List<AppEntry>, recent: List<String>, limit: Int = 8): List<Pair<AppCategory, List<AppEntry>>> {
    val byPackage = apps.groupBy { it.packageName }.mapValues { (_, list) -> list.minBy { it.userSerial } }
    val recentApps = recent.asSequence().distinct().mapNotNull { byPackage[it] }.take(limit).toList()
    val groups = groupByCategory(apps)
    return if (recentApps.isEmpty()) groups else listOf(AppCategory.Recent to recentApps) + groups
}
