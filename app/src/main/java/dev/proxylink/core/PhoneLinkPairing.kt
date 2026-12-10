package dev.proxylink.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.Base64
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

// who is on the other end of a pairing: the fingerprint of its identity certificate, its name and its kind ("phone" or "tablet")
class PairPeer(val fp: ByteArray, val name: String, val kind: String)

// the pairing of two phones over the ticket (design: FEATURE_PLAN.md). the phone that SHOWS the qr code runs [offer], the phone that scans it
// runs [join]. both are blocking, so they run on a worker thread, and they hold no state of their own.
//   1. TLS: the joiner pins the fingerprint from the ticket (that is the identity of the offering phone), the offering phone requires a client
//      certificate (that is the identity of the joiner, proved by the handshake itself, not just claimed)
//   2. the joiner shows the one-time token; the offering phone answers with its name and kind. three wrong tries end the offer
//   3. both compute the same 6 digit code (PairCode) and show it; each person says yes or no. the answers cross
//   4. only when BOTH said yes the other side is returned (the caller stores it); anything else returns null and nothing is kept
// the messages are a few UTF strings, each framed by the java data stream (length first), 2 byte length cap per string
object PhoneLinkPairing {
    const val DECISION_MS = 70_000L
    private const val HELLO = "PROXYLINK-PAIR-1"
    private const val HANDSHAKE_MS = 10_000
    private const val MAX_WRONG = 3
    private val KINDS = setOf("phone", "tablet")

    private class Io(val s: SSLSocket) {
        val inp = DataInputStream(BufferedInputStream(s.inputStream))
        val out = DataOutputStream(BufferedOutputStream(s.outputStream))
        fun send(vararg parts: String) { parts.forEach { out.writeUTF(it) }; out.flush() }
    }

    private fun tokenText(token: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(token)

    // the phone that shows the code. [register] gets every socket so that a cancel can close it; [closed] says the offer was ended from outside;
    // [onCode] shows the code and the name of the other phone; [decide] blocks until the person answers (or the time is up) and tells yes or no
    fun offer(
        server: SSLServerSocket, token: ByteArray, own: PairPeer, deadline: Long,
        closed: () -> Boolean, register: (Closeable) -> Unit, onCode: (String, String) -> Unit, decide: () -> Boolean,
    ): PairPeer? {
        server.needClientAuth = true
        var wrong = 0
        while (!closed()) {
            val left = deadline - System.currentTimeMillis()
            if (left <= 0) return null
            val s = try {
                server.soTimeout = minOf(left, 1000L).toInt()
                server.accept() as SSLSocket
            } catch (e: SocketTimeoutException) { continue } catch (e: IOException) { return null }
            PhoneLinkTls.harden(s)
            register(s)
            val io = Io(s)
            val peer = try { greet(io, token, own) } catch (e: Exception) { null }
            if (peer == null) {
                runCatching { s.close() }
                if (++wrong >= MAX_WRONG) return null
                continue
            }
            // the token is spent: nobody else can use this offer
            runCatching { server.close() }
            return try { if (confirm(io, PairCode.of(own.fp, peer.fp, token), peer.name, onCode, decide)) peer else null } catch (e: Exception) { null } finally { runCatching { s.close() } }
        }
        return null
    }

    private fun greet(io: Io, token: ByteArray, own: PairPeer): PairPeer? {
        io.s.soTimeout = HANDSHAKE_MS
        io.s.startHandshake()
        val joinerFp = PhoneLinkTls.peerFingerprint(io.s)
        if (io.inp.readUTF() != HELLO) return null
        val given = io.inp.readUTF()
        val name = io.inp.readUTF()
        val kind = io.inp.readUTF()
        if (!MessageDigest.isEqual(given.toByteArray(), tokenText(token).toByteArray()) || kind !in KINDS) return null
        io.send("OK", own.name, own.kind)
        return PairPeer(joinerFp, PhonePeers.cleanName(name), kind)
    }

    // the phone that scanned the code. [factory] is made by PhoneLinkTls.clientContext with the fingerprint of the ticket
    fun join(
        factory: SSLSocketFactory, ip: ByteArray, port: Int, serverFp: ByteArray, token: ByteArray, own: PairPeer,
        register: (Closeable) -> Unit, onCode: (String, String) -> Unit, decide: () -> Boolean,
    ): PairPeer? {
        val s = factory.createSocket() as SSLSocket
        register(s)
        return try {
            PhoneLinkTls.harden(s)
            s.connect(InetSocketAddress(InetAddress.getByAddress(ip), port), HANDSHAKE_MS)
            s.soTimeout = HANDSHAKE_MS
            s.startHandshake()
            val io = Io(s)
            io.send(HELLO, tokenText(token), own.name, own.kind)
            if (io.inp.readUTF() != "OK") return null
            val name = io.inp.readUTF()
            val kind = io.inp.readUTF()
            if (kind !in KINDS) return null
            val peerName = PhonePeers.cleanName(name)
            if (confirm(io, PairCode.of(serverFp, own.fp, token), peerName, onCode, decide)) PairPeer(serverFp, peerName, kind) else null
        } catch (e: Exception) { null } finally { runCatching { s.close() } }
    }

    // both sides show the same code, both people answer, the answers cross
    private fun confirm(io: Io, code: String, peerName: String, onCode: (String, String) -> Unit, decide: () -> Boolean): Boolean {
        onCode(code, peerName)
        io.s.soTimeout = (DECISION_MS + 10_000L).toInt()
        val mine = decide()
        io.send(if (mine) "YES" else "NO")
        val theirs = io.inp.readUTF()
        return mine && theirs == "YES"
    }
}
