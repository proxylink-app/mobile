package dev.proxylink.core

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.proxylink.PcAudioService
import dev.proxylink.R
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import org.json.JSONObject
import java.util.UUID

// the sound of the connected pc played in this phone (so also in the headphones of this phone, wired or Bluetooth, which the system routes it to).
// it runs only after the user turned the permission on in Settings (Prefs.audioStream) AND started it here, and only while the connection lives:
// audio.start -> audio.accept, then binary frames (36 bytes sid + 4 bytes sequence + raw PCM 48 kHz stereo 16 bit), until either side sends audio.stop,
// the connection ends, the headphones are unplugged or the audio focus is lost
object PcAudio {
    enum class Stage { IDLE, STARTING, PLAYING }

    var stage by mutableStateOf(Stage.IDLE); private set
    // why the last session did not start or ended (a string resource), null = nothing to report
    var message by mutableStateOf<Int?>(null); private set

    @Volatile internal var sid: String? = null
    @Volatile private var sidPrefix: ByteString? = null
    private val main = Handler(Looper.getMainLooper())
    private val askTimeout = Runnable { finish(R.string.audio_err_timeout, tell = true) }
    private val linkListener: (LinkState) -> Unit = { if (it != LinkState.CONNECTED && stage != Stage.IDLE) finish(R.string.screen_err_link, tell = false) }

    // why the sound cannot be started now (a string resource), or null. a missing connection or a pc that does not offer it is a state of the link
    val unavailable: Int?
        get() = when {
            Link.state != LinkState.CONNECTED -> R.string.audio_reason_offline
            Link.guest -> R.string.audio_reason_guest
            !Link.prefs.audioStream -> R.string.audio_reason_off
            !Capabilities.supports(Feature.AUDIO) -> R.string.audio_reason_pc
            else -> null
        }

    fun start(ctx: Context) {
        if (stage != Stage.IDLE || unavailable != null) return
        message = null
        stage = Stage.STARTING
        Link.addListener(linkListener)
        ctx.startForegroundService(Intent(ctx, PcAudioService::class.java))
    }

    // the service is running as a foreground service: now the pc is asked
    internal fun request() {
        val id = UUID.randomUUID().toString()
        sid = id
        sidPrefix = id.encodeUtf8()
        main.postDelayed(askTimeout, 10_000)
        Link.tx(mapOf("t" to "audio.start", "sid" to id, "rate" to 48000, "ch" to 2, "fmt" to "s16le"))
    }

    fun stop() = finish(null, tell = true)

    internal fun onMessage(m: JSONObject) {
        if (m.optString("sid") != sid) return          // only the session this phone started
        when (m.getString("t")) {
            "audio.accept" -> if (stage == Stage.STARTING) {
                main.removeCallbacks(askTimeout)
                if (m.optInt("rate") != 48000 || m.optInt("ch") != 2 || m.optString("fmt") != "s16le") { finish(R.string.audio_err_refused, tell = true); return }
                stage = Stage.PLAYING
                PcAudioService.instance?.beginPlayback()
            }
            "audio.deny" -> finish(
                when (m.optString("reason")) {
                    "disabled" -> R.string.audio_err_disabled
                    "busy" -> R.string.audio_err_busy
                    "unauthorized" -> R.string.audio_err_unauthorized
                    "failed" -> R.string.audio_err_failed
                    else -> R.string.audio_err_refused
                },
                tell = false,
            )
            "audio.stop" -> finish(if (m.optString("reason") == "disabled") R.string.audio_err_disabled else R.string.audio_err_pc_stopped, tell = false)
        }
    }

    // a binary message from the connection: true when it is a frame of the running sound session (then it is handled here), false otherwise.
    // runs on the network thread; only the frames of the session of this connection get through
    internal fun onFrame(b: ByteString): Boolean {
        val prefix = sidPrefix ?: return false
        if (b.size < 40 || !b.startsWith(prefix)) return false
        if (stage == Stage.PLAYING) PcAudioService.instance?.push(b.substring(40).toByteArray())
        return true
    }

    // the one place where the sound ends (user, pc, system, connection, timeout): the pc is told when it still can be, the service is stopped
    internal fun finish(msg: Int?, tell: Boolean) {
        if (stage == Stage.IDLE) { PcAudioService.instance?.shutdown(); return }
        main.removeCallbacks(askTimeout)
        val id = sid
        if (tell && id != null) Link.tx(mapOf("t" to "audio.stop", "sid" to id))
        sid = null
        sidPrefix = null
        stage = Stage.IDLE
        message = msg
        Link.removeListener(linkListener)
        PcAudioService.instance?.shutdown()
    }
}
