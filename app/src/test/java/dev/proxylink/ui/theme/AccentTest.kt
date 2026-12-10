package dev.proxylink.ui.theme

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

// the accent of the black-and-white theme: the default is none, an unknown key falls back, the offer is exactly the four colors of the spec (no red)
class AccentTest {
    @Test fun defaultsAndFallbacks() {
        assertEquals(AccentMode.NONE, AccentMode.from("none"))
        assertEquals(AccentMode.NONE, AccentMode.from("garbage"))
        assertEquals(AccentColor.GREEN, AccentColor.from("garbage"))
    }

    @Test fun offerIsTheFourColorsOfTheSpec() {
        val hex = AccentColor.entries.map { String.format("%06X", it.color.toArgb() and 0xFFFFFF) }
        assertEquals(listOf("22C55E", "F59E0B", "3B82F6", "A855F7"), hex)
    }
}
