package dev.proxylink.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal
import org.json.JSONObject

// ---- sending an image from phone to phone: nfc (or a qr code) carries only a one-time TICKET, the image goes over a TLS connection ----
//
// the sender makes a short-lived TLS server on the local network (Wi-Fi or its own hotspot) with a fresh key that lives only for this
// offer. the ticket holds: the sender address and port, a random one-time token, and the SHA-256 fingerprint of that fresh certificate.
// it reaches the other phone by touching (nfc card emulation, see NfcOfferService) or by the qr code. the other phone connects, pins the
// fingerprint from the ticket (so only the phone it touched is accepted), and proves it holds the token. only then does the sender tell who
// sends and what; the receiver accepts or declines; the image is sent, hashed and confirmed on both sides. either side can cancel, the
// whole offer ends by itself after OFFER_TTL_MS. nfc and the qr code send images; sending to a device nearby (docs/nearby.md) also any file (type "file")
//
// why the local network and not Wi-Fi Direct: no extra permission or pairing dialog on either phone, the same TLS pinning idea as the pc
// link, and the hotspot of the sender (settings > connection) already covers "no shared Wi-Fi". Wi-Fi Direct could be added later as
// one more way to reach the same ticket. limits: a router with client isolation, or phones on different networks, cannot connect (said so)
object NfcShare {
    const val OFFER_TTL_MS = 90_000L
    const val MAX_IMAGE = 100L * 1024 * 1024
    const val QR_PREFIX = "proxylink://s?d="
    private const val TICKET_VERSION = 1
    private const val DECISION_MS = 70L          // seconds the receiving person has to decide
    private const val MAX_FRAME = 8 * 1024

    private val main = Handler(Looper.getMainLooper())
    private val random = SecureRandom()
    private const val KEY_PREFIX = "proxylink_offer_"

    // ---------------- ticket ----------------

    class Ticket(val ip: ByteArray, val port: Int, val token: ByteArray, val fp: ByteArray) {
        // 1 version + 4 address + 2 port + 16 token + 32 fingerprint = 55 bytes: fits one nfc answer and a version 5 qr code
        fun toBytes(): ByteArray = ByteArray(55).also {
            it[0] = TICKET_VERSION.toByte()
            System.arraycopy(ip, 0, it, 1, 4)
            it[5] = (port shr 8).toByte(); it[6] = port.toByte()
            System.arraycopy(token, 0, it, 7, 16)
            System.arraycopy(fp, 0, it, 23, 32)
        }

        fun toQrText(): String = QR_PREFIX + Base64.encodeToString(toBytes(), Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)

        companion object {
            fun fromBytes(b: ByteArray): Ticket? {
                if (b.size != 55 || b[0].toInt() != TICKET_VERSION) return null
                val port = ((b[5].toInt() and 0xFF) shl 8) or (b[6].toInt() and 0xFF)
                if (port !in 1024..65535) return null
                return Ticket(b.copyOfRange(1, 5), port, b.copyOfRange(7, 23), b.copyOfRange(23, 55))
            }

            fun fromQr(text: String): Ticket? {
                if (!text.startsWith(QR_PREFIX)) return null
                val raw = runCatching { Base64.decode(text.removePrefix(QR_PREFIX), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP) }.getOrNull() ?: return null
                return fromBytes(raw)
            }
        }
    }

    // ---------------- observable state ----------------

    enum class SendStage { IDLE, PREPARING, WAITING, SEEN, CONNECTED, SENDING, DONE, DENIED, FAILED, CANCELLED, TIMEOUT, NO_NETWORK, NOT_AN_IMAGE }

    class SendState(
        val stage: SendStage = SendStage.IDLE, val name: String = "", val size: Long = 0, val bytes: Long = 0,
        val receiver: String = "", val qr: String? = null, val expiresAt: Long = 0, val error: String? = null,
    ) {
        val active get() = stage in setOf(SendStage.PREPARING, SendStage.WAITING, SendStage.SEEN, SendStage.CONNECTED, SendStage.SENDING)
    }

    enum class RecvStage { IDLE, CONNECTING, OFFERED, RECEIVING, DONE, DENIED, FAILED, CANCELLED }

    class RecvState(
        val stage: RecvStage = RecvStage.IDLE, val sender: String = "", val name: String = "", val size: Long = 0, val bytes: Long = 0, val error: String? = null,
    ) {
        val active get() = stage in setOf(RecvStage.CONNECTING, RecvStage.OFFERED, RecvStage.RECEIVING)
    }

