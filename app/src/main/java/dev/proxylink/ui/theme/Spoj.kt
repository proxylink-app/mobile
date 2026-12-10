package dev.proxylink.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

// Visual spec "Clanek" (final): the named color tokens of section 3. Components read ONLY these (no hex in components). The built-in theme "brand"
// supplies the fixed values of 3.1 / 3.2; every other theme (user themes, mono light) gets them from deriveSpojColors (3.3), the one place where
// colors are computed from a theme.
@Immutable
class SpojColors(
    val dark: Boolean,
    val bg: Color, val inset: Color, val card: Color, val raised: Color, val raisedHigh: Color,
    val text: Color, val text2: Color, val text3: Color,
    val outline: Color, val outlineStrong: Color, val outlineControl: Color,
    val accent: Color, val accentUi: Color, val accentPressed: Color, val accentEdge: Color, val onAccent: Color,
    val accentText: Color, val accentContainer: Color, val accentContainerActive: Color,
    val plate: Color, val onPlate: Color, val track: Color, val thumbOn: Color, val thumbOnIcon: Color, val focusRing: Color,
    val info: Color, val warning: Color, val error: Color, val errorContainer: Color, val errorOutline: Color,
    val destructiveFill: Color, val destructivePressed: Color, val destructiveEdge: Color, val onDestructive: Color,
    val disabledFill: Color, val disabledText: Color, val scrim: Color, val shadow: Color,
)

val LocalSpoj = staticCompositionLocalOf<SpojColors> { SpojBuiltIn.dark }

object Spoj {
    val colors: SpojColors @Composable @ReadOnlyComposable get() = LocalSpoj.current

    // durations (ms) and the standard curve of section 9
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Enter = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    fun <T> anim(ms: Int, easing: androidx.compose.animation.core.Easing = Standard): FiniteAnimationSpec<T> =
        if (MotionStore.active) tween(ms, easing = easing) else snap()
}

// built-in values: Brand (dark, light) and Monochrome (dark) of the spec "redesign UI 3.0.0". what the spec does not name (raised surfaces, accent
// container, pressed and edge colors, destructive, scrim) keeps the earlier values or is derived from the named ones
object SpojBuiltIn {
    private fun c(hex: Long) = Color(0xFF000000 or hex)
    val dark = SpojColors(
        dark = true,
        bg = c(0x111827), inset = c(0x111827), card = c(0x1F2937), raised = c(0x1F2937), raisedHigh = c(0x374151),
        text = c(0xF9FAFB), text2 = c(0x9CA3AF), text3 = c(0x9CA3AF),
        outline = c(0x374151), outlineStrong = c(0x4B5563), outlineControl = c(0x4B5563),
        accent = c(0x22C55E), accentUi = c(0x22C55E), accentPressed = c(0x16A34A), accentEdge = c(0x15803D), onAccent = c(0x052E16),
        accentText = c(0x4ADE80), accentContainer = c(0x374151), accentContainerActive = c(0x4B5563),
        plate = c(0x111827), onPlate = c(0x22C55E), track = c(0x4B5563), thumbOn = c(0x052E16), thumbOnIcon = c(0x22C55E), focusRing = c(0x4ADE80),
        info = c(0x60A5FA), warning = c(0xFBBF24), error = c(0xF87171), errorContainer = c(0x40222F), errorOutline = c(0x5B2A38),
        destructiveFill = c(0xDC2626), destructivePressed = c(0xB91C1C), destructiveEdge = c(0x991B1B), onDestructive = c(0xFFFFFF),
        disabledFill = c(0x1F2937), disabledText = c(0x6B7280), scrim = Color(0x8F000000), shadow = Color.Black,
    )
    val light = SpojColors(
        dark = false,
        bg = c(0xF9FAFB), inset = c(0xF9FAFB), card = c(0xF3F4F6), raised = c(0xFFFFFF), raisedHigh = c(0xE5E7EB),
        text = c(0x111827), text2 = c(0x4B5563), text3 = c(0x4B5563),
        outline = c(0xE5E7EB), outlineStrong = c(0x9CA3AF), outlineControl = c(0x9CA3AF),
        accent = c(0x22C55E), accentUi = c(0x139A43), accentPressed = c(0x16A34A), accentEdge = c(0x15803D), onAccent = c(0x111827),
        accentText = c(0x15803D), accentContainer = c(0xDCFCE7), accentContainerActive = c(0xBBF7D0),
        plate = c(0x111827), onPlate = c(0x22C55E), track = c(0x9CA3AF), thumbOn = c(0x111827), thumbOnIcon = c(0x22C55E), focusRing = c(0x15803D),
        info = c(0x1D4ED8), warning = c(0xB45309), error = c(0xB91C1C), errorContainer = c(0xFEE2E2), errorOutline = c(0xFCA5A5),
        destructiveFill = c(0xDC2626), destructivePressed = c(0xB91C1C), destructiveEdge = c(0x991B1B), onDestructive = c(0xFFFFFF),
        disabledFill = c(0xE5E7EB), disabledText = c(0x9CA3AF), scrim = Color(0x660F172A), shadow = c(0x0F172A),
    )
    val monoDark = SpojColors(
        dark = true,
        bg = c(0x000000), inset = c(0x000000), card = c(0x171717), raised = c(0x171717), raisedHigh = c(0x2A2A2A),
        text = c(0xFAFAFA), text2 = c(0xA3A3A3), text3 = c(0xA3A3A3),
        outline = c(0x2A2A2A), outlineStrong = c(0x525252), outlineControl = c(0x525252),
        accent = c(0xFAFAFA), accentUi = c(0xFAFAFA), accentPressed = c(0xD4D4D4), accentEdge = c(0xA3A3A3), onAccent = c(0x0A0A0A),
        accentText = c(0xFAFAFA), accentContainer = c(0x262626), accentContainerActive = c(0x333333),
        plate = c(0x000000), onPlate = c(0xFAFAFA), track = c(0x525252), thumbOn = c(0x0A0A0A), thumbOnIcon = c(0xFAFAFA), focusRing = c(0xFAFAFA),
        info = c(0xA3A3A3), warning = c(0xA3A3A3), error = c(0xF87171), errorContainer = c(0x40222F), errorOutline = c(0x5B2A38),
        destructiveFill = c(0xDC2626), destructivePressed = c(0xB91C1C), destructiveEdge = c(0x991B1B), onDestructive = c(0xFFFFFF),
        disabledFill = c(0x171717), disabledText = c(0x6B7280), scrim = Color(0x8F000000), shadow = Color.Black,
    )
}

