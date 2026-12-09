package io.github.ghostedlol.ultilauncher.data.people

import io.github.ghostedlol.ultilauncher.notifications.NotificationItem

/** A person you're talking to, with their latest message (from notifications; nothing is stored). */
data class Person(val name: String, val packageName: String, val latest: NotificationItem, val count: Int)

object People {
    /**
     * Groups message notifications by sender name, newest first. Group summaries such as
     * "3 new messages" or a bare app name are skipped.
     */
    fun from(notifications: List<NotificationItem>, limit: Int = 12): List<Person> =
        notifications
            .filter { it.isMessage && it.title.isNotBlank() && !looksLikeSummary(it) }
            .groupBy { it.title.trim().lowercase() }
            .map { (_, items) ->
                val latest = items.maxBy { it.postTime }
                Person(latest.title.trim(), latest.packageName, latest, items.size)
            }
            .sortedByDescending { it.latest.postTime }
            .take(limit)

    private val summary = Regex("^\\d+ (new )?(messages?|chats?|notifications?)", RegexOption.IGNORE_CASE)

    private fun looksLikeSummary(item: NotificationItem) =
        summary.containsMatchIn(item.title) || summary.containsMatchIn(item.text) && item.text.length < 30

    fun initials(name: String): String =
        name.split(' ', '-', '_').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
}
