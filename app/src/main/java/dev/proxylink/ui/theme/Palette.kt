package dev.proxylink.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.proxylink.core.Prefs

// dark / light / follow the system. a separate setting, not part of the theme choice
enum class ThemeMode(val key: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    fun isDark(systemDark: Boolean) = when (this) { SYSTEM -> systemDark; DARK -> true; LIGHT -> false }

    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: DARK }
}

// one look of a theme: the color scheme and the two colors of the logo (one geometry, colors from here)
// [success] colors the "connected" state; unless a theme says otherwise it is the accent color, as before
class PaletteVariant(val scheme: ColorScheme, val logoTile: Color, val logoLine: Color, val success: Color = scheme.primary, val spoj: SpojColors? = null, val logoBar: Color = logoLine)

// a built-in theme has a dark and a light variant; which one is shown is decided by ThemeMode
data class Palette(val name: String, val label: String, val dark: PaletteVariant, val light: PaletteVariant, val effects: ThemeEffects = ThemeEffects()) {
    fun variant(isDark: Boolean) = if (isDark) dark else light
}

object Palettes {
    // v3 spec "redesign UI 3.0.0": Brand, the values of the spec mapped to the scheme (background / surface = bg, surfaceContainerLowest = inset,
    // surfaceContainer = card, High = raised (popover surface), Highest = raised-high, onSurface = text, onSurfaceVariant = text-2,
    // outlineVariant = outline, outline = strong outline, primary = accent). the full token set is SpojBuiltIn.dark / light
    val brand = Palette(
        name = "brand",
        label = "brand",
        dark = PaletteVariant(
            logoTile = Color(0xFF111827),
            // the logo in the app on the dark theme: the brackets are a soft grey and only the bar between them carries the green, a simple and quiet accent.
            // the shape is the original one; the launcher icon and the monochrome icon are not touched
            logoLine = Color(0xFFD1D5DB),
            logoBar = Color(0xFF22C55E),
            success = Color(0xFF4ADE80),
            spoj = SpojBuiltIn.dark,
            scheme = darkColorScheme(
                background = Color(0xFF111827), onBackground = Color(0xFFF9FAFB),
                surface = Color(0xFF111827), onSurface = Color(0xFFF9FAFB),
                surfaceVariant = Color(0xFF1F2937), onSurfaceVariant = Color(0xFF9CA3AF),
                surfaceTint = Color(0xFF22C55E), surfaceDim = Color(0xFF111827), surfaceBright = Color(0xFF374151),
                surfaceContainerLowest = Color(0xFF111827), surfaceContainerLow = Color(0xFF111827), surfaceContainer = Color(0xFF1F2937),
                surfaceContainerHigh = Color(0xFF1F2937), surfaceContainerHighest = Color(0xFF374151),
                outline = Color(0xFF4B5563), outlineVariant = Color(0xFF374151),
                primary = Color(0xFF22C55E), onPrimary = Color(0xFF052E16),
                primaryContainer = Color(0xFF374151), onPrimaryContainer = Color(0xFFF9FAFB), inversePrimary = Color(0xFF15803D),
                secondary = Color(0xFF38BDF8), onSecondary = Color(0xFF0C4A6E),
                secondaryContainer = Color(0xFF0C4A6E), onSecondaryContainer = Color(0xFFE0F2FE),
                tertiary = Color(0xFFFBBF24), onTertiary = Color(0xFF78350F),
                tertiaryContainer = Color(0xFF78350F), onTertiaryContainer = Color(0xFFFEF3C7),
                error = Color(0xFFF87171), onError = Color(0xFF450A0A),
                errorContainer = Color(0xFF40222F), onErrorContainer = Color(0xFFFEE2E2),
                inverseSurface = Color(0xFFE5E7EB), inverseOnSurface = Color(0xFF111827),
                scrim = Color(0xFF000000),
            ),
        ),
        light = PaletteVariant(
            logoTile = Color(0xFF111827),
            logoLine = Color(0xFF22C55E),
            success = Color(0xFF15803D),
            spoj = SpojBuiltIn.light,
            scheme = lightColorScheme(
                background = Color(0xFFF9FAFB), onBackground = Color(0xFF111827),
                surface = Color(0xFFF9FAFB), onSurface = Color(0xFF111827),
                surfaceVariant = Color(0xFFE5E7EB), onSurfaceVariant = Color(0xFF4B5563),
                surfaceTint = Color(0xFF139A43), surfaceDim = Color(0xFFE5E7EB), surfaceBright = Color(0xFFFFFFFF),
                surfaceContainerLowest = Color(0xFFF9FAFB), surfaceContainerLow = Color(0xFFF9FAFB), surfaceContainer = Color(0xFFF3F4F6),
                surfaceContainerHigh = Color(0xFFFFFFFF), surfaceContainerHighest = Color(0xFFE5E7EB),
                outline = Color(0xFF9CA3AF), outlineVariant = Color(0xFFE5E7EB),
                primary = Color(0xFF22C55E), onPrimary = Color(0xFF111827),
                primaryContainer = Color(0xFFDCFCE7), onPrimaryContainer = Color(0xFF166534), inversePrimary = Color(0xFF4ADE80),
                secondary = Color(0xFF0369A1), onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFDCEEFA), onSecondaryContainer = Color(0xFF063553),
                tertiary = Color(0xFFB45309), onTertiary = Color(0xFFFFFFFF),
                tertiaryContainer = Color(0xFFFDEBD0), onTertiaryContainer = Color(0xFF4A2204),
                error = Color(0xFFB91C1C), onError = Color(0xFFFFFFFF),
                errorContainer = Color(0xFFFEE2E2), onErrorContainer = Color(0xFF7F1D1D),
                inverseSurface = Color(0xFF1F2937), inverseOnSurface = Color(0xFFF3F4F6),
                scrim = Color(0xFF000000),
            ),
        ),
        // the effects of the built-in look are unchanged here; the removal of the glass layer belongs to the component unit (Glass.kt)
        effects = ThemeEffects(glass = GlassSpec(blurDp = 18f, opacity = 0.86f, tint = 0.10f, border = 1f, highlight = 0.6f)),
    )

    // monochrome ("cernobile"): grayscale, the accent is near white. the dark variant has fixed values (SpojBuiltIn.monoDark); error is not part
    // of the spec, it keeps the red of brand
    val mono = Palette(
        name = "mono",
        label = "monochrome",
        dark = PaletteVariant(
            logoTile = Color(0xFF171717),
            logoLine = Color(0xFFFAFAFA),
            success = Color(0xFFFAFAFA),
            spoj = SpojBuiltIn.monoDark,
            scheme = darkColorScheme(
                background = Color(0xFF000000), onBackground = Color(0xFFFAFAFA),
                surface = Color(0xFF000000), onSurface = Color(0xFFFAFAFA),
                surfaceVariant = Color(0xFF171717), onSurfaceVariant = Color(0xFFA3A3A3),
                surfaceTint = Color(0xFFFAFAFA), surfaceDim = Color(0xFF000000), surfaceBright = Color(0xFF2A2A2A),
                surfaceContainerLowest = Color(0xFF000000), surfaceContainerLow = Color(0xFF0A0A0A), surfaceContainer = Color(0xFF171717),
                surfaceContainerHigh = Color(0xFF171717), surfaceContainerHighest = Color(0xFF2A2A2A),
                outline = Color(0xFF525252), outlineVariant = Color(0xFF2A2A2A),
                primary = Color(0xFFFAFAFA), onPrimary = Color(0xFF0A0A0A),
                primaryContainer = Color(0xFF262626), onPrimaryContainer = Color(0xFFFAFAFA), inversePrimary = Color(0xFF171717),
                secondary = Color(0xFFA3A3A3), onSecondary = Color(0xFF0A0A0A),
                secondaryContainer = Color(0xFF262626), onSecondaryContainer = Color(0xFFFAFAFA),
                tertiary = Color(0xFFA3A3A3), onTertiary = Color(0xFF0A0A0A),
                tertiaryContainer = Color(0xFF262626), onTertiaryContainer = Color(0xFFFAFAFA),
                error = Color(0xFFF87171), onError = Color(0xFF450A0A),
                errorContainer = Color(0xFF40222F), onErrorContainer = Color(0xFFFEE2E2),
                inverseSurface = Color(0xFFE5E5E5), inverseOnSurface = Color(0xFF171717),
                scrim = Color(0xFF000000),
            ),
        ),
        // TODO(monochrome light): the light monochrome theme does not exist yet. until it is designed, a system request for light mode gets the
        // default light colors of Material (no green); the Spoj tokens are derived from that scheme (spoj = null)
        light = PaletteVariant(
            logoTile = Color(0xFF171717),
            logoLine = Color(0xFFFAFAFA),
            scheme = lightColorScheme(),
        ),
    )

    // only these two exist. the older built-in themes (navyOrange, granat, ocel, jantar) are gone; a stored choice of one of them is moved
    // to brand or mono once, in Prefs (schema 4)
    val all = listOf(brand, mono)
}

// global theme state, persisted through Prefs: which theme (built-in or imported) and whether it is dark, light or follows the system
object PaletteStore {
    var current by mutableStateOf(Palettes.brand)
        private set
    var mode by mutableStateOf(ThemeMode.DARK)
        private set

    fun select(p: Palette) { current = p; applyEffects(p) }

    // animations, glass, slider and switch size and the background gradient of the theme in use
    private fun applyEffects(p: Palette) {
        MotionStore.apply(p.effects.motion); GlassStore.apply(p.effects.glass, p.effects.glassButton)
        ControlsStore.apply(p.effects.controls); BackgroundStore.apply(p.effects.gradient)
    }
    fun selectMode(m: ThemeMode) { mode = m }

    // an unknown or deleted imported theme falls back to brand
    fun load(prefs: Prefs) {
        CustomThemes.load(prefs)
        current = CustomThemes.resolve(prefs, prefs.palette)
        applyEffects(current)
        BackgroundStore.load(prefs)
        mode = ThemeMode.from(prefs.themeMode)
        AccentStore.load(prefs)
    }
}
