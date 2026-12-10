package dev.proxylink.ui.theme

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// the built-in themes of the redesign 3.0.0: the values of the spec are in place and the text keeps its contrast (the edges of the spec are
// the author's values and are not checked for 3:1 here)
class ThemeContrastTest {
    private fun hex(c: androidx.compose.ui.graphics.Color) = String.format("%06X", c.toArgb() and 0xFFFFFF)

    private fun check(name: String, s: SpojColors) {
        assertTrue("$name text on bg", spojContrast(s.text, s.bg) >= 4.5f)
        assertTrue("$name text on card", spojContrast(s.text, s.card) >= 4.5f)
        assertTrue("$name text2 on card", spojContrast(s.text2, s.card) >= 4.5f)
        assertTrue("$name label on accent", spojContrast(s.onAccent, s.accent) >= 4.5f)
    }

    @Test fun builtInTextContrast() {
        check("brand dark", SpojBuiltIn.dark)
        check("brand light", SpojBuiltIn.light)
        check("mono dark", SpojBuiltIn.monoDark)
        // mono light is derived from the Material default scheme (TODO in Palette.kt)
        val m = Palettes.mono.light.scheme
        check("mono light", deriveSpojColors(m, false))
    }

    @Test fun specValuesOfBrand() {
        assertEquals("111827", hex(SpojBuiltIn.dark.bg)); assertEquals("1F2937", hex(SpojBuiltIn.dark.card))
        assertEquals("374151", hex(SpojBuiltIn.dark.outline)); assertEquals("4B5563", hex(SpojBuiltIn.dark.outlineStrong))
        assertEquals("FBBF24", hex(SpojBuiltIn.dark.warning)); assertEquals("1F2937", hex(SpojBuiltIn.dark.disabledFill)); assertEquals("4B5563", hex(SpojBuiltIn.dark.disabledText))
        assertEquals("F9FAFB", hex(SpojBuiltIn.light.bg)); assertEquals("F3F4F6", hex(SpojBuiltIn.light.card)); assertEquals("FFFFFF", hex(SpojBuiltIn.light.raised))
        assertEquals("111827", hex(SpojBuiltIn.light.onAccent)); assertEquals("B45309", hex(SpojBuiltIn.light.warning))
        assertEquals("4ADE80", hex(Palettes.brand.dark.success)); assertEquals("15803D", hex(Palettes.brand.light.success))
    }

    @Test fun specValuesOfMono() {
        assertEquals("000000", hex(SpojBuiltIn.monoDark.bg)); assertEquals("171717", hex(SpojBuiltIn.monoDark.card))
        assertEquals("FAFAFA", hex(SpojBuiltIn.monoDark.accent)); assertEquals("0A0A0A", hex(SpojBuiltIn.monoDark.onAccent))
        assertEquals("A3A3A3", hex(SpojBuiltIn.monoDark.warning)); assertEquals("A3A3A3", hex(SpojBuiltIn.monoDark.info))
    }

    @Test fun onlyTwoBuiltInThemes() { assertEquals(listOf("brand", "mono"), Palettes.all.map { it.name }) }
}
