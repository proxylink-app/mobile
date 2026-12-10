package dev.proxylink

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import dev.proxylink.core.Link
import dev.proxylink.core.Notifier
import dev.proxylink.core.ScreenShare
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

// holds the screen capture of ScreenShare. it is a foreground service of the type mediaProjection (Android requires it, and the notification with
// the stop button tells the user that the screen is being shared). frames: the newest only (acquireLatestImage), at most the chosen fps, a frame is
// dropped when too much still waits to be sent, so nothing piles up. JPEG, the longest side at most 1280 px, only in memory
class ScreenShareService : Service() {
    companion object {
        @Volatile var instance: ScreenShareService? = null
        const val ACTION_STOP = "dev.proxylink.SCREEN_STOP"
        private const val CH = "screen"
        private const val ID = 7
        private const val MAX_EDGE = 1280
        private const val QUALITY = 60
        private const val MAX_FRAME = 900_000        // bytes of the JPEG, the pc refuses more
        private const val MAX_QUEUE = 262_144L       // bytes that may wait in the socket; above it the frame is dropped
    }

    private var projection: MediaProjection? = null
    private var callback: MediaProjection.Callback? = null
    private var thread: HandlerThread? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    @Volatile private var w = 0
    @Volatile private var h = 0
    private var fps = 30
    private var dpi = 320
    @Volatile private var lastSent = 0L
    @Volatile private var capturing = false
    private var sidBytes = ByteArray(0)
    private lateinit var main: Handler

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        main = Handler(mainLooper)
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CH, getString(R.string.ch_screen), NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { ScreenShare.stop(); return START_NOT_STICKY }
        startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        instance = this
        val data = intent?.getParcelableExtra("data", Intent::class.java)
        val code = intent?.getIntExtra("code", 0) ?: 0
        // started although no session is waiting (the user cancelled in the meantime): end at once
        if (ScreenShare.stage != ScreenShare.Stage.ASKING || data == null) { shutdown(); return START_NOT_STICKY }
        val p = try { getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data) } catch (_: Exception) { null }
        if (p == null) { ScreenShare.finish(R.string.screen_err_projection, tell = false); return START_NOT_STICKY }
        // Android 14 wants the callback before the virtual display; the system can also end the projection by itself (status bar chip)
        val cb = object : MediaProjection.Callback() {
            override fun onStop() { main.post { ScreenShare.finish(R.string.screen_err_system_stop, tell = true) } }
        }
        p.registerCallback(cb, main)
        projection = p; callback = cb
        val m = windowManagerBounds()
        val fit = fitSize(m.first, m.second)
        w = fit.first
        h = fit.second
        dpi = resources.displayMetrics.densityDpi
        fps = Link.prefs.screenFps
        ScreenShare.request(w, h, fps)
        return START_NOT_STICKY
    }

    // the frame size for a screen of this size: the longest side at most 1280 px, both sides even
    private fun fitSize(bw: Int, bh: Int): Pair<Int, Int> {
        val scale = min(1f, MAX_EDGE.toFloat() / max(bw, bh))
        return max(16, (bw * scale).toInt() / 2 * 2) to max(16, (bh * scale).toInt() / 2 * 2)
    }

    // the phone was rotated (portrait <-> landscape): the capture follows with a new size, so the picture on the pc is never stretched or cut. the pc
    // takes frames of any size within the limit and fits them into its window
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!capturing) return
        val m = windowManagerBounds()
        val fit = fitSize(m.first, m.second)
        if (fit.first == w && fit.second == h) return
        val t = thread ?: return
        val old = reader
        val r = ImageReader.newInstance(fit.first, fit.second, PixelFormat.RGBA_8888, 2)
        r.setOnImageAvailableListener({ onFrame(it) }, Handler(t.looper))
        reader = r
        w = fit.first; h = fit.second
        try { display?.resize(w, h, dpi); display?.surface = r.surface } catch (_: Exception) {}
        old?.setOnImageAvailableListener(null, null)
        try { old?.close() } catch (_: Exception) {}
    }

    private fun windowManagerBounds(): Pair<Int, Int> {
        val b = getSystemService(android.view.WindowManager::class.java).currentWindowMetrics.bounds
        return b.width() to b.height()
    }

    // the pc accepted: the capture starts
    fun beginCapture() {
        val p = projection ?: return
        val id = ScreenShare.sid ?: return
        sidBytes = id.toByteArray(Charsets.US_ASCII)
        val t = HandlerThread("proxylink-screen").also { it.start() }
        thread = t
        val handler = Handler(t.looper)
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        reader = r
        capturing = true
        r.setOnImageAvailableListener({ onFrame(it) }, handler)
        display = p.createVirtualDisplay("proxylink-screen", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler)
    }

    private fun onFrame(r: ImageReader) {
        val img = try { r.acquireLatestImage() } catch (_: Exception) { null } ?: return   // always the newest image, older ones are dropped
        try {
            if (!capturing) return
            val now = SystemClock.elapsedRealtime()
            if (now - lastSent < 1000L / fps - 2) return                 // not more than the chosen fps
            if (Link.queuedBytes() > MAX_QUEUE) return                   // the network is behind: this frame is dropped, the next one is the newest
            // the size is that of this very image: it may differ from w and h for a moment after a rotation
            val iw = img.width
            val ih = img.height
            val plane = img.planes[0]
            val rowPad = plane.rowStride - plane.pixelStride * iw
            val full = Bitmap.createBitmap(iw + rowPad / plane.pixelStride, ih, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(plane.buffer)
            val bmp = if (full.width != iw) Bitmap.createBitmap(full, 0, 0, iw, ih).also { full.recycle() } else full
            val out = ByteArrayOutputStream(96 * 1024)
            out.write(sidBytes)
            bmp.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            bmp.recycle()
            val frame = out.toByteArray()
            if (frame.size - sidBytes.size > MAX_FRAME) return
            if (Link.sendFrame(frame)) lastSent = now
            else { capturing = false; main.post { ScreenShare.finish(R.string.screen_err_link, tell = false) } }
        } finally {
            img.close()
        }
    }

    // ends the capture and the service. safe to call more than once
    fun shutdown() {
        capturing = false
        reader?.setOnImageAvailableListener(null, null)
        try { display?.release() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        projection?.let { p -> callback?.let { c -> try { p.unregisterCallback(c) } catch (_: Exception) {} }; try { p.stop() } catch (_: Exception) {} }
        thread?.quitSafely()
        display = null; reader = null; projection = null; callback = null; thread = null
        instance = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (ScreenShare.stage != ScreenShare.Stage.IDLE) ScreenShare.finish(R.string.screen_err_system_stop, tell = true)
        super.onDestroy()
    }

    private fun notification(): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, ScreenShareService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(getString(R.string.screen_notif_title))
            .setContentText(getString(R.string.screen_notif_text, Link.pcName))
            .setOngoing(true)
            .setContentIntent(Notifier.openApp(this))
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), getString(R.string.screen_stop), stop).build())
            .build()
    }
}
