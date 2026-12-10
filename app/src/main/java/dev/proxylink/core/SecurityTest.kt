package dev.proxylink.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.proxylink.R
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

// what the test concluded. none of these says "100% safe": SECURE only means that the checks below passed just now
enum class SecResult {
    SECURE,             // every check passed
    NOT_VERIFIED,       // the connected device is not the verified paired pc (guest, no pinned certificate, or the pc refused us)
    COULD_NOT_VERIFY,   // the connection could not be verified (no answer, a different answer, a refusal for another reason)
    NEEDS_PC_UPDATE,    // the pc does not announce the "echo" capability, so there is nothing to test against
    RATE_LIMITED,       // the pc allows one test per 30 seconds per device: not a verdict, try again a bit later
    NOT_CONNECTED,
    CANCELLED,
}

// the single checks, shown as a list: true = passed, false = failed, null = not reached
class SecChecks(val tls: Boolean? = null, val identity: Boolean? = null, val hash: Boolean? = null, val nonce: Boolean? = null)

// a test of the live connection, run only by its button while a paired device is connected (never by itself). the phone makes a small random test file (never user data), sends it as echo.request
// (the pc capability "echo"), the pc sends the same data back, and the phone checks: the hash of the returned bytes, that the connection
// is TLS with the pinned certificate of the paired pc, and the one-time nonce (fresh random value, returned unchanged, accepted once).
// it deletes nothing, stores nothing in the history and changes no setting. results live only in memory
object SecurityTest {
    private const val FILE_BYTES = 512                 // well under the 1 KB the pc accepts
    private const val TIMEOUT_MS = 12_000L             // the pc itself gives up after 10 s

    private val main = Handler(Looper.getMainLooper())
    private val random = SecureRandom()
    private val usedNonces = HashSet<String>()

    var running by mutableStateOf(false); private set
    var result by mutableStateOf<SecResult?>(null); private set
    var checks by mutableStateOf(SecChecks()); private set
    var finishedAt by mutableLongStateOf(0L); private set

    private class Pending(val sid: String, val nonce: String, val data: String, val fileHash: String, val auto: Boolean, val session: Int, val tlsOk: Boolean)
    private var pending: Pending? = null
    private var appCtx: Context? = null
    private val timeout = Runnable { finish(SecResult.COULD_NOT_VERIFY, pending?.let { SecChecks(it.tlsOk, true, null, null) } ?: SecChecks()) }

    // the "test" button
    fun manual(ctx: Context) = start(ctx, auto = false)

    private fun start(ctx: Context, auto: Boolean) {
        if (running) return
        appCtx = ctx.applicationContext
        val tlsOk = Link.tlsInfo != null
        when {
            Link.state != LinkState.CONNECTED -> return finish(SecResult.NOT_CONNECTED, SecChecks(), auto)
            Link.guest -> return finish(SecResult.NOT_VERIFIED, SecChecks(tlsOk, false), auto)
            !Capabilities.supports(Feature.ECHO) -> return finish(SecResult.NEEDS_PC_UPDATE, SecChecks(), auto)
            !Link.peerVerified -> return finish(SecResult.NOT_VERIFIED, SecChecks(tlsOk, false), auto)
            !tlsOk -> return finish(SecResult.COULD_NOT_VERIFY, SecChecks(false, true), auto)
        }
        val bytes = ByteArray(FILE_BYTES).also { random.nextBytes(it) }
        val data = Base64.encodeToString(bytes, Base64.NO_WRAP)
        var nonce: String
        do { nonce = Base64.encodeToString(ByteArray(16).also { random.nextBytes(it) }, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING) } while (!usedNonces.add(nonce))
        val p = Pending(UUID.randomUUID().toString(), nonce, data, sha256(bytes), auto, Link.session, tlsOk)
        pending = p
        running = true; result = null; checks = SecChecks(tlsOk, true)
        main.postDelayed(timeout, TIMEOUT_MS)
        Link.tx(mapOf("t" to "echo.request", "sid" to p.sid, "nonce" to p.nonce, "data" to p.data, "hash" to p.fileHash))
    }

    // the user cancels a running test: the pc is told, the test ends without a verdict
    fun cancel() {
        val p = pending ?: return
        Link.tx(mapOf("t" to "echo.cancel", "sid" to p.sid))
        finish(SecResult.CANCELLED, SecChecks(p.tlsOk, true))
    }

    fun onDisconnected() {
        if (running) finish(SecResult.NOT_CONNECTED, SecChecks())
    }

    fun onMessage(m: org.json.JSONObject) {
        val p = pending ?: return
        if (m.optString("sid") != p.sid) return
        when (m.optString("t")) {
            "echo.cancel" -> when (m.optString("reason")) {
                "cancelled" -> {}                                                          // the answer to our own cancel
                "unauthorized" -> finish(SecResult.NOT_VERIFIED, SecChecks(p.tlsOk, false))
                "rate_limited" -> finish(SecResult.RATE_LIMITED, SecChecks(p.tlsOk, true))
                else -> finish(SecResult.COULD_NOT_VERIFY, SecChecks(p.tlsOk, true))        // hash_mismatch, replay_detected, timeout, ...
            }
            "echo.response" -> {
                // accepted once: a second response for the same sid is ignored because the test is over
                val data = m.optString("data")
                val sameData = data == p.data
                // the pc says "hash" = sha-256 of the data text; the phone computes it itself and also hashes the returned file bytes
                val hashOk = sameData &&
                    runCatching { MessageDigest.isEqual(sha256(data.toByteArray(Charsets.UTF_8)).toByteArray(), m.optString("hash").toByteArray()) }.getOrDefault(false) &&
                    runCatching { MessageDigest.isEqual(sha256(Base64.decode(data, Base64.DEFAULT)).toByteArray(), p.fileHash.toByteArray()) }.getOrDefault(false)
                val nonceOk = MessageDigest.isEqual(m.optString("nonce").toByteArray(), p.nonce.toByteArray())
                val ok = hashOk && nonceOk
                finish(if (ok) SecResult.SECURE else SecResult.COULD_NOT_VERIFY, SecChecks(p.tlsOk, true, hashOk, nonceOk))
            }
        }
    }

    private fun finish(r: SecResult, c: SecChecks, auto: Boolean = pending?.auto ?: false) {
        val p = pending
        main.removeCallbacks(timeout)
        pending = null
        running = false
        result = r; checks = c; finishedAt = System.currentTimeMillis()
    }

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}
