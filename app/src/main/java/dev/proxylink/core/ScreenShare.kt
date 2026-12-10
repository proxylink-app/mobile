package dev.proxylink.core

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.proxylink.R
import dev.proxylink.ScreenShareService
import org.json.JSONObject
import java.util.UUID

// the phone shows its screen on the connected pc (phone -> pc only): the system asks the user for the capture (MediaProjection), the pc asks its user
// for every session (screen.request -> screen.accept / screen.deny), then JPEG frames go as binary messages (36 bytes of sid + JPEG) until either side
// stops (screen.stop) or the connection ends. one session at a time; nothing is saved on the phone
object ScreenShare {
    enum class Stage { IDLE, ASKING, LIVE }

    var stage by mutableStateOf(Stage.IDLE); private set
    // why the last session did not start or ended (a string resource), shown once; null = nothing to report
    var message by mutableStateOf<Int?>(null); private set

    @Volatile internal var sid: String? = null
    private val main = Handler(Looper.getMainLooper())
    private val askTimeout = Runnable { finish(R.string.screen_err_timeout, tell = true) }
    private val linkListener: (LinkState) -> Unit = { if (it != LinkState.CONNECTED && stage != Stage.IDLE) finish(R.string.screen_err_link, tell = false) }

    val unavailable: Int?
        get() = when {
            Link.state != LinkState.CONNECTED -> R.string.screen_reason_offline
            Link.guest -> R.string.screen_reason_guest
            !Capabilities.supports(Feature.SCREEN) -> R.string.screen_reason_pc
            else -> null
        }

    // the user agreed to the system capture dialog: the service takes the projection and then asks the pc
    fun start(ctx: Context, resultCode: Int, data: Intent) {
        if (stage != Stage.IDLE || unavailable != null) return
        message = null
        stage = Stage.ASKING
        Link.addListener(linkListener)
        ctx.startForegroundService(Intent(ctx, ScreenShareService::class.java).putExtra("code", resultCode).putExtra("data", data))
    }

    // the service has the projection and the frame size: now the pc is asked (its user answers; this can take a while)
    internal fun request(w: Int, h: Int, fps: Int) {
        val id = UUID.randomUUID().toString()
        sid = id
        main.postDelayed(askTimeout, 60_000)
        Link.tx(mapOf("t" to "screen.request", "sid" to id, "w" to w, "h" to h, "fps" to fps, "name" to Link.prefs.name))
    }

    fun stop() = finish(null, tell = true)

    internal fun onMessage(m: JSONObject) {
        if (m.optString("sid") != sid) return          // only the session this phone started
        when (m.getString("t")) {
            "screen.accept" -> if (stage == Stage.ASKING) {
                main.removeCallbacks(askTimeout)
                stage = Stage.LIVE
                ScreenShareService.instance?.beginCapture()
            }
            "screen.deny" -> finish(
                when (m.optString("reason")) {
                    "declined" -> R.string.screen_err_declined
                    "busy" -> R.string.screen_err_busy
                    "unauthorized" -> R.string.screen_err_unauthorized
                    else -> R.string.screen_err_refused
                },
                tell = false,
            )
            "screen.stop" -> finish(if (m.optString("reason") == "closed") R.string.screen_err_pc_closed else R.string.screen_err_pc_stopped, tell = false)
        }
    }

    // the one place where a session ends (user, pc, system, connection, timeout): the pc is told when it can still be, the service is stopped
    internal fun finish(msg: Int?, tell: Boolean) {
        if (stage == Stage.IDLE) { ScreenShareService.instance?.shutdown(); return }
        main.removeCallbacks(askTimeout)
        val id = sid
        if (tell && id != null) Link.tx(mapOf("t" to "screen.stop", "sid" to id))
        sid = null
        stage = Stage.IDLE
        message = msg
        Link.removeListener(linkListener)
        ScreenShareService.instance?.shutdown()
    }
}
