package dev.proxylink.ui.theme

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// tests of the plain-Kotlin parser of schema 2 (no device needed). they cover the file as a whole: which keys exist in which schema,
// the fields and their limits, the inheritance of glass_button, the refusals and the readability check
class ThemeSchema2Test {
    private fun top(json: String) = ThemeSchema2.readTop(JSONObject(json))

    private fun refused(block: () -> Unit): SchemaRefuse {
        try { block() } catch (e: SchemaRefuse) { return e }
        fail("the file should have been refused")
        throw IllegalStateException()
    }

    private val base = """"name":"x","dark":{},"light":{}"""

    // ---- backward compatibility ----

    @Test fun schema1_isUnchanged() {
        val t = top("""{"schema":1,$base,"corners":"soft","density":"compact"}""")
        assertEquals(1, t.schema); assertNull(t.effects)
    }

    @Test fun fileWithoutSchema_isSchema1() {
        val t = top("""{$base}""")
        assertEquals(1, t.schema); assertNull(t.effects)
    }

    @Test fun sectionsAreUnknownKeys_inSchema1_andWithoutSchema() {
        for (sec in listOf("motion", "glass_frame", "glass_button", "controls", "gradient")) {
            assertEquals(sec, refused { top("""{"schema":1,$base,"$sec":{}}""") }.args[0])
            assertEquals(sec, refused { top("""{$base,"$sec":{}}""") }.args[0])
        }
    }

    @Test fun schema1_orderOfChecks_unknownKeyBeforeSchemaNumber() {
        assertEquals("key", refused { top("""{"schema":3,"nonsense":1}""") }.key)
        assertEquals("schema", refused { top("""{"schema":3,$base}""") }.key)
    }

    @Test fun schemaNumber_mustBeAnIntegerOneOrTwo() {
        for (bad in listOf("3", "0", "\"2\"", "2.5", "null", "true")) assertEquals("schema", refused { top("""{"schema":$bad,$base}""") }.key)
        assertEquals("schema", refused { top("""{"schema":1.0,$base}""") }.key)
    }

    // ---- schema 2: minimal and full ----

    @Test fun schema2_minimal_hasNoSections() {
        val e = top("""{"schema":2,$base}""").effects
        assertNotNull(e); assertEquals(EffectsDoc(), e)
    }

    @Test fun schema2_emptySectionsAreAllowedAndKeepEveryDefault() {
        val e = top("""{"schema":2,$base,"motion":{},"glass_frame":{},"glass_button":{},"controls":{},"gradient":{}}""").effects!!
        assertEquals(MotionDoc(), e.motion); assertEquals(GlassDoc(), e.frame); assertEquals(GlassDoc(), e.button)
        assertEquals(ControlsDoc(), e.controls); assertEquals(GradientDoc(), e.gradient)
    }

    private val full = """{"schema":2,$base,
        "motion":{"enabled":false,"durationMs":220,"pressGrow":0.5,"bounce":0.2,"easing":"decelerate"},
        "glass_frame":{"blurDp":20,"opacity":0.6,"tint":0.2,"border":0.5,"highlight":0.25,"quality":"simple"},
        "glass_button":{"blurDp":8,"opacity":0.7,"tint":0.1,"border":0.4,"highlight":0.5},
        "controls":{"sliderHeightDp":36,"sliderTicks":false,"switchHeightDp":28},
        "gradient":{"angle":120,"intensity":0.1,"dark":["#112233","#445566"],"light":["#AABBCC","#DDEEFF","#102030"]}}"""

    @Test fun schema2_full_readsEveryField() {
        val e = top(full).effects!!
        assertEquals(MotionDoc(false, 220, 0.5, 0.2, "decelerate"), e.motion)
        assertEquals(GlassDoc(20.0, 0.6, 0.2, 0.5, 0.25, "simple"), e.frame)
        assertEquals(GlassDoc(8.0, 0.7, 0.1, 0.4, 0.5, null), e.button)
        assertEquals(ControlsDoc(36.0, false, 28.0), e.controls)
        assertEquals(GradientDoc(120.0, 0.1, listOf(0xFF112233.toInt(), 0xFF445566.toInt()), listOf(0xFFAABBCC.toInt(), 0xFFDDEEFF.toInt(), 0xFF102030.toInt())), e.gradient)
    }

    @Test fun schema2_storedAndReadAgain_isTheSameDocument() {
        val e = top(full).effects!!
        val out = JSONObject().put("schema", 2).put("name", "x").put("dark", JSONObject()).put("light", JSONObject())
        ThemeSchema2.writeEffects(e, out)
        assertEquals(e, ThemeSchema2.readTop(JSONObject(out.toString())).effects)
    }

