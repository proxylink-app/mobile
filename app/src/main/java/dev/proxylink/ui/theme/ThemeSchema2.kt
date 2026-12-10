package dev.proxylink.ui.theme

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// Schema 2 of a theme file: the optional sections motion, glass_frame, glass_button, controls and gradient (see docs/theme-schema.md).
// This file is plain Kotlin on purpose: it knows nothing of Android or Compose, so the whole of it can be tested on a computer without a
// device. It parses and checks; CustomThemes.kt turns the result into the app's own settings (MotionSpec, GlassSpec and the others), and
// the defaults of every missing field are those of that code, never the values of the theme that was active before.
//
// Rules: a file is taken whole or refused whole. The first problem found stops the import and names the field. Nothing is clamped,
// rounded or skipped silently, and nothing is applied before the whole file has been checked.

// a problem in a file: a key that CustomThemes turns into a message, and the arguments of it
class SchemaRefuse(val key: String, val args: List<String> = emptyList()) : Exception(key)

private fun refuse(key: String, vararg args: String): Nothing = throw SchemaRefuse(key, args.toList())

// every field of a section is optional; null = not in the file
data class MotionDoc(
    val enabled: Boolean? = null, val durationMs: Int? = null, val pressGrow: Double? = null, val bounce: Double? = null, val easing: String? = null,
)

data class GlassDoc(
    val blurDp: Double? = null, val opacity: Double? = null, val tint: Double? = null, val border: Double? = null,
    val highlight: Double? = null, val quality: String? = null,
) {
    // glass_button: a field that is not in the button section is the one of glass_frame (if that has it), otherwise null = the default of the app.
    // the quality belongs to the frame section only (it is one setting for the whole glass), so it is never inherited here
    fun inheritFrom(frame: GlassDoc?) = GlassDoc(
        blurDp ?: frame?.blurDp, opacity ?: frame?.opacity, tint ?: frame?.tint, border ?: frame?.border, highlight ?: frame?.highlight, null,
    )
}

data class ControlsDoc(val sliderHeightDp: Double? = null, val sliderTicks: Boolean? = null, val switchHeightDp: Double? = null)

// colors are opaque 0xFFRRGGBB
data class GradientDoc(val angle: Double? = null, val intensity: Double? = null, val dark: List<Int>? = null, val light: List<Int>? = null)

data class EffectsDoc(
    val motion: MotionDoc? = null, val frame: GlassDoc? = null, val button: GlassDoc? = null,
    val controls: ControlsDoc? = null, val gradient: GradientDoc? = null,
)

// the colors of one variant that the readability check needs (opaque 0xFFRRGGBB)
class Variant(val background: Int, val surface: Int, val text: Int, val icons: Int, val accent: Int, val border: Int)

// the defaults the app uses for the glass fields that matter to the check (they come from GlassSpec, not from here)
class GlassDefaults(val opacity: Double, val tint: Double, val highlight: Double)

object ThemeSchema2 {
    const val MAX_BYTES = 16 * 1024

    private val BASE_KEYS = setOf("schema", "name", "corners", "density", "dark", "light")
    private val EFFECT_KEYS = setOf("motion", "glass_button", "glass_frame", "controls", "gradient")
    private val HEX = Regex("^#[0-9A-Fa-f]{6}$")

    val EASINGS = listOf("standard", "decelerate", "linear")
    val QUALITIES = listOf("auto", "simple", "off")

    // the limits of every field (inclusive). the same numbers are in docs/theme-schema.md
    const val DURATION_MIN = 60; const val DURATION_MAX = 400
    const val GROW_MIN = 0.0; const val GROW_MAX = 1.0
    const val BOUNCE_MIN = 0.0; const val BOUNCE_MAX = 0.3
    const val BLUR_MIN = 0.0; const val BLUR_MAX = 40.0
    const val OPACITY_MIN = 0.2; const val OPACITY_MAX = 0.95
    const val TINT_MIN = 0.0; const val TINT_MAX = 0.5
    const val UNIT_MIN = 0.0; const val UNIT_MAX = 1.0       // border and highlight
    const val SLIDER_MIN = 24.0; const val SLIDER_MAX = 44.0
    const val SWITCH_MIN = 24.0; const val SWITCH_MAX = 36.0
    const val ANGLE_MIN = 0.0; const val ANGLE_MAX = 360.0
    const val INTENSITY_MIN = 0.02; const val INTENSITY_MAX = 0.4

