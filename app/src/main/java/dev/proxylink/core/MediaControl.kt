package dev.proxylink.core

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.proxylink.R
import org.json.JSONObject
import java.util.UUID

// the music control of the pc: the phone sends a command (media.cmd) and shows what the pc answered (media.result). a command counts as done only
// when the pc says so; a refusal, a failed key press, no answer in 5 s or no connection is shown as a failure, never as success
object MediaControl {
    enum class Cmd(val key: String) { PREV("prev"), PLAYPAUSE("playpause"), NEXT("next"), VOL_DOWN("voldown"), VOL_UP("volup"), MUTE("mute") }

    class Outcome(val cmd: Cmd, val ok: Boolean, val reason: String?)

    var last by mutableStateOf<Outcome?>(null); private set
    var waiting by mutableStateOf(false); private set

    private val main = Handler(Looper.getMainLooper())
    private var pendingId: String? = null
    private var pendingCmd: Cmd? = null
    private val timeout = Runnable { settle(false, "timeout") }

    // why the buttons cannot work right now (a string resource), or null when they can. a missing connection or a pc that does not offer the control
    // is a state of the link, not something the user switched off
    val unavailable: Int?
        get() = when {
            Link.state != LinkState.CONNECTED -> R.string.music_reason_offline
            Link.guest -> R.string.music_reason_guest
            !Capabilities.supports(Feature.MEDIA) -> R.string.music_reason_pc
            else -> null
        }

    fun send(cmd: Cmd) {
        if (unavailable != null) { last = Outcome(cmd, false, "unavailable"); NowPlaying.appCtx?.let { android.widget.Toast.makeText(it, it.getString(unavailable!!), android.widget.Toast.LENGTH_SHORT).show() }; return }
        if (waiting) return
        val id = UUID.randomUUID().toString().take(8)
        pendingId = id; pendingCmd = cmd; waiting = true; last = null
        main.removeCallbacks(timeout)
        main.postDelayed(timeout, 5000)
        Link.tx(mapOf("t" to "media.cmd", "id" to id, "cmd" to cmd.key))
    }

    internal fun onResult(m: JSONObject) {
        if (m.optString("id") != pendingId) return
        settle(m.optBoolean("ok", false), m.optString("reason").ifBlank { null })
    }

    private fun settle(ok: Boolean, reason: String?) {
        val c = pendingCmd ?: return
        main.removeCallbacks(timeout)
        pendingId = null; pendingCmd = null; waiting = false
        last = Outcome(c, ok, if (ok) null else reason ?: "failed")
        // there is no panel of this app that shows the result (the buttons are in the system player), so a failure is told with a short system toast
        if (!ok) NowPlaying.appCtx?.let { ctx ->
            val name = ctx.getString(
                when (c) {
                    Cmd.PREV -> R.string.music_cmd_prev; Cmd.PLAYPAUSE -> R.string.music_cmd_playpause; Cmd.NEXT -> R.string.music_cmd_next
                    Cmd.VOL_DOWN -> R.string.music_cmd_voldown; Cmd.VOL_UP -> R.string.music_cmd_volup; Cmd.MUTE -> R.string.music_cmd_mute
                },
            )
            android.widget.Toast.makeText(ctx, ctx.getString(R.string.music_fail, name, ctx.getString(reasonText(last?.reason))), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // the text of a failure reason the pc sent (or one of this app: timeout, unavailable)
    fun reasonText(reason: String?): Int = when (reason) {
        "disabled" -> R.string.music_err_disabled
        "unauthorized" -> R.string.music_err_unauthorized
        "unknown_command" -> R.string.music_err_unknown_command
        "rate" -> R.string.music_err_rate
        "unsupported" -> R.string.music_err_unsupported
        "timeout" -> R.string.music_err_timeout
        "unavailable" -> R.string.music_err_unavailable
        else -> R.string.music_err_failed
    }
}
