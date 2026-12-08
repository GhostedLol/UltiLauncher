package io.github.ghostedlol.ultilauncher.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import io.github.ghostedlol.ultilauncher.MainActivity
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommand
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommands
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Entry points for "Screenshot to Claude" and "Ask Claude about this screen".
 *
 * Android does not let an app silently capture other apps. This uses MediaProjection:
 * the system asks for consent each time, one frame is captured, and the projection is released.
 */
object ScreenCapture {
    /** Longest edge of the saved image; keeps the file well under Claude's 5 MB image limit. */
    const val MAX_EDGE = 1600

    private val _results = MutableSharedFlow<Result<Uri>>(extraBufferCapacity = 1)

    /** Emits once per capture: the saved image, or why it failed. */
    internal val results: SharedFlow<Result<Uri>> = _results.asSharedFlow()

    internal fun emit(result: Result<Uri>) {
        _results.tryEmit(result)
    }

    /** Intent that starts the consent and capture flow. Use from a tile, or `context.startActivity(...)`. */
    fun intent(context: Context): Intent =
        Intent(context, ScreenCaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Starts the flow from inside the launcher ("Ask Claude about this screen"). */
    fun start(context: Context) = context.startActivity(intent(context))

    internal fun scaledSize(width: Int, height: Int): Pair<Int, Int> {
        val longest = maxOf(width, height)
        if (longest <= MAX_EDGE) return width to height
        val f = MAX_EDGE.toFloat() / longest
        return (width * f).toInt().coerceAtLeast(1) to (height * f).toInt().coerceAtLeast(1)
    }

    internal fun dir(context: Context) = File(context.filesDir, "captures")
}

/**
 * Transparent activity that shows the system capture consent, waits for the service to save a frame,
 * then opens the launcher with the image attached to a new Claude chat.
 */
class ScreenCaptureActivity : ComponentActivity() {
    private var started = false

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            started = true
            startForegroundService(
                Intent(this, ScreenCaptureService::class.java)
                    .putExtra(ScreenCaptureService.EXTRA_CODE, result.resultCode)
                    .putExtra(ScreenCaptureService.EXTRA_DATA, data),
            )
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            ScreenCapture.results.collect { result ->
                result.onSuccess { uri ->
                    LauncherCommands.post(LauncherCommand.AskAboutScreen(uri))
                    startActivity(
                        Intent(this@ScreenCaptureActivity, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    )
                }.onFailure {
                    Toast.makeText(this@ScreenCaptureActivity, it.message ?: "Couldn't capture the screen.", Toast.LENGTH_LONG).show()
                }
                finish()
            }
        }
        if (savedInstanceState == null) {
            val manager = getSystemService(MediaProjectionManager::class.java)
            consent.launch(manager.createScreenCaptureIntent())
        }
    }
}

/** Foreground service (type mediaProjection, required from Android 14) that grabs one frame and stops. */
class ScreenCaptureService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var projection: MediaProjection? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }
        if (data == null || code != Activity.RESULT_OK) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        scope.launch {
            val result = runCatching { capture(code, data) }
            ScreenCapture.emit(result)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        projection?.stop()
        projection = null
        scope.cancel()
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Screen capture", NotificationManager.IMPORTANCE_LOW))
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Capturing the screen for Claude")
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private suspend fun capture(code: Int, data: Intent): Uri {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val mp = manager.getMediaProjection(code, data) ?: error("Screen capture was not allowed.")
        projection = mp
        // Android 14+ requires a callback before a virtual display is created.
        val main = Handler(Looper.getMainLooper())
        mp.registerCallback(object : MediaProjection.Callback() {}, main)

        // Let the consent dialog finish disappearing so it is not in the frame.
        delay(450)

        val bounds = getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
        val (w, h) = ScreenCapture.scaledSize(bounds.width(), bounds.height())
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        val display = mp.createVirtualDisplay(
            "ultilauncher-capture", w, h, resources.configuration.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, main,
        )
        try {
            val bitmap = withTimeoutOrNull(5_000) {
                suspendCancellableCoroutine<Bitmap?> { cont ->
                    reader.setOnImageAvailableListener({ r ->
                        val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                        val bmp = image.use {
                            val plane = it.planes[0]
                            val rowPixels = plane.rowStride / plane.pixelStride
                            val full = Bitmap.createBitmap(rowPixels, h, Bitmap.Config.ARGB_8888)
                            full.copyPixelsFromBuffer(plane.buffer)
                            if (rowPixels == w) full else Bitmap.createBitmap(full, 0, 0, w, h).also { full.recycle() }
                        }
                        r.setOnImageAvailableListener(null, null)
                        if (cont.isActive) cont.resume(bmp)
                    }, main)
                }
            } ?: error("Couldn't capture the screen (no frame received).")
            return withContext(Dispatchers.IO) { save(bitmap) }
        } finally {
            display?.release()
            reader.close()
            mp.stop()
            projection = null
        }
    }

    private fun save(bitmap: Bitmap): Uri {
        val dir = ScreenCapture.dir(this).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "screen-${System.currentTimeMillis()}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        bitmap.recycle()
        return Uri.fromFile(file)
    }

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        private const val CHANNEL = "screen_capture"
        private const val NOTIFICATION_ID = 9001
    }
}
