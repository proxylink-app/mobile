package dev.proxylink.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.proxylink.R
import dev.proxylink.core.Prefs
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

// themes imported from a .json file the user picked on the phone (see docs/theme-schema.md). nothing is downloaded. a file may only
// hold the keys below; everything else is refused. colors are checked for contrast, so an imported theme cannot make text unreadable

const val CUSTOM_PREFIX = "custom:"

// the eight colors of one variant (dark or light)
class ThemeColors(
    val background: Int, val surface: Int, val text: Int, val icons: Int,
    val accent: Int, val logoTile: Int, val logoLine: Int, val border: Int,
)

// [effects]: the sections of a schema 2 file (null for schema 1); what is missing in them is filled with the defaults of the app, never with
// the values of the theme that was active before
class CustomTheme(
    val id: String, val name: String, val corners: String?, val density: String?, val dark: ThemeColors, val light: ThemeColors,
    val effects: EffectsDoc? = null,
) {
    val paletteName get() = CUSTOM_PREFIX + id

    fun toPalette() = Palette(
        paletteName, name,
        PaletteVariant(scheme(dark, true), Color(dark.logoTile), Color(dark.logoLine)),
        PaletteVariant(scheme(light, false), Color(light.logoTile), Color(light.logoLine)),
        toEffects(effects),
    )
}

// the settings of the app from the sections of a file: every missing field is the default of MotionSpec / GlassSpec / ControlsSpec /
// GradientSpec; glass_button takes its missing fields from glass_frame first. the theme's quality can only lower the user's choice (GlassStore)
private fun toEffects(d: EffectsDoc?): ThemeEffects {
    if (d == null) return ThemeEffects()
    val m0 = MotionSpec(); val g0 = GlassSpec(); val c0 = ControlsSpec(); val r0 = GradientSpec()
    val motion = d.motion?.let { m ->
        MotionSpec(
            m.enabled ?: m0.enabled, m.durationMs ?: m0.durationMs, m.pressGrow?.toFloat() ?: m0.pressGrow, m.bounce?.toFloat() ?: m0.bounce,
            MotionEasing.from(m.easing) ?: m0.easing,
        )
    } ?: m0
    val quality = d.frame?.quality?.let { GlassQuality.from(it) } ?: g0.quality
    fun glass(g: GlassDoc?) = GlassSpec(
        g?.blurDp?.toFloat() ?: g0.blurDp, g?.opacity?.toFloat() ?: g0.opacity, g?.tint?.toFloat() ?: g0.tint,
        g?.border?.toFloat() ?: g0.border, g?.highlight?.toFloat() ?: g0.highlight, quality,
    )
    val controls = d.controls?.let { c ->
        ControlsSpec(c.sliderHeightDp?.toFloat() ?: c0.sliderHeightDp, c.sliderTicks ?: c0.sliderTicks, c.switchHeightDp?.toFloat() ?: c0.switchHeightDp)
    } ?: c0
    val gradient = d.gradient?.let { x ->
        GradientSpec(x.angle?.toFloat() ?: r0.angle, x.intensity?.toFloat(), x.dark?.map { Color(it) }, x.light?.map { Color(it) })
    } ?: r0
    return ThemeEffects(motion, glass(d.frame), controls, gradient, glass((d.button ?: GlassDoc()).inheritFrom(d.frame)))
}

// an error the screen can show: a string resource and its arguments
class ThemeError(val res: Int, val args: List<String> = emptyList())

sealed interface ThemeResult {
    class Ok(val theme: CustomTheme) : ThemeResult
    class Fail(val error: ThemeError) : ThemeResult
}

private val COLOR_KEYS = listOf("background", "surface", "text", "icons", "accent", "logoTile", "logoLine", "border")
private val HEX = Regex("^#[0-9A-Fa-f]{6}$")

fun contrast(a: Color, b: Color): Double {
    fun lum(c: Color): Double {
        fun f(x: Float) = x.toDouble().let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
    }
    val x = lum(a); val y = lum(b)
    return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}

// the surfaces and accent containers that are derived from the colors of the file. checked together with the colors themselves
private class Derived(c: ThemeColors, dark: Boolean) {
    val bg = Color(c.background); val s = Color(c.surface); val t = Color(c.text); val a = Color(c.accent)
    val high = lerp(s, t, 0.06f); val highest = lerp(s, t, 0.10f)
    val primaryContainer = lerp(bg, a, if (dark) 0.28f else 0.16f)
}

