package io.github.ghostedlol.ultilauncher.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.notifications.LauncherNotificationListener
import io.github.ghostedlol.ultilauncher.notifications.NotificationStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

/** One queue entry the player app publishes (not every app does). */
data class QueueEntry(val id: Long, val title: String, val subtitle: String)

/** An app-specific button (shuffle, repeat, like…) the player app publishes as a custom action. */
data class PlayerAction(val id: String, val label: String)

data class NowPlaying(
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val isPlaying: Boolean,
    val packageName: String,
    /** Track length in ms, or 0 when the app doesn't say. */
    val durationMs: Long = 0L,
    /** Position at [positionAt] (SystemClock.elapsedRealtime), in ms. */
    val positionMs: Long = 0L,
    val positionAt: Long = 0L,
    val speed: Float = 1f,
    val canSeek: Boolean = false,
    val queue: List<QueueEntry> = emptyList(),
    val actions: List<PlayerAction> = emptyList(),
) {
    /** Where playback is now, extrapolated from the last update. */
    fun positionNow(now: Long = android.os.SystemClock.elapsedRealtime()): Long {
        val moved = if (isPlaying) ((now - positionAt) * speed).toLong() else 0L
        val total = positionMs + moved
        return if (durationMs > 0) total.coerceIn(0L, durationMs) else total.coerceAtLeast(0L)
    }
}

/** The most recent media session (needs notification access). */
@Singleton
class MediaRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    @Volatile private var controller: MediaController? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val nowPlaying: Flow<NowPlaying?> = NotificationStore.connected.flatMapLatest { connected ->
        if (!connected) flowOf(null) else sessionFlow()
    }

    private fun sessionFlow(): Flow<NowPlaying?> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        var current: MediaController? = null
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) { trySend(current?.toNowPlaying()) }
            override fun onMetadataChanged(metadata: MediaMetadata?) { trySend(current?.toNowPlaying()) }
            override fun onSessionDestroyed() { trySend(null) }
        }
        fun select(list: List<MediaController>?) {
            current?.unregisterCallback(callback)
            // Prefer whatever is playing; otherwise the most recent session.
            current = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list?.firstOrNull()
            current?.registerCallback(callback, handler)
            controller = current
            trySend(current?.toNowPlaying())
        }
        val component = LauncherNotificationListener.component(context)
        val listener = MediaSessionManager.OnActiveSessionsChangedListener { select(it) }
        try {
            sessions.addOnActiveSessionsChangedListener(listener, component, handler)
            select(sessions.getActiveSessions(component))
        } catch (_: SecurityException) {
            trySend(null)
        }
        awaitClose {
            runCatching { sessions.removeOnActiveSessionsChangedListener(listener) }
            current?.unregisterCallback(callback)
            controller = null
        }
    }.conflate()

    fun playPause() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() = controller?.transportControls?.skipToNext()

    fun previous() = controller?.transportControls?.skipToPrevious()

    /** Jumps to [positionMs] when the app allows seeking. */
    fun seekTo(positionMs: Long) {
        controller?.transportControls?.seekTo(positionMs)
    }

    /** Runs an app-specific action (see [NowPlaying.actions]). */
    fun customAction(id: String) {
        controller?.transportControls?.sendCustomAction(id, null)
    }

    /** Jumps to an entry of the app's queue. */
    fun skipToQueueItem(id: Long) {
        controller?.transportControls?.skipToQueueItem(id)
    }

    fun open() {
        controller?.sessionActivity?.let { runCatching { it.send() } }
    }

    private fun MediaController.toNowPlaying(): NowPlaying? {
        val meta = metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE) ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty()
        val art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val state = playbackState
        val actions = state?.customActions.orEmpty().map { PlayerAction(it.action, it.name.toString()) }
        val queue = queue.orEmpty().take(30).map { item ->
            QueueEntry(item.queueId, item.description.title?.toString().orEmpty(), item.description.subtitle?.toString().orEmpty())
        }
        val canSeek = state != null && (state.actions and PlaybackState.ACTION_SEEK_TO) != 0L
        return NowPlaying(
            title = title,
            artist = artist,
            art = art,
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            packageName = packageName,
            durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
            positionMs = state?.position?.coerceAtLeast(0L) ?: 0L,
            positionAt = state?.lastPositionUpdateTime ?: 0L,
            speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            canSeek = canSeek,
            queue = queue,
            actions = actions,
        )
    }
}