// v3.0.0 quiet accent: in the dark theme the accent is kept for small marks (the status dot, the progress bar, the primary button, the text of the
// active navigation item), not for icons and titles. accentQuiet = icons and titles
val SpojColors.accentQuiet: Color get() = if (dark) text2 else accentText

// WCAG 2.x contrast ratio of two opaque colors (sRGB relative luminance)
fun spojContrast(a: Color, b: Color): Float {
    fun lum(c: Color): Float {
        fun ch(v: Float) = if (v <= 0.03928f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        return 0.2126f * ch(c.red) + 0.7152f * ch(c.green) + 0.0722f * ch(c.blue)
    }
    val la = lum(a); val lb = lum(b)
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

private fun darken(c: Color, f: Float) = lerp(c, Color.Black, f)
private fun over(c: Color, alpha: Float, base: Color) = c.copy(alpha = alpha).compositeOver(base)
private fun best(a: Color, b: Color, on: Color) = if (spojContrast(a, on) >= spojContrast(b, on)) a else b

// 3.3: the ONE function that computes the tokens a theme does not define. [s] is the theme's color scheme mapped as in 3.4 (background = bg,
// surfaceContainerLowest = inset, surfaceContainer = card, surfaceContainerHigh = raised, surfaceContainerHighest = raised-high, onSurface = text,
// onSurfaceVariant = text-2, outlineVariant = outline, outline = outline-control, primary = accent, error = error)
fun deriveSpojColors(s: ColorScheme, dark: Boolean): SpojColors {
    val base = if (dark) SpojBuiltIn.dark else SpojBuiltIn.light
    val bg = s.background; val inset = s.surfaceContainerLowest; val card = s.surfaceContainer
    val raised = s.surfaceContainerHigh; val raisedHigh = s.surfaceContainerHighest
    val text = s.onSurface; val text2 = s.onSurfaceVariant
    val outline = s.outlineVariant; val outlineControl = s.outline
    val accent = s.primary
    // text-3 (hint, placeholder): between text-2 and the surface, but not below 4.5:1 on raised
    var text3 = lerp(text2, card, 0.25f)
    var k = 0
    while ((spojContrast(text3, raised) < 4.5f || spojContrast(text3, card) < 4.5f) && k++ < 20) text3 = lerp(text3, text2, 0.25f)
    // outline-strong: the edge of secondary buttons and unselected chips, >= 3:1 on bg and card
    var outlineStrong = lerp(outlineControl, text2, 0.15f)
    k = 0
    while ((spojContrast(outlineStrong, bg) < 3f || spojContrast(outlineStrong, card) < 3f) && k++ < 20) outlineStrong = lerp(outlineStrong, text, 0.12f)
    // accent-ui: the accent; below 3:1 on card it is darkened by 6 % per step
    var accentUi = accent
    k = 0
    while (spojContrast(accentUi, card) < 3f && k++ < 30) accentUi = darken(accentUi, 0.06f)
    val onAccent = best(Color(0xFF052E16), Color.White, accent)
    // accent-text: lightened (dark theme) or darkened (light theme) until 4.5:1 on card
    // (stricter than 3.3: also 4.5:1 on the accent-container tint, where this text really sits)
    val container = over(accent, 0.16f, card)
    var accentText = accent
    k = 0
    while ((spojContrast(accentText, card) < 4.5f || spojContrast(accentText, container) < 4.5f) && k++ < 40) accentText = if (dark) lerp(accentText, Color.White, 0.08f) else darken(accentText, 0.08f)
    val plate = if (dark) inset else text
    var onPlate = accent
    if (spojContrast(onPlate, plate) < 3f) onPlate = accentText
    if (spojContrast(onPlate, plate) < 3f) onPlate = bg
    val thumbOn = onAccent
    var thumbOnIcon = accentText
    if (spojContrast(thumbOnIcon, thumbOn) < 3f) thumbOnIcon = text
    val error = s.error
    var destructiveFill = error
    var onDestructive = best(Color.White, Color(0xFF111827), destructiveFill)
    k = 0
    while (spojContrast(onDestructive, destructiveFill) < 4.5f && k++ < 30) {
        destructiveFill = darken(destructiveFill, 0.06f)
        onDestructive = best(Color.White, Color(0xFF111827), destructiveFill)
    }
    val disabledFill = raisedHigh
    // pressed accent: 12 % darker (3.3), but never so dark that the label loses 4.5:1 (when the label has it on the plain accent)
    var pressedF = 0.12f
    while (pressedF > 0f && spojContrast(onAccent, accent) >= 4.5f && spojContrast(onAccent, darken(accent, pressedF)) < 4.5f) pressedF -= 0.02f
    // error container: 16 % of error over card (3.3), thinner while the error text on it would drop under 4.5:1
    var errA = 0.16f
    while (errA > 0.06f && spojContrast(error, over(error, errA, card)) < 4.5f) errA -= 0.02f
    return SpojColors(
        dark = dark, bg = bg, inset = inset, card = card, raised = raised, raisedHigh = raisedHigh,
        text = text, text2 = text2, text3 = text3, outline = outline, outlineStrong = outlineStrong, outlineControl = outlineControl,
        accent = accent, accentUi = accentUi, accentPressed = darken(accent, pressedF.coerceAtLeast(0f)), accentEdge = darken(accent, 0.28f), onAccent = onAccent,
        accentText = accentText, accentContainer = over(accent, 0.16f, card), accentContainerActive = over(accent, 0.22f, card),
        plate = plate, onPlate = onPlate, track = outlineControl, thumbOn = thumbOn, thumbOnIcon = thumbOnIcon, focusRing = accentText,
        info = base.info, warning = base.warning, error = error, errorContainer = over(error, errA, card), errorOutline = over(error, 0.32f, card),
        destructiveFill = destructiveFill, destructivePressed = darken(destructiveFill, 0.12f), destructiveEdge = darken(destructiveFill, 0.28f),
        onDestructive = onDestructive, disabledFill = disabledFill, disabledText = lerp(disabledFill, text3, 0.55f),
        scrim = Color.Black.copy(alpha = if (dark) 0.56f else 0.40f), shadow = Color.Black,
    )
}

// section 4: the shape tokens, read from the user's shape choice (rounded by default, square stays a user choice)
object SpojShapes {
    private val square get() = ShapeStore.current == ShapeStyle.SQUARE
    val xs: Shape get() = RoundedCornerShape(ShapeStore.current.xs.dp)
    val sm: Shape get() = RoundedCornerShape(ShapeStore.current.s.dp)
    val md: Shape get() = RoundedCornerShape(ShapeStore.current.m.dp)
    // v3: cards are always 28 dp (extra large) in the round styles; only the square style keeps its small corners
    val lg: Shape get() = RoundedCornerShape(if (square) ShapeStore.current.l.dp else ProxyRadius.xxl)
    val xl: Shape get() = RoundedCornerShape(ShapeStore.current.xl.dp)
    val plate: Shape get() = RoundedCornerShape(if (square) 6.dp else 14.dp)
    val plateLg: Shape get() = RoundedCornerShape(if (square) 8.dp else 22.dp)
    val pill: Shape get() = if (square) RoundedCornerShape(6.dp) else RoundedCornerShape(50)
    val navTop: Shape get() = RoundedCornerShape(topStart = ShapeStore.current.xl.dp, topEnd = ShapeStore.current.xl.dp)
    val sheetTop: Shape get() = navTop
    fun plateDp() = if (square) 6.dp else 14.dp
    fun plateLgDp() = if (square) 8.dp else 22.dp
    val spojRadius get() = if (square) 1.dp else 2.dp
    val sliderTrackRadius get() = if (square) 2.dp else 4.dp
}