    @Test fun storedThemeWithBoundaryValues_stillReads() {
        // 0.3 and 0.95 written as doubles must read back inside their limits (this is why the document keeps doubles, not floats)
        val e = top("""{"schema":2,$base,"motion":{"bounce":0.3},"glass_frame":{"opacity":0.95,"tint":0.5}}""").effects!!
        val out = JSONObject().put("schema", 2).put("name", "x").put("dark", JSONObject()).put("light", JSONObject())
        ThemeSchema2.writeEffects(e, out)
        assertEquals(e, ThemeSchema2.readTop(JSONObject(out.toString())).effects)
    }

    // ---- inheritance of glass_button ----

    @Test fun button_takesMissingFieldsFromFrame_thenFromTheDefaults() {
        val frame = GlassDoc(blurDp = 20.0, opacity = 0.6, tint = 0.2, border = 0.5, highlight = 0.25, quality = "off")
        val button = GlassDoc(opacity = 0.9, border = 0.1)
        val r = button.inheritFrom(frame)
        assertEquals(GlassDoc(20.0, 0.9, 0.2, 0.1, 0.25, null), r)            // own value wins, the rest from the frame, quality never
        assertEquals(GlassDoc(), GlassDoc().inheritFrom(null))                  // nowhere: null = the default of the app
        assertEquals(GlassDoc(opacity = 0.9), GlassDoc(opacity = 0.9).inheritFrom(null))
    }

    @Test fun absentButtonSection_followsTheFrame() {
        val e = top("""{"schema":2,$base,"glass_frame":{"opacity":0.7}}""").effects!!
        assertNull(e.button)
        assertEquals(0.7, (e.button ?: GlassDoc()).inheritFrom(e.frame).opacity!!, 0.0)
    }

    @Test fun nothingIsInheritedFromAnythingOutsideTheFile() {
        // a file with only motion says nothing about glass: every glass field stays null, so the defaults of the app apply
        val e = top("""{"schema":2,$base,"motion":{"enabled":true}}""").effects!!
        assertNull(e.frame); assertNull(e.button)
        assertEquals(GlassDoc(), (e.button ?: GlassDoc()).inheritFrom(e.frame))
    }

    @Test fun button_hasNoQualityKey() {
        assertEquals("glass_button.quality", refused { top("""{"schema":2,$base,"glass_button":{"quality":"off"}}""") }.args[0])
    }

    // ---- unknown keys, wrong types ----

    @Test fun unknownKeys_areRefused() {
        assertEquals("extra", refused { top("""{"schema":2,$base,"extra":1}""") }.args[0])
        assertEquals("motion.speed", refused { top("""{"schema":2,$base,"motion":{"speed":1}}""") }.args[0])
        assertEquals("glass_frame.blur", refused { top("""{"schema":2,$base,"glass_frame":{"blur":1}}""") }.args[0])
        assertEquals("controls.x", refused { top("""{"schema":2,$base,"controls":{"x":1}}""") }.args[0])
        assertEquals("gradient.colors", refused { top("""{"schema":2,$base,"gradient":{"colors":[]}}""") }.args[0])
    }

    @Test fun wrongTypes_areRefused_andNameTheField() {
        val cases = mapOf(
            """"motion":{"enabled":"true"}""" to "motion.enabled",
            """"motion":{"enabled":1}""" to "motion.enabled",
            """"motion":{"durationMs":"180"}""" to "motion.durationMs",
            """"motion":{"durationMs":180.5}""" to "motion.durationMs",
            """"motion":{"pressGrow":"1"}""" to "motion.pressGrow",
            """"motion":{"bounce":null}""" to "motion.bounce",
            """"glass_frame":{"opacity":[0.5]}""" to "glass_frame.opacity",
            """"glass_button":{"tint":{"a":1}}""" to "glass_button.tint",
            """"controls":{"sliderTicks":"yes"}""" to "controls.sliderTicks",
            """"controls":{"sliderHeightDp":true}""" to "controls.sliderHeightDp",
            """"gradient":{"angle":"160"}""" to "gradient.angle",
            """"gradient":{"dark":"#112233"}""" to "gradient.dark",
        )
        for ((frag, field) in cases) {
            val r = refused { top("""{"schema":2,$base,$frag}""") }
            assertEquals(frag, "type", r.key); assertEquals(frag, field, r.args[0])
        }
    }

