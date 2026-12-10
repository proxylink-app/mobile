package dev.proxylink.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.Closeable
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLServerSocket

// the direct link between two phones, step 1: PAIRING (design: FEATURE_PLAN.md, "přímé spojení telefon-telefon"). this object only holds the
// state the screens show and starts the worker threads; the protocol itself is PhoneLinkPairing (tested over real TLS in a jvm), the TLS
// rules are PhoneLinkTls, the identity is PeerIdentity and the paired list is PhonePeers kept in Prefs.phonePeers.
// one phone shows a qr code (beginOffer), the other scans it (beginJoin). both then show the same 6 digit code and the people confirm it on both
// phones. only when both confirm, the other phone is stored. nothing is sent besides the pairing itself, no pc is involved
object PhoneLink {
    const val QR_PREFIX = "proxylink://p?d="

    enum class Stage { IDLE, PREPARING, WAITING, CONNECTING, CODE, DONE, DENIED, FAILED, TIMEOUT, NO_NETWORK }

    class State(
        val stage: Stage = Stage.IDLE, val qr: String? = null, val expiresAt: Long = 0, val code: String = "",
        val peer: String = "", val answered: Boolean = false, val error: String? = null,
    ) {
        val active get() = stage == Stage.PREPARING || stage == Stage.WAITING || stage == Stage.CONNECTING || stage == Stage.CODE
    }

    var state by mutableStateOf(State()); private set
    var peers by mutableStateOf<List<PhonePeer>>(emptyList()); private set

    private val main = Handler(Looper.getMainLooper())
    private val random = SecureRandom()

    private class Session {
        @Volatile var cancelled = false
        @Volatile var declined = false
        @Volatile var timedOut = false
        @Volatile var server: Closeable? = null
        val answers = LinkedBlockingQueue<Boolean>(1)
        val sockets = CopyOnWriteArrayList<Closeable>()
    }

    private var session: Session? = null
    private val offerTimeout = Runnable { if (state.stage == Stage.WAITING) stop(Stage.TIMEOUT) }

    // ---------------- the paired phones ----------------

    fun load() { peers = PhonePeers.parse(Link.prefs.phonePeers) }

    fun forget(id: String) {
        val next = PhonePeers.remove(PhonePeers.parse(Link.prefs.phonePeers), id)
        Link.prefs.phonePeers = PhonePeers.format(next)
        peers = next
    }

    // the phone from the qr code of another phone, or null when the text is not one
    fun ticketFromQr(text: String): NfcShare.Ticket? {
        if (!text.startsWith(QR_PREFIX)) return null
        val raw = runCatching { Base64.decode(text.removePrefix(QR_PREFIX), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP) }.getOrNull() ?: return null
        return NfcShare.Ticket.fromBytes(raw)
    }

    // ---------------- the phone that shows the qr code ----------------

