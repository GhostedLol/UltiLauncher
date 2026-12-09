package io.github.ghostedlol.ultilauncher.shell.shizuku

/**
 * One real Android task as Shizuku's shell process sees it. Crosses the AIDL boundary as a
 * tab-separated line so the interface needs no Parcelable.
 */
data class ShellTask(
    val taskId: Int,
    val packageName: String,
    val className: String?,
    val lastActive: Long,
    val running: Boolean,
) {
    fun encode(): String = listOf(taskId, packageName, className.orEmpty(), lastActive, running).joinToString("\t")

    companion object {
        /** Null for a malformed line (never throws: the other side may be another app version). */
        fun decode(line: String): ShellTask? {
            val parts = line.split('\t')
            if (parts.size < 5) return null
            val id = parts[0].toIntOrNull() ?: return null
            val pkg = parts[1].takeIf { it.isNotBlank() } ?: return null
            return ShellTask(
                taskId = id,
                packageName = pkg,
                className = parts[2].takeIf { it.isNotBlank() },
                lastActive = parts[3].toLongOrNull() ?: 0L,
                running = parts[4].toBooleanStrictOrNull() ?: true,
            )
        }
    }
}