    @Test fun sectionsMustBeObjects() {
        for (sec in listOf("motion", "glass_frame", "glass_button", "controls", "gradient")) {
            for (bad in listOf("1", "\"x\"", "[]", "null", "true")) {
                val r = refused { top("""{"schema":2,$base,"$sec":$bad}""") }
                assertEquals("type", r.key); assertEquals(sec, r.args[0])
            }
        }
    }

    @Test fun options_mustBeOneOfTheAllowedValues() {
        assertEquals("motion.easing", refused { top("""{"schema":2,$base,"motion":{"easing":"bounce"}}""") }.args[0])
        assertEquals("glass_frame.quality", refused { top("""{"schema":2,$base,"glass_frame":{"quality":"max"}}""") }.args[0])
        assertEquals("option", refused { top("""{"schema":2,$base,"motion":{"easing":5}}""") }.key)
        for (e in ThemeSchema2.EASINGS) top("""{"schema":2,$base,"motion":{"easing":"$e"}}""")
        for (q in ThemeSchema2.QUALITIES) top("""{"schema":2,$base,"glass_frame":{"quality":"$q"}}""")
    }

    @Test fun gradientColors_needTwoOrThree_inTheRightForm() {
        assertEquals("count", refused { top("""{"schema":2,$base,"gradient":{"dark":["#112233"]}}""") }.key)
        assertEquals("count", refused { top("""{"schema":2,$base,"gradient":{"dark":["#111111","#222222","#333333","#444444"]}}""") }.key)
        assertEquals("count", refused { top("""{"schema":2,$base,"gradient":{"light":[]}}""") }.key)
        for (bad in listOf("\"112233\"", "\"#12345\"", "\"#1234567\"", "\"#GG0000\"", "\"red\"", "17", "null")) {
            val r = refused { top("""{"schema":2,$base,"gradient":{"dark":["#112233",$bad]}}""") }
            assertEquals(bad, "color", r.key); assertEquals("gradient.dark[1]", r.args[0])
        }
    }

    // ---- limits: the edge is allowed, just beyond it is refused, nothing is clamped ----

    private val limits = listOf(
        Triple("motion", "durationMs", 60.0 to 400.0), Triple("motion", "pressGrow", 0.0 to 1.0), Triple("motion", "bounce", 0.0 to 0.3),
        Triple("glass_frame", "blurDp", 0.0 to 40.0), Triple("glass_frame", "opacity", 0.2 to 0.95), Triple("glass_frame", "tint", 0.0 to 0.5),
        Triple("glass_frame", "border", 0.0 to 1.0), Triple("glass_frame", "highlight", 0.0 to 1.0),
        Triple("glass_button", "blurDp", 0.0 to 40.0), Triple("glass_button", "opacity", 0.2 to 0.95), Triple("glass_button", "tint", 0.0 to 0.5),
        Triple("glass_button", "border", 0.0 to 1.0), Triple("glass_button", "highlight", 0.0 to 1.0),
        Triple("controls", "sliderHeightDp", 24.0 to 44.0), Triple("controls", "switchHeightDp", 24.0 to 36.0),
        Triple("gradient", "angle", 0.0 to 360.0), Triple("gradient", "intensity", 0.02 to 0.4),
    )

    private fun lit(d: Double) = if (d == Math.floor(d)) d.toLong().toString() else d.toString()

    @Test fun limits_edgesAreAccepted() {
        for ((sec, key, r) in limits) {
            for (v in listOf(r.first, r.second)) top("""{"schema":2,$base,"$sec":{"$key":${lit(v)}}}""")
        }
    }

    @Test fun limits_justOutsideIsRefused_withTheLimitsInTheMessage() {
        for ((sec, key, r) in limits) {
            val step = if (key == "durationMs") 1.0 else 0.001
            for (v in listOf(r.first - step, r.second + step)) {
                val e = refused { top("""{"schema":2,$base,"$sec":{"$key":${lit(v)}}}""") }
                assertEquals("$sec.$key $v", "range", e.key)
                assertEquals("$sec.$key", e.args[0]); assertEquals(lit(r.first), e.args[2]); assertEquals(lit(r.second), e.args[3])
            }
        }
    }

    @Test fun limits_farOutsideAndNegativeAreRefused() {
        for (frag in listOf(""""motion":{"durationMs":0}""", """"motion":{"durationMs":-180}""", """"motion":{"durationMs":100000}""",
            """"glass_frame":{"opacity":1.5}""", """"glass_frame":{"opacity":-1}""", """"glass_frame":{"blurDp":1e9}""", """"gradient":{"angle":-1}""",
            """"gradient":{"angle":361}""", """"gradient":{"intensity":0}""", """"gradient":{"intensity":1}""")) {
            assertEquals(frag, "range", refused { top("""{"schema":2,$base,$frag}""") }.key)
        }
    }

