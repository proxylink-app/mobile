package dev.proxylink.core

import java.security.SecureRandom

// the short identifier a phone advertises while it receives nearby (docs/nearby.md, point 3): random, a new one every 15 minutes, no name and no
// fingerprint, so a passer-by cannot follow the phone. the clock and the random source are given, so the rotation can be tested
class NearbyId(
    private val now: () -> Long = System::currentTimeMillis,
    private val fresh: () -> ByteArray = { ByteArray(SIZE).also { SecureRandom().nextBytes(it) } },
) {
    private var id: ByteArray? = null
    private var since = 0L

    // the identifier for now; the same one until the period is over
    @Synchronized
    fun current(): ByteArray {
        val t = now()
        val cur = id
        if (cur == null || t - since >= PERIOD_MS || t < since) { id = fresh(); since = t }
        return id!!.copyOf()
    }

    // forgets the identifier (the reception was switched off)
    @Synchronized
    fun clear() { id = null; since = 0L }

    companion object {
        const val SIZE = 8
        const val PERIOD_MS = 15 * 60 * 1000L
    }
}
