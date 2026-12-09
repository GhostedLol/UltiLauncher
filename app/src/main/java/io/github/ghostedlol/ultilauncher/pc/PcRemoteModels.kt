package io.github.ghostedlol.ultilauncher.pc

import org.json.JSONObject

/** A Start-menu shortcut on the PC. */
data class PcApp(val id: String, val name: String)

/** One file or folder in the PC's file browser. */
data class PcEntry(val name: String, val path: String, val isDir: Boolean, val size: Long, val modifiedEpochSeconds: Double)

/** A folder listing. [path] is empty for the roots; [parent] is null at the roots and empty at a drive's top. */
data class PcFolder(val path: String, val parent: String?, val entries: List<PcEntry>)

enum class MouseButton(val wire: String) { Left("left"), Right("right"), Middle("middle") }

/** Keys and shortcuts the companion accepts (see companion `remote.KEYS`). */
enum class RemoteKey(val wire: String, val label: String) {
    Escape("escape", "Esc"),
    Tab("tab", "Tab"),
    Enter("enter", "Enter"),
    Backspace("backspace", "⌫"),
    Delete("delete", "Del"),
    Left("left", "←"),
    Up("up", "↑"),
    Down("down", "↓"),
    Right("right", "→"),
    Home("home", "Home"),
    End("end", "End"),
    PageUp("pageup", "PgUp"),
    PageDown("pagedown", "PgDn"),
    Windows("windows", "Win"),
    AltTab("alt_tab", "Alt+Tab"),
    ShowDesktop("show_desktop", "Desktop"),
    TaskManager("task_manager", "Task Mgr"),
    Copy("copy", "Copy"),
    Paste("paste", "Paste"),
}

object RemoteParse {
    fun apps(json: String): List<PcApp> = runCatching {
        val arr = JSONObject(json).getJSONArray("apps")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            PcApp(id, o.optString("name", id))
        }
    }.getOrDefault(emptyList())

    fun folder(json: String): PcFolder? = runCatching {
        val o = JSONObject(json)
        val arr = o.getJSONArray("entries")
        val entries = (0 until arr.length()).mapNotNull { i ->
            val e = arr.optJSONObject(i) ?: return@mapNotNull null
            val path = e.optString("path").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            PcEntry(
                name = e.optString("name", path),
                path = path,
                isDir = e.optBoolean("dir"),
                size = e.optLong("size"),
                modifiedEpochSeconds = e.optDouble("modified", 0.0),
            )
        }
        PcFolder(o.optString("path"), if (o.isNull("parent")) null else o.optString("parent"), entries)
    }.getOrNull()
}