    // ---- the size and the text of a file ----

    @Test fun size_overTheLimitIsRefused() {
        ThemeSchema2.checkSize("x".repeat(ThemeSchema2.MAX_BYTES))
        val e = refused { ThemeSchema2.checkSize("x".repeat(ThemeSchema2.MAX_BYTES + 1)) }
        assertEquals("big", e.key); assertEquals("16", e.args[0])
    }

    @Test fun text_thatIsNotJsonIsRefused_andABomIsTolerated() {
        assertEquals("json", refused { ThemeSchema2.json("{nope") }.key)
        assertEquals("json", refused { ThemeSchema2.json("[1,2]") }.key)
        assertEquals("json", refused { ThemeSchema2.json("") }.key)
        assertNotNull(ThemeSchema2.json("\uFEFF{\"schema\":2}"))
    }

    // ---- readability ----

    private val dark = Variant(0xFF111827.toInt(), 0xFF1F2937.toInt(), 0xFFF9FAFB.toInt(), 0xFFB4BCC8.toInt(), 0xFF22C55E.toInt(), 0xFF8294AB.toInt())
    private val light = Variant(0xFFF9FAFB.toInt(), 0xFFFFFFFF.toInt(), 0xFF111827.toInt(), 0xFF4B5563.toInt(), 0xFF166534.toInt(), 0xFF6B7280.toInt())
    private val defaults = GlassDefaults(0.5, 0.10, 1.0)

    private fun readability(json: String) =
        ThemeSchema2.checkReadability(top(json).effects!!, dark, light, 0.15, defaults)

    @Test fun readability_aFileWithoutGradientOrGlassIsNotChecked() {
        readability("""{"schema":2,$base,"motion":{"enabled":false},"controls":{"sliderTicks":false}}""")
        readability("""{"schema":2,$base,"gradient":{"angle":90}}""")
    }

    @Test fun readability_aCalmGradientAndDefaultGlassPass() {
        readability("""{"schema":2,$base,"gradient":{"dark":["#22C55E","#38BDF8"],"light":["#22C55E","#38BDF8"],"intensity":0.1}}""")
        readability("""{"schema":2,$base,"glass_frame":{"opacity":0.6},"glass_button":{"opacity":0.7}}""")
    }

    @Test fun readability_restatingTheDefaultsPasses() {
        readability("""{"schema":2,$base,"glass_frame":{"blurDp":16,"opacity":0.5,"tint":0.1,"border":1,"highlight":1,"quality":"auto"},"motion":{"enabled":true,"durationMs":180,"pressGrow":1,"bounce":0,"easing":"standard"}}""")
    }

    @Test fun readability_aGradientThatWashesOutTheText_isRefusedInTheVariantItBelongsTo() {
        val d = refused { readability("""{"schema":2,$base,"gradient":{"dark":["#FFFFFF","#FFFFFF"],"intensity":0.4}}""") }
        assertEquals("readability", d.key); assertTrue(d.args[0].startsWith("dark.")); assertEquals("gradient", d.args[2])
        // colors for the light variant only, no intensity in the file: the dark variant is not touched
        readability("""{"schema":2,$base,"gradient":{"dark":["#FFFFFF","#FFFFFF"]}}""")
        val l = refused { readability("""{"schema":2,$base,"gradient":{"light":["#000000","#000000"]}}""") }
        assertTrue(l.args[0].startsWith("light.")); assertEquals("gradient", l.args[2])
    }

    @Test fun readability_gradientBetweenTheStopsIsChecked_notOnlyTheStops() {
        // the middle of a three color gradient is mixed by half; a bright middle color is found even when the ends are calm
        val e = refused {
            readability("""{"schema":2,$base,"gradient":{"dark":["#112233","#FFFFFF","#112233"],"intensity":0.4}}""")
        }
        assertEquals("readability", e.key)
    }

    @Test fun readability_anIntensityAloneChecksTheAccentGradient() {
        // no colors in the file, but a strong intensity: the gradient the user can pick (from the accent) is checked at that intensity
        val bright = Variant(0xFF111827.toInt(), 0xFF1F2937.toInt(), 0xFFF9FAFB.toInt(), 0xFFB4BCC8.toInt(), 0xFFFFFFFF.toInt(), 0xFF8294AB.toInt())
        val e = refused { ThemeSchema2.checkReadability(top("""{"schema":2,$base,"gradient":{"intensity":0.4}}""").effects!!, bright, light, 0.15, defaults) }
        assertEquals("readability", e.key)
    }

