package io.github.ghostedlol.ultilauncher.shell

import io.github.ghostedlol.ultilauncher.shell.apps.OpenApp
import org.json.JSONArray
import org.json.JSONObject

/** DataStore string encoding for the shell's saved state. Bad input decodes to empty, never throws. */
object ShellCodec {

    fun encodeOrder(ids: List<String>): String = JSONArray(ids).toString()

    fun decodeOrder(text: String?): List<String> = runCatching {
        val array = JSONArray(text ?: return emptyList())
        (0 until array.length()).mapNotNull { array.optString(it).takeIf { id -> id.isNotEmpty() } }
    }.getOrDefault(emptyList())

    fun encodeApps(apps: List<OpenApp>): String = JSONArray().also { array ->
        apps.forEach { app ->
            array.put(
                JSONObject()
                    .put("p", app.packageName)
                    .put("s", app.userSerial)
                    .put("l", app.label)
                    .put("t", app.lastUsed)
                    .apply {
                        app.className?.let { put("c", it) }
                        app.taskId?.let { put("k", it) }
                    },
            )
        }
    }.toString()

    fun decodeApps(text: String?): List<OpenApp> = runCatching {
        val array = JSONArray(text ?: return emptyList())
        (0 until array.length()).mapNotNull { index ->
            val o = array.optJSONObject(index) ?: return@mapNotNull null
            val pkg = o.optString("p")
            if (pkg.isEmpty()) return@mapNotNull null
            OpenApp(
                packageName = pkg,
                className = o.optString("c").takeIf { it.isNotEmpty() },
                userSerial = o.optLong("s", 0L),
                label = o.optString("l").ifEmpty { pkg },
                taskId = if (o.has("k")) o.optInt("k") else null,
                lastUsed = o.optLong("t", 0L),
            )
        }
    }.getOrDefault(emptyList())
}