    var send by mutableStateOf(SendState()); private set
    var recv by mutableStateOf(RecvState()); private set

    // ---------------- sender ----------------

    private class Prepared(val file: File, val name: String, val size: Long, val mime: String, val sha: String, val ownsFile: Boolean, val type: String = "image")

    private class Offer(
        val ticket: Ticket, val server: SSLServerSocket, val alias: String, val prepared: Prepared, val deadline: Long,
    ) {
        @Volatile var closed = false
        @Volatile var served = false
        @Volatile var socket: Socket? = null
    }

    private var offer: Offer? = null
    private val timeoutRunnable = Runnable { endSend(SendStage.TIMEOUT) }

    // the ticket for the nfc answer: given out once, only while the offer waits for the touch
    fun takeTicket(): ByteArray? {
        val o = offer ?: return null
        if (o.closed || o.served || System.currentTimeMillis() > o.deadline) return null
        o.served = true
        main.post { if (offer === o && send.stage == SendStage.WAITING) updSend { withStage(SendStage.SEEN) } }
        return o.ticket.toBytes()
    }

    private fun updSend(f: SendState.() -> SendState) { send = send.f() }

    private fun SendState.withStage(s: SendStage, error: String? = null) = SendState(s, name, size, bytes, receiver, qr, expiresAt, error)
    private fun SendState.copy2(stage: SendStage = this.stage, bytes: Long = this.bytes, receiver: String = this.receiver, error: String? = this.error) =
        SendState(stage, name, size, bytes, receiver, qr, expiresAt, error)

    // starts an offer for the picked image. the image is read once here (copied or optimized, hashed); nothing is sent before the
    // other phone has connected with the ticket and accepted
    // anyFile = false (nfc and the qr code): images only, as before. anyFile = true (sending to a device nearby, docs/nearby.md): any file up to
    // NearbyProtocol.DEFAULT_MAX_BYTES; an image is still optimized as the settings say
    fun beginSend(ctx: Context, uri: Uri, anyFile: Boolean = false) {
        if (send.active) return
        val app = ctx.applicationContext
        send = SendState(SendStage.PREPARING)
        Thread {
            val prepared = prepare(app, uri, anyFile)
            if (prepared == null) { main.post { send = SendState(SendStage.NOT_AN_IMAGE) }; return@Thread }
            val ip = localIpv4()
            if (ip == null) { discard(prepared); main.post { send = SendState(SendStage.NO_NETWORK) }; return@Thread }
            try {
                val alias = KEY_PREFIX + UUID.randomUUID()
                val (server, fp) = openServer(alias)
                val token = ByteArray(16).also { random.nextBytes(it) }
                val ticket = Ticket(ip, server.localPort, token, fp)
                val deadline = System.currentTimeMillis() + OFFER_TTL_MS
                val o = Offer(ticket, server, alias, prepared, deadline)
                main.post {
                    offer = o
                    send = SendState(SendStage.WAITING, prepared.name, prepared.size, 0, "", ticket.toQrText(), deadline)
                    main.postDelayed(timeoutRunnable, OFFER_TTL_MS)
                    Thread { serve(o) }.start()
                }
            } catch (e: Exception) {
                discard(prepared)
                main.post { send = SendState(SendStage.FAILED, error = e.javaClass.simpleName) }
            }
        }.start()
    }

    fun cancelSend() { if (send.active) endSend(SendStage.CANCELLED) }

    fun dismissSend() { if (!send.active) send = SendState() }