    @Test fun readability_aThinTintedGlassIsRefused_withTheSectionNamed() {
        // glass_button is made see-through and strongly tinted while the frame is fine: the button section is named
        val e = refused { readability("""{"schema":2,$base,"glass_frame":{"opacity":0.6},"glass_button":{"opacity":0.2,"tint":0.5}}""") }
        assertEquals("readability", e.key); assertEquals("glass_button", e.args[2])
    }

    @Test fun readability_buttonInheritsTheFrameInTheCheck() {
        // only the frame is thin and tinted; the button says nothing, so it inherits that and is the first to fail
        val e = refused { readability("""{"schema":2,$base,"glass_frame":{"opacity":0.2,"tint":0.5}}""") }
        assertEquals("glass_button", e.args[2])
        // a button that sets its own sturdy values passes; then the frame itself is what is refused
        val f = refused { readability("""{"schema":2,$base,"glass_frame":{"opacity":0.2,"tint":0.5},"glass_button":{"opacity":0.9,"tint":0.0}}""") }
        assertEquals("glass_frame", f.args[2])
    }

    @Test fun readability_messageCarriesTheRatioAndTheNeededValue() {
        val e = refused { readability("""{"schema":2,$base,"gradient":{"dark":["#FFFFFF","#FFFFFF"],"intensity":0.4}}""") }
        assertEquals(4, e.args.size)
        assertTrue(e.args[1].toDouble() < e.args[3].toDouble())
        assertTrue(e.args[3] == "4.55" || e.args[3] == "3.05")
    }

    @Test fun readability_oklabMixMatchesTheEnds_andContrastMatchesKnownValues() {
        assertEquals(0xFF000000.toInt(), Rgb.oklabMix(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.0))
        assertEquals(0xFFFFFFFF.toInt(), Rgb.oklabMix(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 1.0))
        assertEquals(21.0, Rgb.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.001)
        assertEquals(1.0, Rgb.contrast(0xFF808080.toInt(), 0xFF808080.toInt()), 0.0)
    }

    // the example of docs/sample-theme-2.json (a copy: keep it equal to the file) is accepted, and so is its readability in both variants
    private val sample = """{
  "schema": 2,
  "name": "Sunset glass",
  "corners": "default",
  "density": "default",
  "dark": {
    "background": "#14100F",
    "surface": "#1E1816",
    "text": "#F5ECE8",
    "icons": "#C9B8B0",
    "accent": "#FB923C",
    "logoTile": "#1E1816",
    "logoLine": "#FB923C",
    "border": "#8A7770"
  },
  "light": {
    "background": "#FBF5F1",
    "surface": "#FFFFFF",
    "text": "#2A1B15",
    "icons": "#5E4A41",
    "accent": "#9A4407",
    "logoTile": "#2A1B15",
    "logoLine": "#FB923C",
    "border": "#7A655B"
  },
  "motion": { "enabled": true, "durationMs": 200, "pressGrow": 0.8, "bounce": 0.1, "easing": "decelerate" },
  "glass_frame": { "blurDp": 18, "opacity": 0.55, "tint": 0.12, "border": 0.8, "highlight": 0.6, "quality": "auto" },
  "glass_button": { "opacity": 0.6, "highlight": 0.8 },
  "controls": { "sliderHeightDp": 34, "sliderTicks": true, "switchHeightDp": 30 },
  "gradient": { "angle": 150, "intensity": 0.08, "dark": ["#FB923C", "#7C3AED"], "light": ["#FDBA74", "#C4B5FD"] }
}
"""

    @Test fun docsSample_isAcceptedAndReadable() {
        val e = top(sample).effects!!
        assertEquals(0.6, e.button!!.opacity!!, 0.0); assertNull(e.button!!.blurDp)
        val sunsetDark = Variant(0xFF14100F.toInt(), 0xFF1E1816.toInt(), 0xFFF5ECE8.toInt(), 0xFFC9B8B0.toInt(), 0xFFFB923C.toInt(), 0xFF8A7770.toInt())
        val sunsetLight = Variant(0xFFFBF5F1.toInt(), 0xFFFFFFFF.toInt(), 0xFF2A1B15.toInt(), 0xFF5E4A41.toInt(), 0xFF9A4407.toInt(), 0xFF7A655B.toInt())
        ThemeSchema2.checkReadability(e, sunsetDark, sunsetLight, 0.15, defaults)
    }
}
