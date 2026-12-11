package dev.proxylink.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class NearbyHandoffTest {
    private val ticket = ByteArray(55) { (it + 1).toByte() }
    private val key = ByteArray(32) { 9 }
    private val aad = "transfer-1".toByteArray()
    private fun make() = NearbyHandoff("DIRECT-xy-ProxyLink", "k7Gp2mQx9Rwz", ticket)

    @Test fun bytesRoundTrip() {
        val back = NearbyHandoff.fromBytes(make().toBytes())!!
        assertEquals("DIRECT-xy-ProxyLink", back.ssid); assertEquals("k7Gp2mQx9Rwz", back.passphrase); assertArrayEquals(ticket, back.ticket)
    }

    @Test fun sealedRoundTrip() {
        val back = NearbyHandoff.open(key, make().seal(key, aad), aad)!!
        assertEquals("DIRECT-xy-ProxyLink", back.ssid); assertArrayEquals(ticket, back.ticket)
    }

    @Test fun anotherKeyOrAadOrChangeGivesNothing() {
        val sealed = make().seal(key, aad)
        assertNull(NearbyHandoff.open(ByteArray(32) { 1 }, sealed, aad))
        assertNull(NearbyHandoff.open(key, sealed, "x".toByteArray()))
        val bent = sealed.copyOf(); bent[20] = (bent[20].toInt() xor 1).toByte()
        assertNull(NearbyHandoff.open(key, bent, aad))
    }

    @Test fun refusesWhatDoesNotFit() {
        val ok = make().toBytes()
        assertNull(NearbyHandoff.fromBytes(ok.copyOf(ok.size - 1)))
        assertNull(NearbyHandoff.fromBytes(ok + byteArrayOf(0)))
        assertNull(NearbyHandoff.fromBytes(byteArrayOf(2) + ok.copyOfRange(1, ok.size)))
        assertNull(NearbyHandoff.fromBytes(ByteArray(0)))
        assertNull(NearbyHandoff.fromBytes(byteArrayOf(1, 0, 0)))
    }

    @Test fun refusesToMakeABadOne() {
        assertThrows(IllegalArgumentException::class.java) { NearbyHandoff("", "k7Gp2mQx9Rwz", ticket).toBytes() }
        assertThrows(IllegalArgumentException::class.java) { NearbyHandoff("a".repeat(33), "k7Gp2mQx9Rwz", ticket).toBytes() }
        assertThrows(IllegalArgumentException::class.java) { NearbyHandoff("net", "short", ticket).toBytes() }
        assertThrows(IllegalArgumentException::class.java) { NearbyHandoff("net", "k7Gp2mQx9Rwz", ByteArray(54)).toBytes() }
        assertNotNull(NearbyHandoff("a".repeat(32), "p".repeat(63), ticket).toBytes())
    }
}
