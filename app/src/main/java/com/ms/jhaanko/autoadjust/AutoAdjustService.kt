package com.ms.jhaanko.autoadjust

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import com.ms.jhaanko.JhaankoApp
import com.ms.jhaanko.R
import com.ms.jhaanko.SERVICE_CHANNEL_ID
import com.ms.jhaanko.data.IconPosition
import com.ms.jhaanko.ensureServiceChannel
import com.ms.jhaanko.overlay.ScreenGeometry
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lives for about a second: looks at the status bar once, works out where the battery icon is,
 * and stops. Only the status bar strip is ever copied, it stays in memory and is never saved.
 */
class AutoAdjustService : Service() {

    private class Strip(val pixels: IntArray, val width: Int, val height: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as JhaankoApp
    private val captureThread = HandlerThread("status-bar-capture")

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null

    @Volatile
    private var latestStrip: Strip? = null

    override fun onCreate() {
        super.onCreate()
        captureThread.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val consent = intent?.consentData()
        if (consent == null || projection != null) return START_NOT_STICKY
        try {
            enterForeground()
            val geometry = ScreenGeometry(this)
            startCapture(intent.getIntExtra(EXTRA_RESULT_CODE, 0), consent, geometry)
            scope.launch { finish(findIcon(geometry)?.let(geometry::toPosition)) }
        } catch (e: SecurityException) {
            fail(e)
        } catch (e: IllegalStateException) {
            fail(e)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        // Nothing may be left waiting if the system ends the service early.
        app.autoAdjust.compareAndSet(AutoAdjustState.RUNNING, AutoAdjustState.FAILED)
        virtualDisplay?.release()
        projection?.stop()
        // Closed on its own thread, so never in the middle of a copy.
        val closing = reader
        Handler(captureThread.looper).post { closing?.close() }
        captureThread.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startCapture(resultCode: Int, consent: Intent, geometry: ScreenGeometry) {
        val size = geometry.screenSize()
        val stripHeight = geometry.statusBarHeight().coerceIn(1, size.y)
        val handler = Handler(captureThread.looper)

        val session = getSystemService(MediaProjectionManager::class.java).getMediaProjection(resultCode, consent)
            ?: throw IllegalStateException("No projection for this consent")
        projection = session
        session.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() = stopSelf()
            },
            Handler(mainLooper),
        )

        val images = ImageReader.newInstance(size.x, size.y, PixelFormat.RGBA_8888, 2)
        reader = images
        images.setOnImageAvailableListener(
            { source -> source.acquireLatestImage()?.use { latestStrip = it.copyTop(stripHeight) } },
            handler,
        )
        virtualDisplay = session.createVirtualDisplay(
            "status-bar-capture",
            size.x,
            size.y,
            resources.configuration.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            images.surface,
            null,
            handler,
        )
    }

    /** Waits until two looks in a row agree, so a closing dialog or a moving icon is not measured. */
    private suspend fun findIcon(geometry: ScreenGeometry): IconBounds? = withTimeoutOrNull(TIMEOUT) {
        delay(SETTLE_TIME)
        var previous: IconBounds? = null
        var result: IconBounds? = null
        while (result == null) {
            val strip = latestStrip
            val found = strip?.let {
                withContext(Dispatchers.Default) {
                    BatteryIconFinder.find(it.pixels, it.width, it.height, geometry.density)
                }
            }
            if (found != null && found == previous) result = found else delay(CHECK_INTERVAL)
            previous = found
        }
        result
    }

    private fun finish(position: IconPosition?) {
        // The user may have pressed back in the meantime; then the result is not wanted any more.
        val outcome = if (position != null) AutoAdjustState.DONE else AutoAdjustState.FAILED
        if (app.autoAdjust.value == AutoAdjustState.RUNNING) {
            if (position != null) app.settings.update { it.copy(position = position) }
            app.autoAdjust.value = outcome
        }
        stopSelf()
    }

    private fun fail(cause: Exception) {
        Log.w(TAG, "Could not capture the status bar", cause)
        finish(null)
    }

    private fun enterForeground() {
        ensureServiceChannel()
        val notification = Notification.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.auto_adjust_running))
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun Image.copyTop(rows: Int): Strip {
        val plane = planes[0]
        val buffer = plane.buffer
        val pixels = IntArray(width * rows)
        for (y in 0 until rows) {
            var offset = y * plane.rowStride
            for (x in 0 until width) {
                val r = buffer.get(offset).toInt() and 255
                val g = buffer.get(offset + 1).toInt() and 255
                val b = buffer.get(offset + 2).toInt() and 255
                pixels[y * width + x] = (255 shl 24) or (r shl 16) or (g shl 8) or b
                offset += plane.pixelStride
            }
        }
        return Strip(pixels, width, rows)
    }

    private fun Intent.consentData(): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(EXTRA_CONSENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(EXTRA_CONSENT)
        }

    companion object {
        private const val TAG = "AutoAdjustService"
        private const val NOTIFICATION_ID = 2
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_CONSENT = "consent"
        private val SETTLE_TIME = 800.milliseconds
        private val CHECK_INTERVAL = 200.milliseconds
        private val TIMEOUT = 5.seconds

        fun start(context: Context, resultCode: Int, consent: Intent) {
            context.startForegroundService(
                Intent(context, AutoAdjustService::class.java)
                    .putExtra(EXTRA_RESULT_CODE, resultCode)
                    .putExtra(EXTRA_CONSENT, consent),
            )
        }
    }
}
