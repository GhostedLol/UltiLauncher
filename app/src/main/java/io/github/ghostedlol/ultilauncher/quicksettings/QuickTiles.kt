package io.github.ghostedlol.ultilauncher.quicksettings

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.ghostedlol.ultilauncher.capture.ScreenCapture

/** Quick Settings tiles in the system shade. Each one only opens the launcher; nothing runs in the background. */
@SuppressLint("StartActivityAndCollapseDeprecated")
abstract class LauncherTileService : TileService() {

    /** The activity intent this tile opens. */
    protected abstract fun target(): Intent

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        val intent = target().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (isLocked) unlockAndRun { open(intent) } else open(intent)
    }

    private fun open(intent: Intent) {
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this, javaClass.name.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/** "Ask Claude": opens the launcher on the Claude chat composer. */
class AskClaudeTileService : LauncherTileService() {
    override fun target(): Intent = LauncherCommands.intent(this, LauncherCommand.AskClaude)
}

/** "Screenshot to Claude": asks for screen capture permission (each session), grabs one frame, attaches it to a new chat. */
class ScreenshotClaudeTileService : LauncherTileService() {
    override fun target(): Intent = ScreenCapture.intent(this)
}

/** "Launcher options": opens the launcher's options screen. */
class LauncherOptionsTileService : LauncherTileService() {
    override fun target(): Intent = LauncherCommands.intent(this, LauncherCommand.OpenOptions)
}
