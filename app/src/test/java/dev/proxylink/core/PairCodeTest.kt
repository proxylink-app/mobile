package dev.proxylink.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PairCodeTest {
    private val offer = ByteArray(32) { 1 }
    private val join = ByteArray(32) { 2 }
    private val token = ByteArray(16) { 3 }

    // the expected values were made by a separate python implementation of the same steps (hashlib), so both sides of the link can agree
    @Test fun knownValue() = assertEquals("777229", PairCode.of(offer, join, token))
    @Test fun orderMatters() = assertEquals("893445", PairCode.of(join, offer, token))
    @Test fun tokenChangesCode() = assertEquals("714470", PairCode.of(offer, join, ByteArray(16) { 4 }))
    @Test fun alwaysSixDigits() {
        for (i in 0 until 300) {
            val c = PairCode.of(ByteArray(32) { i.toByte() }, join, token)
            assertEquals(PairCode.DIGITS, c.length); assertTrue(c.all { it in '0'..'9' })
        }
    }
    @Test fun partsCannotBeShifted() = assertNotEquals(PairCode.of(ByteArray(2), ByteArray(3), token), PairCode.of(ByteArray(3), ByteArray(2), token))
    @Test fun sameCompares() { assertTrue(PairCode.same("123456", "123456")); assertFalse(PairCode.same("123456", "123457")); assertFalse(PairCode.same("12345", "123456")) }
}
