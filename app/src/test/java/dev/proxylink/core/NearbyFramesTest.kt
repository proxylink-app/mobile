package dev.proxylink.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyFramesTest {
    private fun join(pieces: List<ByteArray>): ByteArray? {
        val j = NearbyFrames.Joiner(); var r: ByteArray? = null
        for (p in pieces) r = j.feed(p)
        return r
    }

    @Test fun oneSmallMessageIsOnePiece() {
        val m = ByteArray(10) { it.toByte() }
        val p = NearbyFrames.cut(m, 100)
        assertEquals(1, p.size); assertEquals(1, p[0][0].toInt()); assertArrayEquals(m, join(p))
    }

    @Test fun aLongMessageGoesInPiecesAndBack() {
        val m = ByteArray(1000) { (it * 7).toByte() }
        for (size in listOf(20, 23, 100, 182, 517)) {
            val p = NearbyFrames.cut(m, size)
            assertTrue(p.all { it.size <= maxOf(size, NearbyFrames.MIN_PIECE) })
            assertTrue(p.dropLast(1).all { it[0].toInt() == 0 }); assertEquals(1, p.last()[0].toInt())
            assertArrayEquals(m, join(p))
        }
    }

    @Test fun theSizeOnTheEdge() {
        val m = ByteArray(19) { 5 }                                   // 19 data bytes + 1 byte in front = exactly 20
        assertEquals(1, NearbyFrames.cut(m, 20).size)
        assertEquals(2, NearbyFrames.cut(ByteArray(20) { 5 }, 20).size)
    }

    @Test fun twoMessagesOneAfterAnother() {
        val j = NearbyFrames.Joiner()
        val a = byteArrayOf(1, 2, 3); val b = ByteArray(60) { 9 }
        var got: ByteArray? = null
        for (p in NearbyFrames.cut(a, 20)) got = j.feed(p)
        assertArrayEquals(a, got)
        for (p in NearbyFrames.cut(b, 20)) got = j.feed(p)
        assertArrayEquals(b, got)
    }

    @Test fun brokenPiecesAreDropped() {
        val j = NearbyFrames.Joiner()
        assertNull(j.feed(ByteArray(0))); assertNull(j.feed(byteArrayOf(1))); assertNull(j.feed(byteArrayOf(7, 1, 2)))
        assertEquals(3, j.fails)
    }

    @Test fun tooLongMessageIsDropped() {
        val j = NearbyFrames.Joiner()
        var r: ByteArray? = null
        repeat(300) { r = j.feed(byteArrayOf(0) + ByteArray(19)) }       // never ends
        assertNull(r); assertTrue(j.fails > 0)
    }

    @Test fun emptyOrHugeMessageIsRefused() {
        var bad = 0
        try { NearbyFrames.cut(ByteArray(0), 20) } catch (e: IllegalArgumentException) { bad++ }
        try { NearbyFrames.cut(ByteArray(NearbyFrames.MAX_MESSAGE + 1), 20) } catch (e: IllegalArgumentException) { bad++ }
        assertEquals(2, bad)
    }
}