    private fun endSend(stage: SendStage, error: String? = null) {
        // the timer of the offer never cuts a connection that is already deciding or sending (those have their own time limits)
        if (stage == SendStage.TIMEOUT && (send.stage == SendStage.CONNECTED || send.stage == SendStage.SENDING)) return
        val o = offer
        main.removeCallbacks(timeoutRunnable)
        if (o != null) {
            o.closed = true
            runCatching { o.server.close() }
            runCatching { o.socket?.close() }          // closing the sockets also ends a transfer that is running
            runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(o.alias) }
            discard(o.prepared)
            offer = null
        }
        if (send.stage in setOf(SendStage.DONE, SendStage.DENIED, SendStage.FAILED, SendStage.CANCELLED, SendStage.TIMEOUT)) return
        send = send.withStage(stage, error)
    }

    private fun discard(p: Prepared) { if (p.ownsFile) runCatching { p.file.delete() } }

    private fun prepare(ctx: Context, uri: Uri, anyFile: Boolean): Prepared? = try {
        val cr = ctx.contentResolver
        val mime = cr.getType(uri).orEmpty().ifBlank { if (anyFile) "application/octet-stream" else "" }
        val isImage = mime.startsWith("image/")
        if (!isImage && !anyFile) null
        else {
            var name = if (isImage) "image" else "file"
            runCatching {
                cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { name = it } }
            }
            val q = ImageOptimizer.Quality.from(Link.prefs.imageQuality)
            val opt = if (isImage && q != ImageOptimizer.Quality.ORIGINAL) ImageOptimizer.optimize(ctx, uri, q) else null
            val limit = if (anyFile) NearbyProtocol.DEFAULT_MAX_BYTES else MAX_IMAGE
            val type = if (isImage) "image" else "file"
            if (opt != null) Prepared(opt.file, opt.name, opt.file.length(), "image/jpeg", hashOf(opt.file), true, type)
            else {
                val dir = File(ctx.cacheDir, "nfcshare").apply { mkdirs() }
                val f = File(dir, UUID.randomUUID().toString())
                val md = MessageDigest.getInstance("SHA-256")
                var total = 0L
                cr.openInputStream(uri)!!.use { input ->
                    f.outputStream().use { out ->
                        val buf = ByteArray(32768)
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            total += n
                            if (total > limit) { throw IOException("too big") }
                            out.write(buf, 0, n); md.update(buf, 0, n)
                        }
                    }
                }
                Prepared(f, name, total, mime, hex(md.digest()), true, type)
            }
        }
    } catch (e: Exception) { null }

    private fun hashOf(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val buf = ByteArray(32768); while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        return hex(md.digest())
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    // the address of this phone on the local network: its Wi-Fi, or its own hotspot. mobile data does not count
    internal fun localIpv4(): ByteArray? {
        val nis = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp && !it.isLoopback && !it.isVirtual }
        fun addr(n: NetworkInterface) = n.inetAddresses.toList().filterIsInstance<Inet4Address>().firstOrNull { it.isSiteLocalAddress }?.address
        return nis.filter { n -> n.name.startsWith("wlan") || n.name.startsWith("ap") || n.name.startsWith("swlan") }.firstNotNullOfOrNull { addr(it) }
            ?: nis.firstNotNullOfOrNull { addr(it) }
    }

    // a TLS server socket with a key made for this offer in the android keystore (the keystore makes the self-signed certificate);
    // the fingerprint of that certificate is what the ticket carries
    private fun openServer(alias: String): Pair<SSLServerSocket, ByteArray> {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        // keys of an offer that never ended (the app was killed) are removed first
        ks.aliases().toList().filter { it.startsWith(KEY_PREFIX) }.forEach { runCatching { ks.deleteEntry(it) } }
        val now = System.currentTimeMillis()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
            initialize(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setCertificateSubject(X500Principal("CN=proxylink offer"))
                    .setCertificateNotBefore(Date(now - 60_000))
                    .setCertificateNotAfter(Date(now + 24 * 3600_000L))
                    .build(),
            )
        }.generateKeyPair()
        val cert = ks.getCertificate(alias) as X509Certificate
        val fp = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, null) }
        val ctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        return (ctx.serverSocketFactory.createServerSocket(0) as SSLServerSocket) to fp
    }

    private fun writeFrame(out: DataOutputStream, o: JSONObject) {
        val b = o.toString().toByteArray(Charsets.UTF_8)
        out.writeInt(b.size); out.write(b); out.flush()
    }

    private fun readFrame(inp: DataInputStream): JSONObject {
        val n = inp.readInt()
        if (n <= 0 || n > MAX_FRAME) throw IOException("bad frame")
        val b = ByteArray(n); inp.readFully(b)
        return JSONObject(String(b, Charsets.UTF_8))
    }

    private class Conn(val inp: DataInputStream, val out: DataOutputStream, val receiver: String)

    // reads the hello of a new connection and checks the one-time token (constant time); null when anything is wrong
    private fun handshake(s: Socket, o: Offer): Conn? = try {
        s.soTimeout = 10_000
        val inp = DataInputStream(BufferedInputStream(s.getInputStream()))
        val out = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
        val hello = readFrame(inp)
        val given = runCatching { Base64.decode(hello.optString("k"), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP) }.getOrNull()
        if (hello.optString("t") != "hello" || given == null || !MessageDigest.isEqual(given, o.ticket.token)) null
        else Conn(inp, out, hello.optString("name").take(40).ifBlank { "?" })
    } catch (e: Exception) { null }

    private fun serve(o: Offer) {
        var wrong = 0
        while (!o.closed) {
            val left = o.deadline - System.currentTimeMillis()
            if (left <= 0) { main.post { if (offer === o) endSend(SendStage.TIMEOUT) }; return }
            val s: Socket = try {
                o.server.soTimeout = minOf(left, 1000L).toInt()
                o.server.accept()
            } catch (e: SocketTimeoutException) { continue } catch (e: IOException) { if (!o.closed) main.post { if (offer === o) endSend(SendStage.FAILED, "server") }; return }

            // before the token is proven, anything that goes wrong only drops this one connection (a stranger or a failed handshake)
            val conn = handshake(s, o)
            if (conn == null) {
                runCatching { s.close() }
                if (++wrong >= 3) { main.post { if (offer === o) endSend(SendStage.FAILED, "token") }; return }
                continue
            }
            val inp = conn.inp
            val out = conn.out
            val receiver = conn.receiver

            // the token is spent: nobody else can connect to this offer
            runCatching { o.server.close() }
            o.socket = s
            main.post { if (offer === o) { main.removeCallbacks(timeoutRunnable); updSend { copy2(stage = SendStage.CONNECTED, receiver = receiver) } } }
            try {
                writeFrame(
                    out,
                    JSONObject().put("t", "meta").put("type", o.prepared.type).put("name", o.prepared.name).put("size", o.prepared.size)
                        .put("mime", o.prepared.mime).put("sha256", o.prepared.sha).put("from", Link.prefs.name),
                )
                s.soTimeout = (DECISION_MS * 1000).toInt()           // time for the person on the other phone to decide
                val answer = readFrame(inp)
                when (answer.optString("t")) {
                    "accept" -> {
                        main.post { if (offer === o) updSend { copy2(stage = SendStage.SENDING, bytes = 0) } }
                        s.soTimeout = 20_000
                        var sent = 0L
                        var last = 0L
                        o.prepared.file.inputStream().use { f ->
                            val buf = ByteArray(32768)
                            while (true) {
                                val n = f.read(buf); if (n < 0) break
                                out.write(buf, 0, n); sent += n
                                val t = System.currentTimeMillis()
                                if (t - last > 120) { last = t; val v = sent; main.post { if (offer === o) updSend { copy2(bytes = v) } } }
                            }
                        }
                        out.flush()
                        val done = readFrame(inp)                      // the receiver checked the hash and saved the image
                        main.post { if (offer === o) endSend(if (done.optBoolean("ok")) SendStage.DONE else SendStage.FAILED, if (done.optBoolean("ok")) null else "hash") }
                    }
                    "deny" -> main.post { if (offer === o) endSend(SendStage.DENIED) }
                    else -> main.post { if (offer === o) endSend(SendStage.FAILED, "protocol") }
                }
            } catch (e: Exception) {
                if (!o.closed) main.post { if (offer === o) endSend(SendStage.FAILED, e.javaClass.simpleName) }
            }
            return
        }
    }

    // ---------------- receiver ----------------

    private val decisions = LinkedBlockingQueue<Boolean>()
    @Volatile private var recvSocket: Socket? = null
    @Volatile private var recvCancelled = false

    private fun updRecv(f: RecvState.() -> RecvState) { recv = recv.f() }
    private fun RecvState.next(stage: RecvStage = this.stage, bytes: Long = this.bytes, error: String? = null) = RecvState(stage, sender, name, size, bytes, error)

    fun acceptReceive() { if (recv.stage == RecvStage.OFFERED) decisions.offer(true) }
    fun declineReceive() { if (recv.stage == RecvStage.OFFERED) decisions.offer(false) }

    // cancel at any step: the connection is closed, a half saved image is deleted
    fun cancelReceive() {
        if (!recv.active) return
        recvCancelled = true
        decisions.offer(false)
        runCatching { recvSocket?.close() }
    }

    fun dismissReceive() { if (!recv.active) recv = RecvState() }

    // the other phone's ticket (read from nfc or a qr code): connect, check the pinned certificate, prove the token, show who sends what
    fun beginReceive(ctx: Context, t: Ticket) {
        if (recv.active) return
        val app = ctx.applicationContext
        recvCancelled = false
        decisions.clear()
        recv = RecvState(RecvStage.CONNECTING)
        Thread { receive(app, t) }.start()
    }

    private fun pinnedContext(fp: ByteArray): SSLContext {
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                if (!MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(chain[0].encoded), fp)) throw CertificateException("pin mismatch")
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        return SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(trust), SecureRandom()) }
    }

    private fun receive(ctx: Context, t: Ticket) {
        var uri: Uri? = null
        val cr = ctx.contentResolver
        try {
            val s = pinnedContext(t.fp).socketFactory.createSocket() as SSLSocket
            recvSocket = s
            s.connect(InetSocketAddress(InetAddress.getByAddress(t.ip), t.port), 8000)
            s.soTimeout = 15_000
            s.startHandshake()
            val inp = DataInputStream(BufferedInputStream(s.getInputStream()))
            val out = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
            writeFrame(out, JSONObject().put("t", "hello").put("k", Base64.encodeToString(t.token, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)).put("name", Link.prefs.name))
            val meta = readFrame(inp)
            val name = safeName(meta.optString("name"))
            val size = meta.optLong("size", -1)
            val mime = meta.optString("mime")
            val sha = meta.optString("sha256").lowercase()
            val sender = meta.optString("from").take(40).ifBlank { "?" }
            // only an image (or, from a device nearby, a file) of a sane size with a proper hash is shown to the user at all
            val type = meta.optString("type")
            val okType = (type == "image" && mime.startsWith("image/") && size in 1..MAX_IMAGE) || (type == "file" && mime.isNotBlank() && size in 1..NearbyProtocol.DEFAULT_MAX_BYTES)
            if (meta.optString("t") != "meta" || !okType || !Regex("[0-9a-f]{64}").matches(sha)) {
                main.post { recv = RecvState(RecvStage.FAILED, error = "offer") }; return
            }
            main.post { recv = RecvState(RecvStage.OFFERED, sender, name, size) }
            val yes = decisions.poll(DECISION_MS, TimeUnit.SECONDS) ?: false
            if (recvCancelled) throw IOException("cancelled")
            if (!yes) {
                runCatching { writeFrame(out, JSONObject().put("t", "deny")) }
                s.close()
                main.post { recv = recv.next(RecvStage.DENIED) }; return
            }
            writeFrame(out, JSONObject().put("t", "accept"))
            main.post { updRecv { next(RecvStage.RECEIVING, 0) } }
            s.soTimeout = 20_000
            // saved like every received file: Download/proxylink, hidden until it is complete and verified
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/proxylink")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val target = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw IOException("storage")
            uri = target
            val saved = runCatching {
                cr.query(target, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: name
            val md = MessageDigest.getInstance("SHA-256")
            var got = 0L
            var last = 0L
            cr.openOutputStream(target)!!.use { o ->
                val buf = ByteArray(32768)
                while (got < size) {
                    val n = inp.read(buf, 0, minOf(buf.size.toLong(), size - got).toInt())
                    if (n < 0) throw EOFException()
                    o.write(buf, 0, n); md.update(buf, 0, n); got += n
                    val now = System.currentTimeMillis()
                    if (now - last > 120) { last = now; val v = got; main.post { updRecv { next(bytes = v) } } }
                }
            }
            val ok = MessageDigest.isEqual(hex(md.digest()).toByteArray(), sha.toByteArray())
            if (ok) {
                cr.update(target, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                runCatching { writeFrame(out, JSONObject().put("t", "done").put("ok", true)) }
                main.post {
                    History.add(Item("file", saved, sender, uri = target.toString(), dir = "in", size = size, mime = mime))
                    recv = RecvState(RecvStage.DONE, sender, saved, size, size)
                }
            } else {
                runCatching { cr.delete(target, null, null) }
                runCatching { writeFrame(out, JSONObject().put("t", "done").put("ok", false)) }
                main.post { recv = recv.next(RecvStage.FAILED, error = "hash") }
            }
            runCatching { s.close() }
        } catch (e: Exception) {
            uri?.let { u -> runCatching { cr.delete(u, null, null) } }           // nothing half saved stays
            main.post {
                if (recv.stage == RecvStage.DONE || recv.stage == RecvStage.DENIED) return@post
                recv = if (recvCancelled) recv.next(RecvStage.CANCELLED) else recv.next(RecvStage.FAILED, error = e.javaClass.simpleName)
            }
        } finally {
            recvSocket = null
        }
    }

    // the name comes from another phone: no path parts, no control characters, limited length
    private fun safeName(raw: String): String {
        val n = raw.substringAfterLast('/').substringAfterLast('\\').filter { !it.isISOControl() }.trim().take(80)
        return n.ifBlank { "image" }
    }
}
