package com.aibokey.keyboard.screen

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
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import com.aibokey.keyboard.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Result of one capture session, delivered in-process. The bitmap is never written to disk. */
sealed interface CaptureOutcome {
    val session: Long

    class Captured(override val session: Long, val bitmap: Bitmap, val statusBarPx: Int) : CaptureOutcome
    data class Failed(override val session: Long, val reason: Reason) : CaptureOutcome

    enum class Reason { NO_PERMISSION, NO_FRAME, ERROR }
}

object ScreenCaptureBus {
    private val _outcome = MutableStateFlow<CaptureOutcome?>(null)
    val outcome: StateFlow<CaptureOutcome?> = _outcome.asStateFlow()

    internal fun publish(outcome: CaptureOutcome) { _outcome.value = outcome }

    /** Drops a delivered outcome so its bitmap can be garbage-collected and is never shown twice. */
    fun consume(session: Long) {
        if (_outcome.value?.session == session) _outcome.value = null
    }
}

/**
 * Foreground service required by Android 10+ to hold a MediaProjection. It captures exactly one frame and stops
 * itself, so the capture indicator disappears within about a second. Nothing is recorded continuously.
 */
class ScreenCaptureService : Service() {

    private var thread: HandlerThread? = null
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var session = 0L
    @Volatile private var finished = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        session = intent?.getLongExtra(EXTRA_SESSION, 0L) ?: 0L
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_RESULT_DATA, Intent::class.java) }

        // Must be in the foreground with type mediaProjection before obtaining the projection (Android 14+).
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0,
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "startForeground failed: ${e.javaClass.simpleName}")
            finish(CaptureOutcome.Failed(session, CaptureOutcome.Reason.NO_PERMISSION))
            return START_NOT_STICKY
        }
        if (resultCode != Activity.RESULT_OK || data == null) {
            finish(CaptureOutcome.Failed(session, CaptureOutcome.Reason.NO_PERMISSION))
            return START_NOT_STICKY
        }
        try {
            startCapture(resultCode, data)
        } catch (e: Exception) {
            Log.w(TAG, "capture failed: ${e.javaClass.simpleName}")
            finish(CaptureOutcome.Failed(session, CaptureOutcome.Reason.ERROR))
        }
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val mp = manager.getMediaProjection(resultCode, data)
            ?: return finish(CaptureOutcome.Failed(session, CaptureOutcome.Reason.NO_PERMISSION))
        projection = mp
        val handlerThread = HandlerThread("aibokey-capture").also { it.start(); thread = it }
        val handler = Handler(handlerThread.looper)

        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                handler.post { finish(CaptureOutcome.Failed(session, CaptureOutcome.Reason.NO_FRAME)) }
            }
        }, handler)

        val (width, height) = screenSize()
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).also { reader = it }
        virtualDisplay = mp.createVirtualDisplay(
            "aibokey-capture", width, height, resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.surface, null, handler,
        )

        // Give the consent dialog time to animate away, then take the newest frame.
        val startedAt = SystemClock.uptimeMillis()
        val poll = object : Runnable {
            override fun run() {
                if (finished) return
                val elapsed = SystemClock.uptimeMillis() - startedAt
                val image = if (elapsed >= SETTLE_MS) imageReader.acquireLatestImage() else null
                if (image != null) {
                    val bitmap = try {
                        image.toBitmap(width, height)
                    } finally {
                        image.close()
                    }
                    finish(CaptureOutcome.Captured(session, bitmap, statusBarHeight()))
                } else if (elapsed > FRAME_TIMEOUT_MS) {
                    finish(CaptureOutcome.Failed(session, CaptureOutcome.Reason.NO_FRAME))
                } else {
                    handler.postDelayed(this, POLL_MS)
                }
            }
        }
        handler.postDelayed(poll, SETTLE_MS)
    }

    private fun android.media.Image.toBitmap(width: Int, height: Int): Bitmap {
        val plane = planes[0]
        val rowPadding = plane.rowStride - plane.pixelStride * width
        val padded = Bitmap.createBitmap(width + rowPadding / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(plane.buffer)
        if (padded.width == width) return padded
        return Bitmap.createBitmap(padded, 0, 0, width, height).also { padded.recycle() }
    }

    @Synchronized
    private fun finish(outcome: CaptureOutcome) {
        if (finished) {
            if (outcome is CaptureOutcome.Captured) outcome.bitmap.recycle()
            return
        }
        finished = true
        release()
        ScreenCaptureBus.publish(outcome)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun release() {
        virtualDisplay?.release()
        virtualDisplay = null
        reader?.close()
        reader = null
        projection?.stop()
        projection = null
        thread?.quitSafely()
        thread = null
    }

    override fun onDestroy() {
        if (!finished) finish(CaptureOutcome.Failed(session, CaptureOutcome.Reason.ERROR))
        super.onDestroy()
    }

    private fun screenSize(): Pair<Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }

    private fun statusBarHeight(): Int {
        @Suppress("DiscouragedApi", "InternalInsetResource")
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else (24 * resources.displayMetrics.density).toInt()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.screen_channel_name), NotificationManager.IMPORTANCE_LOW),
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_translate)
            .setContentTitle(getString(R.string.screen_capturing))
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val TAG = "AIbokeyCapture"
        private const val CHANNEL_ID = "screen_capture"
        private const val NOTIFICATION_ID = 41
        private const val SETTLE_MS = 350L
        private const val POLL_MS = 50L
        private const val FRAME_TIMEOUT_MS = 3000L
        private const val EXTRA_SESSION = "session"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"

        fun start(context: Context, session: Long, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java)
                .putExtra(EXTRA_SESSION, session)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }
    }
}