    // ---- the text of a file ----

    fun checkSize(text: String, maxBytes: Int = MAX_BYTES) {
        if (text.length > maxBytes) refuse("big", (maxBytes / 1024).toString())
    }

    fun json(text: String): JSONObject = try { JSONObject(text.trimStart('\uFEFF')) } catch (e: JSONException) { refuse("json") }

    // ---- the top level: which schema, which keys are allowed, the effect sections of schema 2 ----

    class Top(val schema: Int, val effects: EffectsDoc?)

    // the keys of the sections exist only in schema 2: in a file without "schema" (that is schema 1) or with schema 1 they are unknown keys.
    // the order of the checks of schema 1 files is unchanged (unknown key first, then the schema number)
    fun readTop(o: JSONObject): Top {
        val tentative = if (isInt(o.opt("schema"), 2)) 2 else 1
        val allowed = if (tentative == 2) BASE_KEYS + EFFECT_KEYS else BASE_KEYS
        o.keys().forEach { if (it !in allowed) refuse("key", it) }
        if (o.has("schema")) {
            val s = o.opt("schema")
            if (!isInt(s, 1) && !isInt(s, 2)) refuse("schema")
        }
        return Top(tentative, if (tentative == 2) parseEffects(o) else null)
    }

    private fun isInt(v: Any?, n: Int) = (v is Int && v == n) || (v is Long && v == n.toLong())

    // ---- the sections ----

    fun parseEffects(o: JSONObject): EffectsDoc = EffectsDoc(
        motion = section(o, "motion")?.let { s ->
            only(s, "motion", setOf("enabled", "durationMs", "pressGrow", "bounce", "easing"))
            MotionDoc(
                bool(s, "motion", "enabled"), int(s, "motion", "durationMs", DURATION_MIN, DURATION_MAX),
                num(s, "motion", "pressGrow", GROW_MIN, GROW_MAX), num(s, "motion", "bounce", BOUNCE_MIN, BOUNCE_MAX),
                option(s, "motion", "easing", EASINGS),
            )
        },
        frame = section(o, "glass_frame")?.let { glass(it, "glass_frame", true) },
        button = section(o, "glass_button")?.let { glass(it, "glass_button", false) },
        controls = section(o, "controls")?.let { s ->
            only(s, "controls", setOf("sliderHeightDp", "sliderTicks", "switchHeightDp"))
            ControlsDoc(
                num(s, "controls", "sliderHeightDp", SLIDER_MIN, SLIDER_MAX), bool(s, "controls", "sliderTicks"),
                num(s, "controls", "switchHeightDp", SWITCH_MIN, SWITCH_MAX),
            )
        },
        gradient = section(o, "gradient")?.let { s ->
            only(s, "gradient", setOf("angle", "intensity", "dark", "light"))
            GradientDoc(
                num(s, "gradient", "angle", ANGLE_MIN, ANGLE_MAX), num(s, "gradient", "intensity", INTENSITY_MIN, INTENSITY_MAX),
                colors(s, "gradient", "dark"), colors(s, "gradient", "light"),
            )
        },
    )

    private fun glass(s: JSONObject, path: String, withQuality: Boolean): GlassDoc {
        only(s, path, if (withQuality) setOf("blurDp", "opacity", "tint", "border", "highlight", "quality") else setOf("blurDp", "opacity", "tint", "border", "highlight"))
        return GlassDoc(
            num(s, path, "blurDp", BLUR_MIN, BLUR_MAX), num(s, path, "opacity", OPACITY_MIN, OPACITY_MAX), num(s, path, "tint", TINT_MIN, TINT_MAX),
            num(s, path, "border", UNIT_MIN, UNIT_MAX), num(s, path, "highlight", UNIT_MIN, UNIT_MAX),
            if (withQuality) option(s, path, "quality", QUALITIES) else null,
        )
    }

    private fun section(o: JSONObject, key: String): JSONObject? {
        if (!o.has(key)) return null
        return o.opt(key) as? JSONObject ?: refuse("type", key, "object")
    }

    private fun only(s: JSONObject, path: String, allowed: Set<String>) {
        s.keys().forEach { if (it !in allowed) refuse("key", "$path.$it") }
    }

    private fun shown(d: Double) = if (d == Math.floor(d) && Math.abs(d) < 1e9) d.toLong().toString() else d.toString()

