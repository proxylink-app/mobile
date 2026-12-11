package dev.proxylink.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiNetworkSpecifier
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.KeyPair
import org.json.JSONObject

// sending a file to a device nearby (docs/nearby.md): bluetooth finds the phone and carries the key agreement and the request; the file goes over
// the TLS connection of NfcShare through a temporary hotspot of the sender. this object is only the conductor: it holds no key longer than one
// transfer and logs no name, password or content.
//   sender:   search (NearbyCentral) > list > connect > keys (HELLO) and the code > request > ACCEPT > hotspot + ticket > HANDOFF sealed >
//             the receiver joins and connects (NfcShare) > transfer > done
//   receiver: advertise (NearbyPeripheral) > keys and the code > request panel > accept > HANDOFF > join the hotspot > NfcShare receives
object NearbyShare {
    private const val M_HELLO_S: Byte = 1
    private const val M_HELLO_R: Byte = 2
    private const val M_NAME: Byte = 3
    private const val M_REQUEST: Byte = 4
    private const val M_ACCEPT: Byte = 5
    private const val M_DECLINE: Byte = 6
    private const val M_HANDOFF: Byte = 7
    private const val HELLO_SIZE = 1 + 65 + NearbyCrypto.NONCE_BYTES
    private const val PREPARE_MS = 20_000L

    private val main = Handler(Looper.getMainLooper())

    class Found(val address: String, val tag: String, val rssi: Int)

    class SendState(
        val stage: NearbyProtocol.SendStage = NearbyProtocol.SendStage.PICK,
        val name: String = "", val size: Long = 0, val found: List<Found> = emptyList(), val receiver: String = "", val code: String = "",
        val deadline: Long = 0, val bytes: Long = 0, val failure: NearbyProtocol.Failure? = null,
    ) {
        val active get() = stage != NearbyProtocol.SendStage.PICK && stage != NearbyProtocol.SendStage.DONE && stage != NearbyProtocol.SendStage.FAILED
    }

    class RecvState(
        val stage: NearbyProtocol.RecvStage = NearbyProtocol.RecvStage.IDLE,
        val sender: String = "", val name: String = "", val size: Long = 0, val code: String = "", val deadline: Long = 0, val bytes: Long = 0,
        val failure: NearbyProtocol.Failure? = null,
    ) {
        val active get() = stage == NearbyProtocol.RecvStage.REQUEST || stage == NearbyProtocol.RecvStage.JOIN || stage == NearbyProtocol.RecvStage.TRANSFER
    }

    var send by mutableStateOf(SendState()); private set
    var recv by mutableStateOf(RecvState()); private set
    var receiving by mutableStateOf(false); private set          // the reception nearby is switched on (docs/nearby.md, point 3)

    private fun aad(type: Byte, s: Session) = byteArrayOf(type) + s.senderNonce + s.receiverNonce

    // the keys of one transfer; thrown away when it ends
    private class Session(val mine: KeyPair, val myPub: ByteArray, val myNonce: ByteArray, val iAmSender: Boolean) {
        var senderNonce = ByteArray(0); var receiverNonce = ByteArray(0)
        var key: ByteArray? = null
        var code = ""
    }

    // both sides call this once the other public key and nonce are known; the sender is always first in the key derivation and in the code
    private fun derive(s: Session, peerPubBytes: ByteArray, peerNonce: ByteArray): Boolean {
        val peer = NearbyCrypto.publicFromBytes(peerPubBytes) ?: return false
        val secret = NearbyCrypto.sharedSecret(s.mine.private, peer)
        val sp = if (s.iAmSender) s.myPub else peerPubBytes
        val rp = if (s.iAmSender) peerPubBytes else s.myPub
        s.senderNonce = if (s.iAmSender) s.myNonce else peerNonce
        s.receiverNonce = if (s.iAmSender) peerNonce else s.myNonce
        s.key = NearbyCrypto.sessionKey(secret, sp, rp, s.senderNonce, s.receiverNonce)
        s.code = NearbyCrypto.code(sp, rp, s.senderNonce, s.receiverNonce)
        return true
    }

    private fun newSession(sender: Boolean): Session {
        val kp = NearbyCrypto.newKeyPair()
        return Session(kp, NearbyCrypto.publicBytes(kp.public), NearbyCrypto.newNonce(), sender)
    }

    // ================= sender =================

