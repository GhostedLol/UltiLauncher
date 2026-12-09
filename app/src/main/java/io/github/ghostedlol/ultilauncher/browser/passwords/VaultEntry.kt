package io.github.ghostedlol.ultilauncher.browser.passwords

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One saved login. [url] is a web URL, or `androidapp://<package>` for a native app. */
data class VaultEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val url: String,
    val username: String,
    val password: String,
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val origin: String get() = OriginMatcher.origin(url) ?: url.lowercase()

    /** Never print secrets, even by accident in a log line. */
    override fun toString(): String = "VaultEntry(id=$id, origin=$origin)"

    /** Title shown in lists: the saved name, else the host. */
    val title: String
        get() = name.ifBlank {
            OriginMatcher.host(url) ?: url.removePrefix("androidapp://")
        }
}

/** Plain JSON for the encrypted vault file. */
object VaultCodec {
    fun encode(entries: List<VaultEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id).put("name", e.name).put("url", e.url)
                    .put("username", e.username).put("password", e.password).put("note", e.note)
                    .put("created", e.createdAt).put("updated", e.updatedAt),
            )
        }
        return JSONObject().put("v", 1).put("entries", arr).toString()
    }

    fun decode(json: String): List<VaultEntry> {
        val arr = JSONObject(json).optJSONArray("entries") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            VaultEntry(
                id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
                name = o.optString("name"),
                url = o.optString("url"),
                username = o.optString("username"),
                password = o.optString("password"),
                note = o.optString("note"),
                createdAt = o.optLong("created"),
                updatedAt = o.optLong("updated"),
            )
        }
    }

    /** URLs only (no usernames, no passwords) for the match index readable without biometrics. */
    fun encodeOrigins(entries: List<VaultEntry>): String =
        JSONArray(entries.map { it.url }.distinct()).toString()

    fun decodeOrigins(json: String): List<String> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { arr.getString(it) }
    }
}
