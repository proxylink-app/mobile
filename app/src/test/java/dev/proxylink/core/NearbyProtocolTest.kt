package dev.proxylink.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyProtocolTest {
    @Test fun limitsAreThoseOfTheDocument() {
        assertEquals(15_000L, NearbyProtocol.SCAN_MS); assertEquals(70_000L, NearbyProtocol.REQUEST_MS); assertEquals(90_000L, NearbyProtocol.HOTSPOT_IDLE_MS)
    }
    @Test fun sizeLimit() {
        assertTrue(NearbyProtocol.allowedSize(0)); assertTrue(NearbyProtocol.allowedSize(NearbyProtocol.DEFAULT_MAX_BYTES))
        assertFalse(NearbyProtocol.allowedSize(NearbyProtocol.DEFAULT_MAX_BYTES + 1)); assertFalse(NearbyProtocol.allowedSize(-1))
        assertTrue(NearbyProtocol.allowedSize(10, limit = 10)); assertFalse(NearbyProtocol.allowedSize(11, limit = 10))
    }
    @Test fun senderHasTheStatesOfTheDocumentAndConnecting() = assertEquals(10, NearbyProtocol.SendStage.entries.size)
}
