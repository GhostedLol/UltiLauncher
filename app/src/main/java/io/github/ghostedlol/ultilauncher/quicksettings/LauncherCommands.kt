package io.github.ghostedlol.ultilauncher.quicksettings

import android.content.Context
import android.content.Intent
import io.github.ghostedlol.ultilauncher.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Things other parts of the system (Quick Settings tiles, the screenshot flow) ask the launcher to do. */
sealed interface LauncherCommand {
    /** Open the notifications view. */
    data object OpenNotifications : LauncherCommand

    data object OpenOptions : LauncherCommand
}

/**
 * Hand-off from intents (MainActivity) to the home screen. The command waits here until
 * HomeScreen collects it, so it survives a cold start.
 */
object LauncherCommands {
    const val ACTION = "io.github.ghostedlol.ultilauncher.action.COMMAND"
    private const val EXTRA_KIND = "kind"

    private val _pending = MutableStateFlow<LauncherCommand?>(null)
    val pending: StateFlow<LauncherCommand?> = _pending.asStateFlow()

    fun post(command: LauncherCommand) {
        _pending.value = command
    }

    /** Marks [command] handled (only clears it if it is still the pending one). */
    fun consume(command: LauncherCommand) {
        _pending.compareAndSet(command, null)
    }

    fun intent(context: Context, command: LauncherCommand): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_KIND, kindOf(command))

    /** Reads a command from an intent that [intent] built; null for any other intent. */
    fun fromIntent(intent: Intent?): LauncherCommand? {
        if (intent?.action != ACTION) return null
        return when (intent.getStringExtra(EXTRA_KIND)) {
            "notifications" -> LauncherCommand.OpenNotifications
            "options" -> LauncherCommand.OpenOptions
            else -> null
        }
    }

    private fun kindOf(c: LauncherCommand) = when (c) {
        LauncherCommand.OpenNotifications -> "notifications"
        LauncherCommand.OpenOptions -> "options"
    }
}
