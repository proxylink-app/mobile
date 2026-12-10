@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package dev.proxylink.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.proxylink.R

// fonts are bundled (variable ttf, ofl license): they work offline and need no google play services.
private fun inter(w: FontWeight) =
    Font(R.font.inter, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

private fun grotesk(w: FontWeight) =
    Font(R.font.space_grotesk, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

private fun mono(w: FontWeight) =
    Font(R.font.inconsolata, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

private fun manrope(w: FontWeight) =
    Font(R.font.manrope, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

val InterFamily = FontFamily(inter(FontWeight.Normal), inter(FontWeight.Medium), inter(FontWeight.SemiBold))
val GroteskFamily = FontFamily(grotesk(FontWeight.Normal), grotesk(FontWeight.Medium), grotesk(FontWeight.Bold))
val MonoFamily = FontFamily(mono(FontWeight.Normal), mono(FontWeight.Medium))
// v3: Inconsolata (ofl, variable ttf) draws the headings, the numbers and the technical values; the longer texts stay in the readable body font
val InconsolataHeadingFamily = FontFamily(mono(FontWeight.Normal), mono(FontWeight.Medium), mono(FontWeight.SemiBold), mono(FontWeight.Bold))

// technical values of PROXYglass "Spoj": JetBrains Mono (ofl, variable ttf). the old MonoFamily / MonoStyle stay for the screen "about"
private fun jetbrains(w: FontWeight) =
    Font(R.font.jetbrains_mono, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
val JetBrainsMonoFamily = FontFamily(jetbrains(FontWeight.Normal), jetbrains(FontWeight.Medium))

// the text font of the PROXYglass look: Manrope (ofl, variable ttf, wght 200..800, has the czech letters). 650 is a real weight of the variable font
val ManropeFamily = FontFamily(manrope(FontWeight.Normal), manrope(FontWeight.Medium), manrope(FontWeight.SemiBold), manrope(FontWeight(650)), manrope(FontWeight.Bold))

private fun plex(w: FontWeight) =
    Font(R.font.ibm_plex_sans, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

val PlexFamily = FontFamily(plex(FontWeight.Normal), plex(FontWeight.Medium), plex(FontWeight.SemiBold), plex(FontWeight.Bold))

// static fonts with two cuts: medium text is drawn in regular, semibold in bold
val AtkinsonFamily = FontFamily(Font(R.font.atkinson_regular, FontWeight.Normal), Font(R.font.atkinson_bold, FontWeight.Bold))

// the main ui font the user can pick. technical data (ids, addresses) always stay in the monospace font (MonoStyle)
enum class AppFont(val key: String, val label: String) {
    DEFAULT("default", "inconsolata + manrope"),
    GROTESK("grotesk", "space grotesk + inter"),
    INTER("inter", "inter"),
    PLEX("plex", "ibm plex sans"),
    ATKINSON("atkinson", "atkinson hyperlegible"),
    SYSTEM("system", ""),
}

class FontPair(val heading: FontFamily, val body: FontFamily)

fun AppFont.pair(): FontPair = when (this) {
    AppFont.DEFAULT -> FontPair(InconsolataHeadingFamily, ManropeFamily)
    AppFont.GROTESK -> FontPair(GroteskFamily, InterFamily)
    AppFont.INTER -> FontPair(InterFamily, InterFamily)
    AppFont.PLEX -> FontPair(PlexFamily, PlexFamily)
    AppFont.ATKINSON -> FontPair(AtkinsonFamily, AtkinsonFamily)
    AppFont.SYSTEM -> FontPair(FontFamily.Default, FontFamily.Default)
}

// the pairs of the look before PROXYglass "Spoj": the screen "about" keeps drawing with them (see LegacyLook in Theme.kt)
fun AppFont.legacyPair(): FontPair = when (this) {
    AppFont.DEFAULT, AppFont.GROTESK -> FontPair(GroteskFamily, InterFamily)
    else -> pair()
}

// global font state, persisted through Prefs. an unknown stored value falls back to the default
object FontStore {
    var current by mutableStateOf(AppFont.DEFAULT)
        private set

    fun select(f: AppFont) { current = f }
    fun load(key: String) { current = AppFont.entries.firstOrNull { it.key == key } ?: AppFont.DEFAULT }
}

// the type scale of the look before PROXYglass "Spoj" (material 3 defaults of the project). only the screen "about" still uses it
fun legacyTypography(heading: FontFamily, body: FontFamily) = Typography(
    displayLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 57.sp, lineHeight = 64.sp, letterSpacing = (-0.25).sp),
    displayMedium = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.15.sp),
    titleSmall = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = body, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp),
    bodyMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.25.sp),
    bodySmall = TextStyle(fontFamily = body, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelLarge = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
)

// the type scale of the final visual spec (section 6), size / line height in sp, weight, tracking:
//  screen title 28/36 700 -0.2 = headlineLarge and headlineMedium;  section title 22/28 600 = titleLarge and headlineSmall
//  card title 18/24 600 = titleMedium;  text 16/24 400 = bodyLarge;  small text 14/20 400 = bodyMedium and bodySmall
//  label 14/20 600 = labelLarge, labelMedium and titleSmall;  tiny label 12/16 500 = labelSmall (the minimum is 12 sp)
// the button label (16/20 600) is set by the buttons. a bigger system font size or the text size of the app only grows the text
fun proxyTypography(heading: FontFamily, body: FontFamily) = Typography(
    displayLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 57.sp, lineHeight = 64.sp, letterSpacing = (-0.25).sp),
    displayMedium = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp),
    headlineMedium = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = body, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

val ProxyTypography = proxyTypography(InconsolataHeadingFamily, ManropeFamily)

// ids, fingerprints, pairing codes
val MonoStyle: TextStyle
    get() = TextStyle(
        fontFamily = if (UiStore.mono == MonoFont.SYSTEM) FontFamily.Monospace else MonoFamily,
        fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp,
    )

// technical values (ids, addresses, key fingerprints, versions) 14/20 500: JetBrains Mono, or the system monospace when the user chose it. the
// screen "about" is drawn with the old MonoStyle (inside LegacyLook)
@androidx.compose.runtime.Composable
fun monoStyle(): TextStyle =
    if (LocalLegacyLook.current) MonoStyle
    else TextStyle(
        fontFamily = if (UiStore.mono == MonoFont.SYSTEM) FontFamily.Monospace else JetBrainsMonoFamily,
        fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp,
    )

// small technical value 12/16 500 (section 6)
@androidx.compose.runtime.Composable
fun monoStyleSmall(): TextStyle = monoStyle().let { if (LocalLegacyLook.current) it else it.copy(fontSize = 12.sp, lineHeight = 16.sp) }