    private fun num(s: JSONObject, path: String, k: String, min: Double, max: Double): Double? {
        if (!s.has(k)) return null
        val v = s.opt(k) as? Number ?: refuse("type", "$path.$k", "number")
        val d = v.toDouble()
        if (!d.isFinite() || d < min || d > max) refuse("range", "$path.$k", shown(d), shown(min), shown(max))
        return d
    }

    private fun int(s: JSONObject, path: String, k: String, min: Int, max: Int): Int? {
        if (!s.has(k)) return null
        val v = s.opt(k) as? Number ?: refuse("type", "$path.$k", "integer")
        val d = v.toDouble()
        if (!d.isFinite() || d != Math.floor(d)) refuse("type", "$path.$k", "integer")
        if (d < min || d > max) refuse("range", "$path.$k", shown(d), min.toString(), max.toString())
        return d.toInt()
    }

    private fun bool(s: JSONObject, path: String, k: String): Boolean? {
        if (!s.has(k)) return null
        return s.opt(k) as? Boolean ?: refuse("type", "$path.$k", "true / false")
    }

    private fun option(s: JSONObject, path: String, k: String, allowed: List<String>): String? {
        if (!s.has(k)) return null
        val v = s.opt(k) as? String
        if (v == null || v !in allowed) refuse("option", "$path.$k")
        return v
    }

    private fun colors(s: JSONObject, path: String, k: String): List<Int>? {
        if (!s.has(k)) return null
        val a = s.opt(k) as? JSONArray ?: refuse("type", "$path.$k", "list of colors")
        if (a.length() < 2 || a.length() > 3) refuse("count", "$path.$k")
        return (0 until a.length()).map { i ->
            val raw = a.opt(i)
            if (raw !is String || !HEX.matches(raw)) refuse("color", "$path.$k[$i]", raw.toString().take(40))
            0xFF000000.toInt() or raw.substring(1).toInt(16)
        }
    }

    // ---- writing a stored theme back (only the fields that were in the file, so a stored theme reads again as the same file) ----

