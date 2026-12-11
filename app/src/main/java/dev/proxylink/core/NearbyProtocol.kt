package dev.proxylink.core

// the stages and the limits of sending to a device nearby (docs/nearby.md, points 4, 5, 8 and 10). only the description, nothing here starts
// bluetooth, a hotspot or a server
object NearbyProtocol {
    const val SCAN_MS = 15_000L              // the search for devices
    const val REQUEST_MS = 70_000L           // the request waits for the receiver
    const val HOTSPOT_IDLE_MS = 90_000L      // the hotspot without a connection
    const val DEFAULT_MAX_BYTES = 2L * 1024 * 1024 * 1024

    // the sender, in the order of the document
    enum class SendStage { PICK, SEARCH, LIST, CONNECTING, VERIFY, REQUEST, HOTSPOT, TRANSFER, DONE, FAILED }

    // the receiver: the bottom panel of the incoming request, then the join and the transfer
    enum class RecvStage { IDLE, REQUEST, JOIN, TRANSFER, DONE, FAILED }

    // why it ended badly; each one has its own text (the texts of point 9)
    enum class Failure {
        BLUETOOTH_OFF, PERMISSION, NOTHING_FOUND, DECLINED, EXPIRED, HOTSPOT_FAILED, JOIN_CANCELLED, HASH_MISMATCH, CODE_MISMATCH, TOO_BIG,
    }

    fun allowedSize(size: Long, limit: Long = DEFAULT_MAX_BYTES): Boolean = size in 0..limit
}