private fun scheme(c: ThemeColors, dark: Boolean): ColorScheme {
    val d = Derived(c, dark)
    val onAccent = if (contrast(Color.Black, d.a) >= contrast(Color.White, d.a)) Color.Black else Color.White
    val err = listOf(Color(0xFFF87171), Color(0xFFB91C1C)).maxBy { contrast(it, d.s) }
    val border = Color(c.border)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        background = d.bg, onBackground = d.t, surface = d.s, onSurface = d.t,
        surfaceVariant = lerp(d.s, d.t, 0.10f), onSurfaceVariant = Color(c.icons),
        surfaceTint = d.a, surfaceDim = d.bg, surfaceBright = d.s,
        surfaceContainerLowest = d.bg, surfaceContainerLow = lerp(d.bg, d.s, 0.5f), surfaceContainer = d.s,
        surfaceContainerHigh = d.high, surfaceContainerHighest = d.highest,
        outline = border, outlineVariant = lerp(d.s, border, 0.5f),
        primary = d.a, onPrimary = onAccent, primaryContainer = d.primaryContainer, onPrimaryContainer = d.t,
        inversePrimary = d.a, secondary = d.a, onSecondary = onAccent, secondaryContainer = d.primaryContainer, onSecondaryContainer = d.t,
        tertiary = d.a, onTertiary = onAccent, tertiaryContainer = d.primaryContainer, onTertiaryContainer = d.t,
        error = err, onError = if (contrast(Color.Black, err) >= contrast(Color.White, err)) Color.Black else Color.White,
        errorContainer = lerp(d.s, err, 0.2f), onErrorContainer = d.t,
        inverseSurface = d.t, inverseOnSurface = d.s, scrim = Color.Black,
    )
}

object CustomThemes {
    const val MAX_BYTES = 16 * 1024
    const val MAX_THEMES = 20
    private const val NEED_TEXT = 4.5
    private const val NEED_EDGE = 3.0

    val items = mutableStateListOf<CustomTheme>()

    fun load(prefs: Prefs) { items.clear(); items.addAll(read(prefs)) }

    // the palette a stored name stands for: a built-in theme, an imported one or (for anything unknown, for example a deleted theme) brand
    fun resolve(prefs: Prefs, name: String): Palette =
        Palettes.all.firstOrNull { it.name == name }
            ?: read(prefs).firstOrNull { it.paletteName == name }?.toPalette()
            ?: Palettes.brand

    fun add(prefs: Prefs, t: CustomTheme) { items.add(t); save(prefs) }
    fun remove(prefs: Prefs, id: String) { items.removeAll { it.id == id }; save(prefs) }

    private fun save(prefs: Prefs) {
        val arr = JSONArray()
        items.forEach { arr.put(JSONObject().put("id", it.id).put("theme", toJson(it))) }
        prefs.customThemes = arr.toString()
    }

    private fun read(prefs: Prefs): List<CustomTheme> {
        val arr = runCatching { JSONArray(prefs.customThemes) }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull {
            runCatching {
                val o = arr.getJSONObject(it)
                (fromObject(o.getJSONObject("theme"), o.getString("id")) as? ThemeResult.Ok)?.theme
            }.getOrNull()
        }
    }