    fun writeEffects(d: EffectsDoc, into: JSONObject) {
        fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)
        d.motion?.let { m ->
            into.put("motion", JSONObject().apply {
                m.enabled?.let { put("enabled", it) }; m.durationMs?.let { put("durationMs", it) }; m.pressGrow?.let { put("pressGrow", it) }
                m.bounce?.let { put("bounce", it) }; m.easing?.let { put("easing", it) }
            })
        }
        fun g(x: GlassDoc) = JSONObject().apply {
            x.blurDp?.let { put("blurDp", it) }; x.opacity?.let { put("opacity", it) }; x.tint?.let { put("tint", it) }
            x.border?.let { put("border", it) }; x.highlight?.let { put("highlight", it) }; x.quality?.let { put("quality", it) }
        }
        d.frame?.let { into.put("glass_frame", g(it)) }
        d.button?.let { into.put("glass_button", g(it)) }
        d.controls?.let { c ->
            into.put("controls", JSONObject().apply {
                c.sliderHeightDp?.let { put("sliderHeightDp", it) }; c.sliderTicks?.let { put("sliderTicks", it) }; c.switchHeightDp?.let { put("switchHeightDp", it) }
            })
        }
        d.gradient?.let { x ->
            into.put("gradient", JSONObject().apply {
                x.angle?.let { put("angle", it) }; x.intensity?.let { put("intensity", it) }
                x.dark?.let { l -> put("dark", JSONArray(l.map { hex(it) })) }; x.light?.let { l -> put("light", JSONArray(l.map { hex(it) })) }
            })
        }
    }

    // ---- readability ----
    //
    // WHAT IS CHECKED. Only what the file itself changes (a file without gradient and glass sections is not checked here at all; the colors
    // are checked by CustomThemes as before). For both variants, text, icons and accent need 4.5:1 and the border 3:1 (each +0.05 as a
    // margin for the rounding of this model) against every sample of
    //  - the background gradient: 21 points along each of its two halves (the two or three stops are mixed into the background the way
    //    the app draws them: with the intensity of the file, or the largest intensity the user can choose when the file has none);
    //    when the file sets an intensity, the gradient derived from the accent is checked too, because the user may pick it;
    //  - a glass panel over those samples, for glass_frame and for glass_button, in three looks: the real glass (the surface color with a
    //    touch of the accent covering the background by the smallest opacity the file allows; the extra cover of the levels and of a
    //    press only add to it, so they are left out), the stand-in glass (no blur, covers at least 80 %), and a glass inside another
    //    glass (34 % over the panel); each also with the light sheen at the top and the shade at the bottom at their strongest at rest (the short extra sheen of a pressed
    //    control is not modeled).
    //
    // WHAT IS NOT CHECKED, so this is not a guarantee of readability of the whole app: what lies under a translucent panel in the app
    // (other texts, images, the content that scrolls under a panel); the dialogs and the share sheet over the window blur of the system;
    // the colors of a filled button (the text on the accent); colors the user picks (the background colors "primary" and "secondary",
    // or an intensity above what the file sets); the real blur (it is modeled as the gradient itself); the rounding between this model
    // (sRGB mixing, Oklab for the theme's own mixes) and the screen. The numbers for the glass looks mirror Glass.kt (see GlassModel).

    object GlassModel {
        const val REAL_MAX_ALPHA = 0.97
        const val TINT_REAL = 0.5          // the surface color is mixed with the accent by tint * this
        const val STAND_IN_ALPHA = 0.80
        const val TINT_STAND_IN = 0.3
        const val FLAT_ALPHA = 0.34
        const val SHEEN_DARK = 0.07; const val SHEEN_LIGHT = 0.30; const val SHEEN_MAX = 0.5
        const val SHADE_DARK = 0.10; const val SHADE_LIGHT = 0.05
        const val NEED_TEXT = 4.5; const val NEED_EDGE = 3.0; const val MARGIN = 0.05
    }

    fun checkReadability(doc: EffectsDoc, dark: Variant, light: Variant, maxUserIntensity: Double, d: GlassDefaults) {
        check("dark", dark, doc.gradient?.dark, doc, maxUserIntensity, d)
        check("light", light, doc.gradient?.light, doc, maxUserIntensity, d)
    }

    private class Spec(val opacity: Double, val tint: Double, val highlight: Double)

    private fun check(key: String, v: Variant, own: List<Int>?, doc: EffectsDoc, maxUser: Double, d: GlassDefaults) {
        val g = doc.gradient
        val gradientActive = own != null || g?.intensity != null
        val glassActive = doc.frame != null || doc.button != null
        if (!gradientActive && !glassActive) return
        val f = g?.intensity
        val beneath = ArrayList<Int>()
        beneath += v.background
        if (own != null) beneath += polyline(v.background, own, f ?: maxUser, v.accent)
        if (f != null || own == null) beneath += polyline(v.background, null, f ?: maxUser, v.accent)

        val fg = listOf(
            Triple("text", v.text, GlassModel.NEED_TEXT), Triple("icons", v.icons, GlassModel.NEED_TEXT),
            Triple("accent", v.accent, GlassModel.NEED_TEXT), Triple("border", v.border, GlassModel.NEED_EDGE),
        )
        fun need(n: Double) = n + GlassModel.MARGIN
        fun verify(under: Int, where: String) {
            for ((name, color, n) in fg) {
                val ratio = Rgb.contrast(color, under)
                if (ratio < need(n)) refuse("readability", "$key.$name", "%.2f".format(java.util.Locale.ROOT, ratio), where, "%.2f".format(java.util.Locale.ROOT, need(n)))
            }
        }

        if (gradientActive) beneath.forEach { verify(it, "gradient") }

        if (glassActive) {
            val frame = Spec(doc.frame?.opacity ?: d.opacity, doc.frame?.tint ?: d.tint, doc.frame?.highlight ?: d.highlight)
            val bd = (doc.button ?: GlassDoc()).inheritFrom(doc.frame)
            val button = Spec(bd.opacity ?: d.opacity, bd.tint ?: d.tint, bd.highlight ?: d.highlight)
            val darkBg = Rgb.lum(v.background) < 0.5
            fun real(s: Spec, under: Int) = Rgb.over(
                Rgb.oklabMix(v.surface, v.accent, s.tint * GlassModel.TINT_REAL), minOf(GlassModel.REAL_MAX_ALPHA, s.opacity), under,
            )
            for ((label, s) in listOf("glass_button" to button, "glass_frame" to frame)) {
                for (under in beneath) {
                    val r = real(s, under)
                    val stand = Rgb.over(Rgb.oklabMix(v.surface, v.accent, s.tint * GlassModel.TINT_STAND_IN), GlassModel.STAND_IN_ALPHA, under)
                    val flat = Rgb.over(v.surface, GlassModel.FLAT_ALPHA, real(frame, under))
                    val sheen = minOf(GlassModel.SHEEN_MAX, (if (darkBg) GlassModel.SHEEN_DARK else GlassModel.SHEEN_LIGHT) * s.highlight)
                    val shade = if (darkBg) GlassModel.SHADE_DARK else GlassModel.SHADE_LIGHT
                    for (c in listOf(r, stand, flat)) {
                        verify(c, label)
                        verify(Rgb.over(0xFFFFFFFF.toInt(), sheen, c), label)
                        verify(Rgb.over(0xFF000000.toInt(), shade, c), label)
                    }
                }
            }
        }
    }

    // the background gradient the way drawAppBackground draws it: stops mixed into the background, the middle one at the background color
    // (two colors) or mixed by half (three colors); between the stops the color is interpolated in sRGB
    private fun polyline(bg: Int, own: List<Int>?, f: Double, accent: Int): List<Int> {
        val stops = when {
            own != null && own.size == 3 -> listOf(Rgb.oklabMix(bg, own[0], f), Rgb.oklabMix(bg, own[1], f * 0.5), Rgb.oklabMix(bg, own[2], f))
            own != null -> listOf(Rgb.oklabMix(bg, own.first(), f), bg, Rgb.oklabMix(bg, own.last(), f * 0.8))
            else -> listOf(Rgb.oklabMix(bg, accent, f), bg, Rgb.oklabMix(bg, accent, f * 0.8))
        }
        val out = ArrayList<Int>()
        for (seg in 0..1) for (i in 0..10) out += Rgb.mix(stops[seg], stops[seg + 1], i / 10.0)
        return out
    }
}

