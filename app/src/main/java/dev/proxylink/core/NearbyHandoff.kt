package dev.proxylink.core

// what the sender gives the receiver over bluetooth once the two people have confirmed the code (docs/nearby.md, points 6 and 7): the name and
// password of the temporary hotspot and the one-time ticket of the TLS server (NfcShare.Ticket, 55 bytes). it goes only sealed with the session
// key (NearbyCrypto), so a stranger who listens to bluetooth learns nothing. no android classes here, so it is tested on a computer
class NearbyHandoff(val ssid: String, val passphrase: String, val ticket: ByteArray) {
    // 1 version, 1 + ssid, 1 + passphrase, 55 ticket
    fun toBytes(): ByteArray {
        val s = ssid.toByteArray(Charsets.UTF_8)
        val p = passphrase.toByteArray(Charsets.UTF_8)
        require(valid(s, p, ticket)) { "bad handoff" }
        return byteArrayOf(VERSION.toByte(), s.size.toByte()) + s + byteArrayOf(p.size.toByte()) + p + ticket
    }

    fun seal(key: ByteArray, aad: ByteArray): ByteArray = NearbyCrypto.seal(key, toBytes(), aad)

    companion object {
        const val VERSION = 1
        const val TICKET_BYTES = 55
        const val MAX_SSID = 32          // bytes, as the Wi-Fi standard says
        const val MIN_PASS = 8           // characters of a WPA2 password
        const val MAX_PASS = 63

        private fun valid(s: ByteArray, p: ByteArray, ticket: ByteArray) =
            s.size in 1..MAX_SSID && p.size in MIN_PASS..MAX_PASS && ticket.size == TICKET_BYTES

        // null when anything does not fit: a wrong version, a wrong length, bytes left over or missing
        fun fromBytes(b: ByteArray): NearbyHandoff? {
            if (b.size < 2 || b[0].toInt() != VERSION) return null
            val sl = b[1].toInt() and 0xFF
            var i = 2
            if (b.size < i + sl + 1) return null
            val s = b.copyOfRange(i, i + sl); i += sl
            val pl = b[i].toInt() and 0xFF; i++
            if (b.size != i + pl + TICKET_BYTES) return null
            val p = b.copyOfRange(i, i + pl); i += pl
            val t = b.copyOfRange(i, i + TICKET_BYTES)
            if (!valid(s, p, t)) return null
            return NearbyHandoff(String(s, Charsets.UTF_8), String(p, Charsets.UTF_8), t)
        }

        fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray): NearbyHandoff? =
            NearbyCrypto.open(key, sealed, aad)?.let { fromBytes(it) }
    }
}
