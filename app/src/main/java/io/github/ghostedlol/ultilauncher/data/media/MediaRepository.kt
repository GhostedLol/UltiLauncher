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

data class NowPlaying(
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val isPlaying: Boolean,
    val packageName: String,
)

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

    fun open() {
        controller?.sessionActivity?.let { runCatching { it.send() } }
    }

    private fun MediaController.toNowPlaying(): NowPlaying? {
        val meta = metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE) ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty()
        val art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        return NowPlaying(title, artist, art, playbackState?.state == PlaybackState.STATE_PLAYING, packageName)
    }
}
