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

/** Apps grouped for the drawer, in [AppCategory] order, empty groups dropped. */
fun groupByCategory(apps: List<AppEntry>): List<Pair<AppCategory, List<AppEntry>>> =
    apps.groupBy { it.category }
        .toSortedMap(compareBy { it.ordinal })
        .map { (category, list) -> category to list }
