package dev.proxylink.core

// a message over a bluetooth characteristic is cut into pieces that fit one write (the size depends on what the two phones agree on). every piece
// has one byte in front: 1 = the last piece of the message, 0 = more follows. no android classes, so it is tested on a computer
object NearbyFrames {
    const val MAX_MESSAGE = 4096
    const val MIN_PIECE = 20 // the smallest write the standard guarantees (23 minus the 3 bytes of the header)

    // the pieces of one message; each piece is at most `piece` bytes long including the byte in front
    fun cut(message: ByteArray, piece: Int): List<ByteArray> {
        require(message.size in 1..MAX_MESSAGE) { "bad message size" }
        val data = maxOf(piece, MIN_PIECE) - 1
        val out = ArrayList<ByteArray>()
        var i = 0
        while (i < message.size) {
            val n = minOf(data, message.size - i)
            val last = i + n >= message.size
            out.add(byteArrayOf(if (last) 1 else 0) + message.copyOfRange(i, i + n))
            i += n
        }
        return out
    }

    // puts the pieces together again; a message that grows over the limit or a broken piece resets it (feed then returns null and fails is counted)
    class Joiner {
        private var buf = ByteArray(0)
        var fails = 0; private set

        fun feed(piece: ByteArray): ByteArray? {
            if (piece.size < 2 || (piece[0].toInt() != 0 && piece[0].toInt() != 1)) { reset(); fails++; return null }
            if (buf.size + piece.size - 1 > MAX_MESSAGE) { reset(); fails++; return null }
            buf += piece.copyOfRange(1, piece.size)
            if (piece[0].toInt() != 1) return null
            val done = buf
            reset()
            return done
        }

        fun reset() { buf = ByteArray(0) }
    }
}
