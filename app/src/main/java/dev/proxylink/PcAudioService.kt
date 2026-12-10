package dev.proxylink

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.IBinder
import dev.proxylink.core.Link
import dev.proxylink.core.Notifier
import dev.proxylink.core.PcAudio
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

// plays the sound of the pc (raw PCM 48 kHz stereo 16 bit) with a low latency AudioTrack, in a foreground service of the type mediaPlayback.
// the latency stays small by design: a short prebuffer (3 frames, about 64 ms), and when frames pile up (more than 10, about 210 ms) the oldest are
// dropped. the sound follows the system routing, so it goes to the headphones of this phone when they are connected. it stops by itself when the
// headphones are unplugged (so it never jumps to the speaker), when another app takes the audio focus for good, and with the connection
class PcAudioService : Service() {
    companion object {
        @Volatile var instance: PcAudioService? = null
        const val ACTION_STOP = "dev.proxylink.AUDIO_STOP"
        private const val CH = "pcaudio"
        private const val ID = 9
        private const val RATE = 48000
        private const val MAX_FRAMES = 10
        private const val PREBUFFER = 3
    }

    private val queue = ArrayBlockingQueue<ByteArray>(64)
    @Volatile private var running = false
    private var track: AudioTrack? = null
    private var worker: Thread? = null
    private var focus: AudioFocusRequest? = null
    private var noisy: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CH, getString(R.string.ch_pcaudio), NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { PcAudio.stop(); return START_NOT_STICKY }
        startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        instance = this
        // started although no session is waiting (cancelled in the meantime): end at once
        if (PcAudio.stage != PcAudio.Stage.STARTING) { shutdown(); return START_NOT_STICKY }
        PcAudio.request()
        return START_NOT_STICKY
    }

    // called on the network thread for every frame of the session: the newest frames win, the queue never grows
    fun push(pcm: ByteArray) {
        if (!running) return
        while (queue.size >= MAX_FRAMES) queue.poll()
        queue.offer(pcm)
    }

    // the pc accepted: the audio focus, the track and the playing thread
    fun beginPlayback() {
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val am = getSystemService(AudioManager::class.java)
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> PcAudio.stop()
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { queue.clear(); track?.pause() }
                AudioManager.AUDIOFOCUS_GAIN -> { queue.clear(); track?.play() }
            }
        }.build()
        if (am.requestAudioFocus(req) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { PcAudio.finish(dev.proxylink.R.string.audio_err_focus, tell = true); return }
        focus = req
        val fmt = AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val t = try {
            AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(fmt)
                .setBufferSizeInBytes(maxOf(min, 3 * 4096))
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (_: Exception) { null }
        if (t == null || t.state != AudioTrack.STATE_INITIALIZED) { PcAudio.finish(dev.proxylink.R.string.audio_err_output, tell = true); return }
        track = t
        // the headphones were unplugged: the sound must not jump to the speaker, so it ends
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { PcAudio.finish(dev.proxylink.R.string.audio_err_unplugged, tell = true) }
        }
        registerReceiver(r, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        noisy = r
        running = true
        worker = Thread({ play(t) }, "proxylink-pcaudio").also { it.priority = Thread.MAX_PRIORITY; it.start() }
    }

    private fun play(t: AudioTrack) {
        try {
            // a short prebuffer so that the first frames do not underrun; then play and write whatever arrives
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(400)
            while (running && queue.size < PREBUFFER && System.nanoTime() < deadline) Thread.sleep(5)
            if (!running) return
            t.play()
            while (running) {
                val f = queue.poll(100, TimeUnit.MILLISECONDS) ?: continue
                val n = t.write(f, 0, f.size)
                if (n < 0) { android.os.Handler(mainLooper).post { PcAudio.finish(dev.proxylink.R.string.audio_err_output, tell = true) }; return }
            }
        } catch (_: InterruptedException) {
        } catch (_: Exception) {
            android.os.Handler(mainLooper).post { PcAudio.finish(dev.proxylink.R.string.audio_err_output, tell = true) }
        }
    }

    // ends the playback and the service. safe to call more than once
    fun shutdown() {
        running = false
        worker?.interrupt()
        noisy?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        try { track?.pause(); track?.flush(); track?.release() } catch (_: Exception) {}
        focus?.let { try { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) } catch (_: Exception) {} }
        queue.clear()
        track = null; worker = null; focus = null; noisy = null
        instance = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (PcAudio.stage != PcAudio.Stage.IDLE) PcAudio.finish(dev.proxylink.R.string.audio_err_output, tell = true)
        super.onDestroy()
    }

    private fun notification(): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, PcAudioService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.audio_notif_title))
            .setContentText(getString(R.string.audio_notif_text, Link.pcName))
            .setOngoing(true)
            .setContentIntent(Notifier.openApp(this))
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), getString(R.string.screen_stop), stop).build())
            .build()
    }
}