    private fun toJson(t: CustomTheme): JSONObject {
        fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)
        fun v(c: ThemeColors) = JSONObject().apply {
            put("background", hex(c.background)); put("surface", hex(c.surface)); put("text", hex(c.text)); put("icons", hex(c.icons))
            put("accent", hex(c.accent)); put("logoTile", hex(c.logoTile)); put("logoLine", hex(c.logoLine)); put("border", hex(c.border))
        }
        return JSONObject().put("schema", if (t.effects != null) 2 else 1).put("name", t.name).apply {
            t.corners?.let { put("corners", it) }; t.density?.let { put("density", it) }
        }.put("dark", v(t.dark)).put("light", v(t.light)).also { o -> t.effects?.let { ThemeSchema2.writeEffects(it, o) } }
    }

    // text of a picked file -> a theme or the first reason it is refused. the size is limited by the caller before reading too
    fun parse(text: String, existingNames: List<String>): ThemeResult {
        try { ThemeSchema2.checkSize(text, MAX_BYTES) } catch (e: SchemaRefuse) { return ThemeResult.Fail(mapError(e)) }
        if (items.size >= MAX_THEMES) return fail(R.string.theme_err_limit, MAX_THEMES.toString())
        val o = try { ThemeSchema2.json(text) } catch (e: SchemaRefuse) { return ThemeResult.Fail(mapError(e)) }
        val r = fromObject(o, UUID.randomUUID().toString())
        if (r is ThemeResult.Ok && existingNames.any { it.equals(r.theme.name, ignoreCase = true) }) return fail(R.string.theme_err_duplicate, r.theme.name)
        return r
    }

    private fun fail(res: Int, vararg args: String) = ThemeResult.Fail(ThemeError(res, args.toList()))

    // the plain-Kotlin parser (ThemeSchema2) names a problem with a key; this is the message of it
    private fun mapError(e: SchemaRefuse) = ThemeError(
        when (e.key) {
            "key" -> R.string.theme_err_key
            "schema" -> R.string.theme_err_schema
            "type" -> R.string.theme_err_type
            "range" -> R.string.theme_err_range
            "option" -> R.string.theme_err_option
            "count" -> R.string.theme_err_count
            "color" -> R.string.theme_err_color
            "readability" -> R.string.theme_err_readability
            "big" -> R.string.theme_err_big
            else -> R.string.theme_err_json
        },
        e.args,
    )

    // the first problem found stops the import: it is thrown inside and turned into a result here
    private class Refuse(val error: ThemeError) : Exception()
    private fun refuse(res: Int, vararg args: String): Nothing = throw Refuse(ThemeError(res, args.toList()))

    private fun fromObject(o: JSONObject, id: String): ThemeResult = try {
        // the schema, the allowed keys (the sections exist only in schema 2) and the sections themselves; nothing is applied before the end
        val top = try { ThemeSchema2.readTop(o) } catch (e: SchemaRefuse) { throw Refuse(mapError(e)) }
        val name = (o.opt("name") as? String)?.trim().orEmpty()
        if (name.isEmpty() || name.length > 30 || name.any { it.isISOControl() }) refuse(R.string.theme_err_name)
        val corners = option(o, "corners") { s -> ShapeStyle.entries.any { it.key == s } }
        val density = option(o, "density") { s -> UiDensity.entries.any { it.key == s } }
        val dark = variant(o, "dark")
        val light = variant(o, "light")
        checkContrast("dark", dark, true)
        checkContrast("light", light, false)
        // schema 2: readability over the gradient and under the glass of the file (what exactly is checked is in ThemeSchema2.kt)
        top.effects?.let { e ->
            val g0 = GlassSpec()
            try {
                ThemeSchema2.checkReadability(
                    e, dark.toVariant(), light.toVariant(), BackgroundStore.intensities.max().toDouble(),
                    GlassDefaults(g0.opacity.toDouble(), g0.tint.toDouble(), g0.highlight.toDouble()),
                )
            } catch (x: SchemaRefuse) { throw Refuse(mapError(x)) }
        }
        ThemeResult.Ok(CustomTheme(id, name, corners, density, dark, light, top.effects))
    } catch (r: Refuse) {
        ThemeResult.Fail(r.error)
    }

    private fun ThemeColors.toVariant() = Variant(background, surface, text, icons, accent, border)

    // an optional text value that must be one of a fixed set (corners and density have fixed limits, nothing in between)
    private fun option(o: JSONObject, key: String, allowed: (String) -> Boolean): String? {
        if (!o.has(key)) return null
        val v = o.opt(key) as? String
        if (v == null || !allowed(v)) refuse(R.string.theme_err_option, key)
        return v
    }

    private fun variant(o: JSONObject, key: String): ThemeColors {
        val v = o.opt(key) as? JSONObject ?: refuse(R.string.theme_err_missing, key)
        v.keys().forEach { if (it !in COLOR_KEYS) refuse(R.string.theme_err_key, "$key.$it") }
        fun color(k: String): Int {
            val raw = v.opt(k) as? String ?: refuse(R.string.theme_err_missing, "$key.$k")
            if (!HEX.matches(raw)) refuse(R.string.theme_err_color, "$key.$k", raw)
            return 0xFF000000.toInt() or raw.substring(1).toInt(16)
        }
        return ThemeColors(
            color("background"), color("surface"), color("text"), color("icons"),
            color("accent"), color("logoTile"), color("logoLine"), color("border"),
        )
    }

    // text, icons and the accent must be readable on the background, on the surface and on the raised surface that is derived from
    // it (4.5:1); the border and the logo line need 3:1. the first pair that is too weak is named in the refusal
    private fun checkContrast(key: String, c: ThemeColors, dark: Boolean) {
        val d = Derived(c, dark)
        val text = Color(c.text); val icons = Color(c.icons); val accent = Color(c.accent); val border = Color(c.border)
        val pairs = listOf(
            Triple("text", text to d.bg, NEED_TEXT), Triple("text", text to d.s, NEED_TEXT), Triple("text", text to d.highest, NEED_TEXT),
            Triple("text", text to d.primaryContainer, NEED_TEXT),
            Triple("icons", icons to d.bg, NEED_TEXT), Triple("icons", icons to d.s, NEED_TEXT), Triple("icons", icons to d.highest, NEED_TEXT),
            Triple("accent", accent to d.bg, NEED_TEXT), Triple("accent", accent to d.s, NEED_TEXT), Triple("accent", accent to d.highest, NEED_TEXT),
            Triple("border", border to d.bg, NEED_EDGE), Triple("border", border to d.s, NEED_EDGE), Triple("border", border to d.highest, NEED_EDGE),
            Triple("logoLine", Color(c.logoLine) to Color(c.logoTile), NEED_EDGE),
        )
        for ((name, pair, need) in pairs) {
            val ratio = contrast(pair.first, pair.second)
            if (ratio < need) {
                val against = if (name == "logoLine") "logoTile" else "background / surface"
                refuse(R.string.theme_err_contrast, "$key.$name", against, "%.1f".format(ratio), need.toString())
            }
        }
    }
}
