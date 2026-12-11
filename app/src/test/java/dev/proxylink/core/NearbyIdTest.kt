package dev.proxylink.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NearbyIdTest {
    private var t = 1_000_000L
    private var n = 0
    private val id = NearbyId(now = { t }, fresh = { ByteArray(NearbyId.SIZE) { (++n).toByte() } })

    @Test fun staysTheSameInsideThePeriod() {
        val a = id.current()
        t += NearbyId.PERIOD_MS - 1
        assertArrayEquals(a, id.current())
        assertEquals(1, n / NearbyId.SIZE)
    }

    @Test fun changesAfterThePeriod() {
        val a = id.current()
        t += NearbyId.PERIOD_MS
        assertFalse(a.contentEquals(id.current()))
    }

    @Test fun changesWhenTheClockGoesBack() {
        val a = id.current()
        t -= 5_000
        assertFalse(a.contentEquals(id.current()))
    }

    @Test fun clearMakesANewOne() {
        val a = id.current(); id.clear()
        assertFalse(a.contentEquals(id.current()))
    }

    @Test fun periodIsFifteenMinutes() = assertEquals(900_000L, NearbyId.PERIOD_MS)
}
