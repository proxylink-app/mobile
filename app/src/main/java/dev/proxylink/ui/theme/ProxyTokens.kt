package dev.proxylink.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The numbers of PROXYglass "Spoj" that are not part of the material scheme: spacing, sizes, the motion helper and the colors that are DERIVED from the
// scheme of the active theme (so a user theme, schema 1 or 2, keeps its own colors: nothing here is a fixed green or a fixed dark palette).
// The corners come from MaterialTheme.shapes (xs 10, s 14, m 20, l 28, xl 36 by default; the user's corner choice scales all of them).
object ProxyTokens {
    // spacing (4 dp grid)
    val screenMargin: Dp = 16.dp
    val cardGap: Dp = 16.dp
    // v3 one set of spacing: 8 dp inside a group, 16 dp between groups and cards; the top bar of every page is at least 56 dp high
    val gap: Dp = 8.dp
    val section: Dp = 16.dp
    val headerHeight: Dp = 56.dp
    // v3 one logic of button heights: medium 56, small 40, extra small 32; every touch target is at least 48 dp
    val buttonMedium: Dp = 56.dp
    val buttonSmall: Dp = 40.dp
    val buttonXs: Dp = 32.dp
    val minTouch: Dp = 48.dp
    val touchMin: Dp = 48.dp

    // sizes
    val fieldMin: Dp = 56.dp
    // v3 action controls: the action button and the slide track are 56 dp high, the slide handle 64 dp, the icon square 40 dp, icons 24 dp
    val actionHeight: Dp = 56.dp
    val slideThumb: Dp = 64.dp
    val actionIconBox: Dp = 40.dp
    val iconSize: Dp = 24.dp

    // a duration that is 0 (an immediate change) when motion is off: by the theme, by the system setting of animations, or both
    fun <T> motion(ms: Int, easing: androidx.compose.animation.core.Easing = androidx.compose.animation.core.FastOutSlowInEasing): FiniteAnimationSpec<T> =
        if (MotionStore.active) tween(ms, easing = easing) else snap()
}

// the shape of the controls (buttons, filters, switches): the arcs of the logo, so a capsule with semicircular ends; the user's "square" corner
// choice keeps the small corners instead
@Composable
fun proxyControlShape(): androidx.compose.ui.graphics.Shape =
    if (ShapeStore.current == ShapeStyle.SQUARE) MaterialTheme.shapes.medium else androidx.compose.foundation.shape.RoundedCornerShape(50)

// colors derived from the scheme of the active theme
class ProxyColors(
    val accentLight: Color,        // links and focus (brand dark: about #4ADE80)
    val accentPressed: Color,      // a pressed accent surface (brand dark: about #16A34A)
    val accentTint: Color,         // the tint of a selected surface (accent, 12-16 %), already composited over the surface it lies on
    val accentTintStrong: Color,   // the same, a little stronger (selected filter)
    val hairlineTop: Color,        // the upper edge of a surface, lighter
    val hairlineBottom: Color,     // the lower edge, fainter
    val sheen: Color,              // the thin light line just inside the top edge
    val controlFill: Color,        // the fill of a secondary button
    val controlFillPressed: Color,
    val disabledFill: Color,
    val disabledText: Color,
    val fieldFill: Color,
    val switchOff: Color,          // the track of a switch that is off
    val shadow: Color,
)

@Composable
fun proxyColors(): ProxyColors {
    val c = MaterialTheme.colorScheme
    val dark = c.background.luminance() < 0.5f
    val on = c.onSurface
    val white = Color.White
    return ProxyColors(
        // links and the focus ring: lighter on a dark theme; on a light one the accent is darkened a little, so that it keeps 4.5:1 on a card
        accentLight = if (dark) lerp(c.primary, white, 0.18f) else lerp(c.primary, Color.Black, 0.15f),
        accentPressed = lerp(c.primary, Color.Black, if (dark) 0.17f else 0.20f),
        accentTint = c.primary.copy(alpha = 0.14f).compositeOver(c.surfaceContainer),
        accentTintStrong = c.primary.copy(alpha = 0.16f).compositeOver(c.surfaceContainer),
        hairlineTop = on.copy(alpha = if (dark) 0.14f else 0.16f),
        hairlineBottom = on.copy(alpha = if (dark) 0.05f else 0.06f),
        sheen = white.copy(alpha = if (dark) 0.04f else 0.30f),
        controlFill = on.copy(alpha = 0.06f),
        controlFillPressed = on.copy(alpha = 0.12f),
        disabledFill = c.onSurfaceVariant.copy(alpha = 0.16f),
        // only a really disabled control is dim: the secondary text color at about half strength (everything informational stays full strength)
        disabledText = c.onSurfaceVariant.copy(alpha = 0.55f),
        fieldFill = c.background.copy(alpha = 0.6f),
        switchOff = if (dark) lerp(c.surfaceContainerHighest, c.onSurface, 0.06f) else c.surfaceContainerHighest,
        shadow = Color.Black.copy(alpha = 0.28f),
    )
}
