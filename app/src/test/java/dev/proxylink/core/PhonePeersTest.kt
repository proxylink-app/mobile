package dev.proxylink.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhonePeersTest {
    private fun id(c: Char) = c.toString().repeat(64)
    private fun peer(c: Char, name: String = "phone $c", kind: String = "phone", t: Long = 5) = PhonePeer(id(c), name, kind, t)

    @Test fun roundTrip() {
        val l = listOf(peer('a'), peer('b', kind = "tablet", t = 9))
        assertEquals(l, PhonePeers.parse(PhonePeers.format(l)))
    }
    @Test fun damagedLinesAreSkipped() {
        val text = listOf(
            "${id('a')}\tphone\t5\tgood",
            "${id('B')}\tphone\t5\tupper case id",
            "short\tphone\t5\tshort id",
            "${id('c')}\tpc\t5\tnot a phone",
            "${id('d')}\tphone\tx\tbad time",
            "${id('e')}\tphone\t-1\tnegative time",
            "${id('a')}\tphone\t6\tduplicate",
            "no tabs at all",
        ).joinToString("\n")
        val out = PhonePeers.parse(text)
        assertEquals(listOf(id('a')), out.map { it.id }); assertEquals("good", out[0].name)
    }
    @Test fun nameIsCleaned() {
        assertEquals("ab", PhonePeers.cleanName("a\tb\n"))
        assertEquals("?", PhonePeers.cleanName(" \t "))
        assertEquals(40, PhonePeers.cleanName("x".repeat(100)).length)
        // a name with a tab or a line break cannot add a second device
        val l = PhonePeers.add(emptyList(), PhonePeer(id('a'), "n\n${id('b')}\tphone\t1\tevil", "phone", 1))!!
        assertEquals(1, PhonePeers.parse(PhonePeers.format(l)).size)
    }
    @Test fun addRenewsSameId() {
        val l = PhonePeers.add(listOf(peer('a'), peer('b')), peer('a', name = "new", t = 7))!!
        assertEquals(listOf(id('a'), id('b')), l.map { it.id }); assertEquals("new", l[0].name); assertEquals(7L, l[0].pairedAt)
    }
    @Test fun addRejectsInvalid() {
        assertNull(PhonePeers.add(emptyList(), PhonePeer("x", "n", "phone", 1)))
        assertNull(PhonePeers.add(emptyList(), peer('a', kind = "pc")))
    }
    @Test fun fullListDropsNothing() {
        val full = (0 until PhonePeers.MAX).map { PhonePeer(it.toString(16).padStart(64, '0'), "n$it", "phone", 1) }
        assertNull(PhonePeers.add(full, peer('f')))
        assertNotNull(PhonePeers.add(full, full[3].copy(name = "renamed")))
        assertEquals(PhonePeers.MAX, PhonePeers.parse(PhonePeers.format(full)).size)
    }
    @Test fun removeAndFind() {
        val l = listOf(peer('a'), peer('b'))
        assertEquals(listOf(id('b')), PhonePeers.remove(l, id('a')).map { it.id })
        assertEquals(id('b'), PhonePeers.find(l, ByteArray(32) { 0xbb.toByte() })?.id)
        assertNull(PhonePeers.find(l, ByteArray(32) { 0xcc.toByte() }))
        assertTrue(PhonePeers.isId(id('0')) && !PhonePeers.isId(id('g')))
    }
}