// color arithmetic on opaque 0xFFRRGGBB, without Compose
object Rgb {
    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF
    private fun pack(r: Double, g: Double, b: Double): Int {
        fun ch(x: Double) = Math.round(x.coerceIn(0.0, 255.0)).toInt()
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    // straight mixing of the channels (sRGB): how a gradient between two stops and a translucent layer on top of another are drawn
    fun mix(a: Int, c: Int, t: Double) = pack(r(a) + (r(c) - r(a)) * t, g(a) + (g(c) - g(a)) * t, b(a) + (b(c) - b(a)) * t)

    // [fill] with [alpha] over [under]
    fun over(fill: Int, alpha: Double, under: Int) = mix(under, fill, alpha)

    private fun toLinear(v: Int): Double { val x = v / 255.0; return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
    private fun fromLinear(x: Double): Double { val c = x.coerceIn(0.0, 1.0); return 255.0 * (if (c <= 0.0031308) c * 12.92 else 1.055 * Math.pow(c, 1 / 2.4) - 0.055) }

    // the mixing the theme code uses (Compose lerp of two colors is done in Oklab)
    fun oklabMix(a: Int, c: Int, t: Double): Int {
        fun lab(x: Int): DoubleArray {
            val rl = toLinear(r(x)); val gl = toLinear(g(x)); val bl = toLinear(b(x))
            val l = Math.cbrt(0.4122214708 * rl + 0.5363325363 * gl + 0.0514459929 * bl)
            val m = Math.cbrt(0.2119034982 * rl + 0.6806995451 * gl + 0.1073969566 * bl)
            val s = Math.cbrt(0.0883024619 * rl + 0.2817188376 * gl + 0.6299787005 * bl)
            return doubleArrayOf(
                0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
                1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
                0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
            )
        }
        val p = lab(a); val q = lab(c)
        val ll = p[0] + (q[0] - p[0]) * t; val aa = p[1] + (q[1] - p[1]) * t; val bb = p[2] + (q[2] - p[2]) * t
        val l = Math.pow(ll + 0.3963377774 * aa + 0.2158037573 * bb, 3.0)
        val m = Math.pow(ll - 0.1055613458 * aa - 0.0638541728 * bb, 3.0)
        val s = Math.pow(ll - 0.0894841775 * aa - 1.2914855480 * bb, 3.0)
        return pack(
            fromLinear(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
            fromLinear(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
            fromLinear(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s),
        )
    }

    // the same formula as contrast() in CustomThemes.kt
    fun lum(c: Int): Double {
        fun f(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        return 0.2126 * f(r(c)) + 0.7152 * f(g(c)) + 0.0722 * f(b(c))
    }

    fun contrast(a: Int, c: Int): Double {
        val x = lum(a); val y = lum(c)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }
}