    fun beginOffer(ctx: Context) {
        if (state.active) return
        val kind = DeviceKind.local(ctx).key
        val s = Session().also { session = it }
        state = State(Stage.PREPARING)
        Thread {
            try {
                val ip = NfcShare.localIpv4()
                if (ip == null) { main.post { if (session === s) { session = null; state = State(Stage.NO_NETWORK) } }; return@Thread }
                val own = PairPeer(PeerIdentity.fingerprint(), PhonePeers.cleanName(Link.prefs.name), kind)
                val server = PhoneLinkTls.serverContext(arrayOf(PeerIdentity.keyManager())) { true }.serverSocketFactory.createServerSocket(0) as SSLServerSocket
                s.server = server
                if (s.cancelled) { runCatching { server.close() }; return@Thread }
                val token = ByteArray(16).also { random.nextBytes(it) }
                val ticket = NfcShare.Ticket(ip, server.localPort, token, own.fp)
                val deadline = System.currentTimeMillis() + NfcShare.OFFER_TTL_MS
                val qr = QR_PREFIX + Base64.encodeToString(ticket.toBytes(), Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
                main.post {
                    if (session !== s) return@post
                    state = State(Stage.WAITING, qr = qr, expiresAt = deadline)
                    main.postDelayed(offerTimeout, NfcShare.OFFER_TTL_MS)
                }
                val result = PhoneLinkPairing.offer(server, token, own, deadline, { s.cancelled }, { s.sockets.add(it) }, { code, name -> shown(s, code, name) }, { decide(s) })
                main.post { finish(s, result) }
            } catch (e: Exception) {
                main.post { fail(s, e) }
            }
        }.start()
    }

    // ---------------- the phone that scanned it ----------------

    fun beginJoin(ctx: Context, ticket: NfcShare.Ticket) {
        if (state.active) return
        val kind = DeviceKind.local(ctx).key
        val s = Session().also { session = it }
        state = State(Stage.CONNECTING)
        Thread {
            try {
                val own = PairPeer(PeerIdentity.fingerprint(), PhonePeers.cleanName(Link.prefs.name), kind)
                val factory = PhoneLinkTls.clientContext(arrayOf(PeerIdentity.keyManager()), ticket.fp).socketFactory
                val result = PhoneLinkPairing.join(factory, ticket.ip, ticket.port, ticket.fp, ticket.token, own, { s.sockets.add(it) }, { code, name -> shown(s, code, name) }, { decide(s) })
                main.post { finish(s, result) }
            } catch (e: Exception) {
                main.post { fail(s, e) }
            }
        }.start()
    }

    // ---------------- what the person does ----------------

    // the code is the same on both phones: yes = it is, no = it is not (or this is not the phone the person wants)
    fun answer(yes: Boolean) {
        val s = session ?: return
        val st = state
        if (st.stage != Stage.CODE || st.answered) return
        s.answers.offer(yes)
        state = State(Stage.CODE, code = st.code, peer = st.peer, answered = true)
    }

    // ends what is running without a message (the person pressed cancel)
    fun cancel() { if (state.active) stop(null) }

    fun dismiss() { if (!state.active) state = State() }

    // ---------------- inside ----------------

    private fun shown(s: Session, code: String, name: String) {
        main.post {
            if (session !== s) return@post
            main.removeCallbacks(offerTimeout)      // from now on the decision has its own time limit
            state = State(Stage.CODE, code = code, peer = name)
        }
    }

    // called on the worker thread: waits for the person (yes, no, or the time is up)
    private fun decide(s: Session): Boolean {
        val a = s.answers.poll(PhoneLinkPairing.DECISION_MS, TimeUnit.MILLISECONDS)
        if (a == null) s.timedOut = true else if (!a) s.declined = true
        return a == true
    }

    // closes everything of the running session; [stage] null = nothing to say afterwards
    private fun stop(stage: Stage?) {
        val s = session ?: return
        session = null
        s.cancelled = true
        main.removeCallbacks(offerTimeout)
        s.answers.offer(false)
        runCatching { s.server?.close() }
        s.sockets.forEach { runCatching { it.close() } }
        state = if (stage == null) State() else State(stage)
    }

    private fun finish(s: Session, result: PairPeer?) {
        if (session !== s) return            // cancelled or timed out meanwhile
        val was = state
        stop(null)
        if (result == null) {
            // the other person said no, this one did, or the answers did not match: nothing was kept
            state = State(
                when {
                    s.timedOut || was.stage == Stage.WAITING -> Stage.TIMEOUT
                    s.declined || was.stage == Stage.CODE -> Stage.DENIED
                    else -> Stage.FAILED
                },
            )
            return
        }
        val stored = PhonePeers.add(PhonePeers.parse(Link.prefs.phonePeers), PhonePeer(hex(result.fp), result.name, result.kind, System.currentTimeMillis()))
        if (stored == null) { state = State(Stage.FAILED, error = "full"); return }
        Link.prefs.phonePeers = PhonePeers.format(stored)
        peers = stored
        state = State(Stage.DONE, peer = result.name)
    }

    private fun fail(s: Session, e: Exception) {
        if (session !== s) return
        stop(null)
        state = State(Stage.FAILED, error = e.javaClass.simpleName)
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
}
