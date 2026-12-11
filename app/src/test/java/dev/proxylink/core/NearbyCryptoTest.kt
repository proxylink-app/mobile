package dev.proxylink.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyCryptoTest {
    private val sp = byteArrayOf(4) + ByteArray(64) { it.toByte() }
    private val rp = byteArrayOf(4) + ByteArray(64) { (it + 64).toByte() }
    private val sn = ByteArray(16) { 1 }
    private val rn = ByteArray(16) { 2 }
    private val secret = ByteArray(32) { it.toByte() }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    // the expected values were made by a separate python implementation of the same steps (hashlib, hmac)
    @Test fun sessionKeyKnownValue() =
        assertEquals("ada4e5f6bd982d53e5dce586d825b1be95b339b079485a76c450d394bcd1c16a", hex(NearbyCrypto.sessionKey(secret, sp, rp, sn, rn)))
    @Test fun codeKnownValue() = assertEquals("002064", NearbyCrypto.code(sp, rp, sn, rn))
    @Test fun codeOrderMatters() = assertEquals("191805", NearbyCrypto.code(rp, sp, sn, rn))
    @Test fun codeNonceOrderMatters() = assertEquals("325956", NearbyCrypto.code(sp, rp, rn, sn))
    @Test fun codeIsSixDigits() {
        for (i in 0 until 200) {
            val c = NearbyCrypto.code(sp, rp, ByteArray(16) { i.toByte() }, rn)
            assertEquals(NearbyCrypto.CODE_DIGITS, c.length); assertTrue(c.all { it in '0'..'9' })
        }
    }
    @Test fun sameCompares() { assertTrue(NearbyCrypto.same("123456", "123456")); assertFalse(NearbyCrypto.same("123456", "123457")) }

    @Test fun bothSidesGetTheSameSecretAndKey() {
        val a = NearbyCrypto.newKeyPair(); val b = NearbyCrypto.newKeyPair()
        val ap = NearbyCrypto.publicBytes(a.public); val bp = NearbyCrypto.publicBytes(b.public)
        assertEquals(65, ap.size); assertEquals(4, ap[0].toInt())
        val sa = NearbyCrypto.sharedSecret(a.private, NearbyCrypto.publicFromBytes(bp)!!)
        val sb = NearbyCrypto.sharedSecret(b.private, NearbyCrypto.publicFromBytes(ap)!!)
        assertArrayEquals(sa, sb)
        val ka = NearbyCrypto.sessionKey(sa, ap, bp, sn, rn); val kb = NearbyCrypto.sessionKey(sb, ap, bp, sn, rn)
        assertArrayEquals(ka, kb); assertEquals(32, ka.size)
        assertEquals(NearbyCrypto.code(ap, bp, sn, rn), NearbyCrypto.code(ap, bp, sn, rn))
    }

    @Test fun anotherPairGetsAnotherKey() {
        val a = NearbyCrypto.newKeyPair(); val b = NearbyCrypto.newKeyPair(); val c = NearbyCrypto.newKeyPair()
        val ap = NearbyCrypto.publicBytes(a.public); val bp = NearbyCrypto.publicBytes(b.public)
        val s1 = NearbyCrypto.sharedSecret(a.private, b.public); val s2 = NearbyCrypto.sharedSecret(a.private, c.public)
        assertFalse(s1.contentEquals(s2))
        assertFalse(NearbyCrypto.sessionKey(s1, ap, bp, sn, rn).contentEquals(NearbyCrypto.sessionKey(s1, ap, bp, rn, sn)))
    }

    @Test fun badPublicKeysAreRefused() {
        assertNull(NearbyCrypto.publicFromBytes(ByteArray(64)))
        assertNull(NearbyCrypto.publicFromBytes(byteArrayOf(2) + ByteArray(64)))
        assertNull(NearbyCrypto.publicFromBytes(byteArrayOf(4) + ByteArray(64) { 1 })) // not a point of the curve
        assertNotNull(NearbyCrypto.publicFromBytes(NearbyCrypto.publicBytes(NearbyCrypto.newKeyPair().public)))
    }

    @Test fun sealAndOpen() {
        val key = ByteArray(32) { 7 }; val aad = "transfer-1".toByteArray(); val plain = "network pass".toByteArray()
        val sealed = NearbyCrypto.seal(key, plain, aad)
        assertEquals(12 + plain.size + 16, sealed.size)
        assertArrayEquals(plain, NearbyCrypto.open(key, sealed, aad))
        assertFalse(sealed.contentEquals(NearbyCrypto.seal(key, plain, aad))) // a fresh nonce each time
    }

    @Test fun openFailsOnAnyChange() {
        val key = ByteArray(32) { 7 }; val aad = "a".toByteArray()
        val sealed = NearbyCrypto.seal(key, "x".toByteArray(), aad)
        assertNull(NearbyCrypto.open(ByteArray(32) { 8 }, sealed, aad))
        assertNull(NearbyCrypto.open(key, sealed, "b".toByteArray()))
        val bent = sealed.copyOf(); bent[bent.size - 1] = (bent[bent.size - 1].toInt() xor 1).toByte()
        assertNull(NearbyCrypto.open(key, bent, aad))
        assertNull(NearbyCrypto.open(key, ByteArray(5), aad))
    }

    @Test fun nonceIsRandomAndSized() {
        val a = NearbyCrypto.newNonce(); val b = NearbyCrypto.newNonce()
        assertEquals(NearbyCrypto.NONCE_BYTES, a.size); assertNotEquals(hex(a), hex(b))
    }
}