    private var central: NearbyCentral? = null
    private var sSession: Session? = null
    private var sUri: Uri? = null
    private var sCtx: Context? = null
    private var sPhase = 0                 // 0 nothing, 1 waiting for the hotspot, 2 waiting for the ticket, 3 handed over
    private var sPhaseSince = 0L
    private val sTimeout = Runnable { if (send.stage == NearbyProtocol.SendStage.REQUEST) failSend(NearbyProtocol.Failure.EXPIRED) }
    private val sTick = object : Runnable { override fun run() { if (send.active) { tickSend(); main.postDelayed(this, 300) } } }

    private fun upd(f: SendState.() -> SendState) { send = send.f() }
    private fun SendState.with(
        stage: NearbyProtocol.SendStage = this.stage, found: List<Found> = this.found, receiver: String = this.receiver, code: String = this.code,
        deadline: Long = this.deadline, bytes: Long = this.bytes, failure: NearbyProtocol.Failure? = this.failure,
    ) = SendState(stage, name, size, found, receiver, code, deadline, bytes, failure)

    // the person picked the file: look for the devices nearby (the permissions were asked before)
    fun beginSend(ctx: Context, uri: Uri) {
        if (send.active) return
        val app = ctx.applicationContext
        var name = "file"; var size = -1L
        runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) { c.getString(0)?.let { name = it }; if (!c.isNull(1)) size = c.getLong(1) }
            }
        }
        send = SendState(NearbyProtocol.SendStage.SEARCH, name = name.take(80), size = maxOf(size, 0))
        if (size >= 0 && !NearbyProtocol.allowedSize(size)) { failSend(NearbyProtocol.Failure.TOO_BIG); return }
        if (!NearbyBle.enabled(app)) { failSend(NearbyProtocol.Failure.BLUETOOTH_OFF); return }
        sUri = uri; sCtx = app
        val c = NearbyCentral(app, centralListener)
        central = c
        if (!c.scan(NearbyProtocol.SCAN_MS)) failSend(NearbyProtocol.Failure.BLUETOOTH_OFF)
    }

    fun choose(address: String) {
        if (send.stage != NearbyProtocol.SendStage.LIST && send.stage != NearbyProtocol.SendStage.SEARCH) return
        upd { with(stage = NearbyProtocol.SendStage.CONNECTING) }
        central?.connect(address)
    }

    // both people looked at the code and it is the same one: the request goes (sealed) to the receiver
    fun confirmCode() {
        val s = sSession ?: return
        val key = s.key ?: return
        if (send.stage != NearbyProtocol.SendStage.VERIFY) return
        val json = JSONObject().put("name", send.name).put("size", send.size).put("from", Link.prefs.name).toString().toByteArray()
        central?.send(byteArrayOf(M_REQUEST) + NearbyCrypto.seal(key, json, aad(M_REQUEST, s)))
        upd { with(stage = NearbyProtocol.SendStage.REQUEST, deadline = System.currentTimeMillis() + NearbyProtocol.REQUEST_MS) }
        main.postDelayed(sTimeout, NearbyProtocol.REQUEST_MS)
    }

    fun codeDiffers() { if (send.stage == NearbyProtocol.SendStage.VERIFY) failSend(NearbyProtocol.Failure.CODE_MISMATCH) }

    fun cancelSend() { if (send.active) { endSend(); send = SendState() } }
    fun dismissSend() { if (!send.active) send = SendState() }

    private fun failSend(f: NearbyProtocol.Failure) {
        endSend()
        send = send.with(stage = NearbyProtocol.SendStage.FAILED, failure = f)
    }

    private fun endSend() {
        main.removeCallbacks(sTimeout); main.removeCallbacks(sTick)
        central?.close(); central = null
        sSession = null; sPhase = 0
        Hotspot.stop()
        if (NfcShare.send.active) NfcShare.cancelSend()
        NfcShare.dismissSend()
        sUri = null
    }

    private val centralListener = object : NearbyCentral.Listener {
        override fun onFound(found: NearbyCentral.Found) {
            if (send.stage != NearbyProtocol.SendStage.SEARCH && send.stage != NearbyProtocol.SendStage.LIST) return
            val tag = found.id.takeLast(2).joinToString("") { "%02X".format(it) }
            val rest = send.found.filter { it.address != found.address }
            upd { with(stage = NearbyProtocol.SendStage.LIST, found = (rest + Found(found.address, tag, found.rssi)).sortedByDescending { it.rssi }) }
        }

        override fun onScanEnd() {
            if (send.stage == NearbyProtocol.SendStage.SEARCH) failSend(NearbyProtocol.Failure.NOTHING_FOUND)
        }

        override fun onReady() {
            val s = newSession(true).also { sSession = it }
            central?.send(byteArrayOf(M_HELLO_S) + s.myPub + s.myNonce)
        }

        override fun onMessage(message: ByteArray) {
            val s = sSession ?: return
            when (message.firstOrNull()) {
                M_HELLO_R -> {
                    if (message.size != HELLO_SIZE || s.key != null) return failSend(NearbyProtocol.Failure.CODE_MISMATCH)
                    if (!derive(s, message.copyOfRange(1, 66), message.copyOfRange(66, HELLO_SIZE))) return failSend(NearbyProtocol.Failure.CODE_MISMATCH)
                    upd { with(stage = NearbyProtocol.SendStage.VERIFY, code = s.code) }
                }
                M_NAME -> {
                    val key = s.key ?: return
                    val n = NearbyCrypto.open(key, message.copyOfRange(1, message.size), aad(M_NAME, s)) ?: return
                    upd { with(receiver = String(n).take(40)) }
                }
                M_ACCEPT -> {
                    val key = s.key ?: return
                    if (send.stage != NearbyProtocol.SendStage.REQUEST || NearbyCrypto.open(key, message.copyOfRange(1, message.size), aad(M_ACCEPT, s)) == null) return
                    main.removeCallbacks(sTimeout)
                    upd { with(stage = NearbyProtocol.SendStage.HOTSPOT) }
                    sCtx?.let { Hotspot.start(it) }
                    sPhase = 1; sPhaseSince = System.currentTimeMillis()
                    main.post(sTick)
                }
                M_DECLINE -> {
                    val key = s.key ?: return
                    if (NearbyCrypto.open(key, message.copyOfRange(1, message.size), aad(M_DECLINE, s)) != null) failSend(NearbyProtocol.Failure.DECLINED)
                }
            }
        }

        override fun onClosed(reason: String) {
            // the bluetooth link may end by itself once the hotspot data went over; before that it is a failure
            if (sPhase >= 3 || !send.active) return
            failSend(if (reason == "bluetooth_off") NearbyProtocol.Failure.BLUETOOTH_OFF else NearbyProtocol.Failure.EXPIRED)
        }
    }

    // the hotspot comes up, then the offer with its ticket, then both go to the receiver; after that NfcShare does the transfer and we only watch it
    private fun tickSend() {
        val app = sCtx ?: return
        val s = sSession ?: return
        val now = System.currentTimeMillis()
        when (sPhase) {
            1 -> {
                if (Hotspot.error != null) return failSend(NearbyProtocol.Failure.HOTSPOT_FAILED)
                if (!Hotspot.ssid.isNullOrEmpty() && !Hotspot.pass.isNullOrEmpty()) {
                    NfcShare.beginSend(app, sUri ?: return failSend(NearbyProtocol.Failure.HOTSPOT_FAILED), anyFile = true)
                    sPhase = 2; sPhaseSince = now
                } else if (now - sPhaseSince > PREPARE_MS) failSend(NearbyProtocol.Failure.HOTSPOT_FAILED)
            }
            2 -> {
                val st = NfcShare.send
                val qr = st.qr
                if (st.stage == NfcShare.SendStage.WAITING && qr != null) {
                    val ticket = NfcShare.Ticket.fromQr(qr)?.toBytes() ?: return failSend(NearbyProtocol.Failure.HOTSPOT_FAILED)
                    val key = s.key ?: return
                    val handoff = runCatching { NearbyHandoff(Hotspot.ssid!!, Hotspot.pass!!, ticket).seal(key, aad(M_HANDOFF, s)) }.getOrNull()
                        ?: return failSend(NearbyProtocol.Failure.HOTSPOT_FAILED)
                    central?.send(byteArrayOf(M_HANDOFF) + handoff)
                    sPhase = 3
                } else if (st.stage == NfcShare.SendStage.NOT_AN_IMAGE || st.stage == NfcShare.SendStage.NO_NETWORK || st.stage == NfcShare.SendStage.FAILED) failSend(NearbyProtocol.Failure.HOTSPOT_FAILED)
                else if (now - sPhaseSince > PREPARE_MS) failSend(NearbyProtocol.Failure.HOTSPOT_FAILED)
            }
            else -> {
                val st = NfcShare.send
                when (st.stage) {
                    NfcShare.SendStage.CONNECTED, NfcShare.SendStage.SENDING ->
                        upd { with(stage = NearbyProtocol.SendStage.TRANSFER, bytes = st.bytes) }
                    NfcShare.SendStage.DONE -> { endSend(); send = send.with(stage = NearbyProtocol.SendStage.DONE, bytes = send.size) }
                    NfcShare.SendStage.DENIED -> failSend(NearbyProtocol.Failure.DECLINED)
                    NfcShare.SendStage.TIMEOUT -> failSend(NearbyProtocol.Failure.EXPIRED)
                    NfcShare.SendStage.FAILED -> failSend(if (st.error == "hash") NearbyProtocol.Failure.HASH_MISMATCH else NearbyProtocol.Failure.JOIN_CANCELLED)
                    NfcShare.SendStage.CANCELLED -> failSend(NearbyProtocol.Failure.JOIN_CANCELLED)
                    else -> {}
                }
            }
        }
    }

    // ================= receiver =================

    private var peripheral: NearbyPeripheral? = null
    private var rSession: Session? = null
    private var rCtx: Context? = null
    private var rHandoffSeen = false
    private var joinCallback: ConnectivityManager.NetworkCallback? = null
    private var joinPhase = 0               // 0 nothing, 1 joining the hotspot, 2 NfcShare is receiving
    private val nid = NearbyId()
    private val rTimeout = Runnable { if (recv.stage == NearbyProtocol.RecvStage.REQUEST) declineReceive(expired = true) }
    private val rTick = object : Runnable { override fun run() { if (recv.active) { tickRecv(); main.postDelayed(this, 300) } } }

    // switches the reception on (only after the person did it, and with the notification of the service: see NearbyService). false = not started
    fun startReceiving(ctx: Context): Boolean {
        if (receiving) return true
        rCtx = ctx.applicationContext
        val p = NearbyPeripheral(ctx.applicationContext, nid, peripheralListener)
        if (!p.start()) return false
        peripheral = p; receiving = true
        return true
    }

    fun stopReceiving() {
        if (!receiving && peripheral == null) return
        endRecv()
        peripheral?.stop(); peripheral = null
        receiving = false
        recv = RecvState()
    }

    fun acceptReceive() {
        val s = rSession ?: return
        val key = s.key ?: return
        if (recv.stage != NearbyProtocol.RecvStage.REQUEST) return
        main.removeCallbacks(rTimeout)
        peripheral?.send(byteArrayOf(M_ACCEPT) + NearbyCrypto.seal(key, byteArrayOf(1), aad(M_ACCEPT, s)))
        recv = RecvState(NearbyProtocol.RecvStage.JOIN, recv.sender, recv.name, recv.size, recv.code)
    }

    fun declineReceive(expired: Boolean = false) {
        val s = rSession
        val key = s?.key
        if (s != null && key != null && recv.stage == NearbyProtocol.RecvStage.REQUEST && !expired)
            peripheral?.send(byteArrayOf(M_DECLINE) + NearbyCrypto.seal(key, byteArrayOf(1), aad(M_DECLINE, s)))
        endRecv()
        recv = if (expired) RecvState(NearbyProtocol.RecvStage.FAILED, failure = NearbyProtocol.Failure.EXPIRED) else RecvState()
        main.postDelayed({ peripheral?.dropClient() }, 400)      // the answer goes first, then the link closes
    }

    fun cancelReceive() { if (recv.active) { if (NfcShare.recv.active) NfcShare.cancelReceive(); endRecv(); recv = RecvState() } }
    fun dismissReceive() { if (!recv.active) recv = RecvState() }

    private fun failRecv(f: NearbyProtocol.Failure) { endRecv(); recv = RecvState(NearbyProtocol.RecvStage.FAILED, recv.sender, recv.name, recv.size, failure = f) }

    private fun endRecv() {
        main.removeCallbacks(rTimeout); main.removeCallbacks(rTick)
        leaveHotspot()
        rSession = null; rHandoffSeen = false; joinPhase = 0
    }

    private fun leaveHotspot() {
        val app = rCtx ?: return
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { cm.bindProcessToNetwork(null) }
        joinCallback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        joinCallback = null
    }

    private val peripheralListener = object : NearbyPeripheral.Listener {
        override fun onClient(connected: Boolean) {
            if (connected) { endRecv(); recv = RecvState(); return }
            // after the data of the hotspot went over, the bluetooth link is no longer needed
            if (joinPhase == 0 && recv.stage == NearbyProtocol.RecvStage.REQUEST) { endRecv(); recv = RecvState() }
        }

        override fun onMessage(message: ByteArray) {
            when (message.firstOrNull()) {
                M_HELLO_S -> {
                    if (message.size != HELLO_SIZE || rSession != null) return
                    val s = newSession(false)
                    if (!derive(s, message.copyOfRange(1, 66), message.copyOfRange(66, HELLO_SIZE))) { peripheral?.dropClient(); return }
                    rSession = s
                    peripheral?.send(byteArrayOf(M_HELLO_R) + s.myPub + s.myNonce)
                    peripheral?.send(byteArrayOf(M_NAME) + NearbyCrypto.seal(s.key!!, Link.prefs.name.toByteArray(), aad(M_NAME, s)))
                }
                M_REQUEST -> {
                    val s = rSession ?: return
                    val key = s.key ?: return
                    val plain = NearbyCrypto.open(key, message.copyOfRange(1, message.size), aad(M_REQUEST, s)) ?: return
                    val o = runCatching { JSONObject(String(plain)) }.getOrNull() ?: return
                    val size = o.optLong("size", -1)
                    if (size < 0 || !NearbyProtocol.allowedSize(size)) { peripheral?.dropClient(); return }
                    val name = o.optString("name").substringAfterLast('/').filter { !it.isISOControl() }.take(80).ifBlank { "file" }
                    recv = RecvState(NearbyProtocol.RecvStage.REQUEST, o.optString("from").take(40).ifBlank { "?" }, name, size, s.code, System.currentTimeMillis() + NearbyProtocol.REQUEST_MS)
                    main.postDelayed(rTimeout, NearbyProtocol.REQUEST_MS)
                }
                M_HANDOFF -> {
                    val s = rSession ?: return
                    val key = s.key ?: return
                    if (recv.stage != NearbyProtocol.RecvStage.JOIN || rHandoffSeen) return
                    val h = NearbyHandoff.open(key, message.copyOfRange(1, message.size), aad(M_HANDOFF, s)) ?: return failRecv(NearbyProtocol.Failure.JOIN_CANCELLED)
                    rHandoffSeen = true
                    join(h)
                }
            }
        }

        override fun onError(reason: String) {
            if (reason == "bluetooth_off" || reason.startsWith("advertise")) { stopReceiving(); recv = RecvState(NearbyProtocol.RecvStage.FAILED, failure = NearbyProtocol.Failure.BLUETOOTH_OFF) }
        }
    }

    // joins the temporary hotspot of the sender (the system asks the person), then the ticket is used by NfcShare as for a touch
    private fun join(h: NearbyHandoff) {
        val app = rCtx ?: return
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return failRecv(NearbyProtocol.Failure.JOIN_CANCELLED)
        val ticket = NfcShare.Ticket.fromBytes(h.ticket) ?: return failRecv(NearbyProtocol.Failure.JOIN_CANCELLED)
        val spec = runCatching { WifiNetworkSpecifier.Builder().setSsid(h.ssid).setWpa2Passphrase(h.passphrase).build() }.getOrNull()
            ?: return failRecv(NearbyProtocol.Failure.JOIN_CANCELLED)
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec).build()
        joinPhase = 1
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                main.post {
                    if (joinPhase != 1) return@post
                    cm.bindProcessToNetwork(network)
                    joinPhase = 2
                    NfcShare.beginReceive(app, ticket)
                    main.post(rTick)
                }
            }
            override fun onUnavailable() { main.post { if (joinPhase == 1) failRecv(NearbyProtocol.Failure.JOIN_CANCELLED) } }
            override fun onLost(network: Network) { main.post { if (joinPhase == 2 && NfcShare.recv.active.not() && recv.stage == NearbyProtocol.RecvStage.TRANSFER) failRecv(NearbyProtocol.Failure.JOIN_CANCELLED) } }
        }
        joinCallback = cb
        runCatching { cm.requestNetwork(req, cb, main, NearbyProtocol.HOTSPOT_IDLE_MS.toInt()) }.onFailure { failRecv(NearbyProtocol.Failure.JOIN_CANCELLED) }
    }

    // NfcShare asks the person to accept again once connected; here the person already did (the request panel), so it is accepted at once
    private fun tickRecv() {
        val st = NfcShare.recv
        when (st.stage) {
            NfcShare.RecvStage.OFFERED -> NfcShare.acceptReceive()
            NfcShare.RecvStage.RECEIVING ->
                recv = RecvState(NearbyProtocol.RecvStage.TRANSFER, recv.sender, recv.name, recv.size, recv.code, bytes = st.bytes)
            NfcShare.RecvStage.DONE -> { val r = recv; endRecv(); recv = RecvState(NearbyProtocol.RecvStage.DONE, r.sender, st.name.ifBlank { r.name }, r.size, bytes = r.size) }
            NfcShare.RecvStage.DENIED, NfcShare.RecvStage.CANCELLED -> failRecv(NearbyProtocol.Failure.JOIN_CANCELLED)
            NfcShare.RecvStage.FAILED -> failRecv(if (st.error == "hash") NearbyProtocol.Failure.HASH_MISMATCH else NearbyProtocol.Failure.JOIN_CANCELLED)
            else -> {}
        }
    }
}
