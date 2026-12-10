package dev.proxylink.core

import java.security.MessageDigest

// the short code both phones show while they pair (design: FEATURE_PLAN.md, "přímé spojení telefon-telefon"). 6 digits from SHA-256 over the
// identity fingerprint of the phone that made the offer, the one of the phone that joined and the one-time token of the ticket. every part has
// a 2 byte length in front, so the parts cannot be shifted into each other. the offering phone is always first, so both sides get the same
// digits. the code only confirms that both people see the same thing; the pinned fingerprint and the one-time token are the real protection
object PairCode {
    const val DIGITS = 6

    fun of(offerFp: ByteArray, joinFp: ByteArray, token: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        for (part in listOf(offerFp, joinFp, token)) {
            require(part.size <= 0xFFFF) { "part too long" }
            md.update(((part.size shr 8) and 0xFF).toByte())
            md.update((part.size and 0xFF).toByte())
            md.update(part)
        }
        val h = md.digest()
        val n = ((h[0].toLong() and 0xFF) shl 24) or ((h[1].toLong() and 0xFF) shl 16) or ((h[2].toLong() and 0xFF) shl 8) or (h[3].toLong() and 0xFF)
        return (n % 1_000_000L).toString().padStart(DIGITS, '0')
    }

    // the code typed or compared by the user, in constant time
    fun same(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
}
