package dev.proxylink.ui.components

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.material3.LocalContentColor
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import dev.proxylink.ui.theme.LocalLegacyLook
import dev.proxylink.ui.theme.BackgroundColors
import dev.proxylink.ui.theme.BackgroundStore
import dev.proxylink.ui.theme.BackgroundType
import dev.proxylink.ui.theme.GlassMode
import dev.proxylink.ui.theme.GlassStore
import dev.proxylink.ui.theme.MotionStore
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------------------------------------------
// One glass material for the whole app, in three quiet levels:
//   SURFACE     cards and panels: soft blur, a hairline edge, almost no shadow
//   INTERACTIVE buttons, tiles, fields, nav controls: a little more depth, reacts to a press (a touch more light, a small soft growth)
//   FLOATING    dialogs, sheets and the navigation bar: stronger separation from what is behind (more blur and cover, a soft shadow), NOT more shine
// The look is deliberately calm: the edge is a thin directional hairline (light where the light falls, the theme's outline on the other
// side), the shine is a faint soft light on the top inside, the depth is a soft shadow outside; no white frames, light bars, chrome, neon
// glow or gel bubbles. Text and icons are always drawn after the glass, sharp.
//
// Where the blur comes from (what is REAL):
//   - panels, tiles, buttons, fields: the BACKGROUND of the app (solid or gradient) behind the surface, blurred and slightly saturated
//   - the navigation bar: the background AND the screen content that scrolls under it (the content is recorded into its own layer;
//     the bar is not inside that layer, so it never captures itself)
//   - dialogs and the share sheet: a blur of everything behind the window, done by the system compositor (cross-window blur); the card
//     above is only a tint. It exists only where the system allows it
// Where it is NOT real: a surface inside another glass surface is not blurred again (it only keeps a light tint and the edge), the
// translucent stand-in has no blur at all, and an off effect is a plain surface. Each of these is named as such in the settings.
// A gentle lens (no chromatic aberration) bends the blurred backdrop near the edge of the controls that ask for it (buttons) and of the
// knob of a switch / slider while it is held; see the lens block below. Only in the real mode.
// ---------------------------------------------------------------------------------------------------------------------------------

enum class GlassLevel { SURFACE, INTERACTIVE, FLOATING }

class Backdrop(val background: GraphicsLayer, val content: GraphicsLayer) {
    // where the backdrop starts on the screen; a surface is drawn relative to it
    var origin by mutableStateOf(Offset.Zero)
}

// null outside of the app window (the share sheet, dialogs): glass surfaces there use the stand-in or the system window blur
val LocalBackdrop = compositionLocalOf<Backdrop?> { null }

// true inside a glass surface: what sits in it does not blur again, it only keeps a light tint and an edge
val LocalInGlass = compositionLocalOf { false }

// v3: every surface is flat (solid fill, a plain outline), the background is solid, no blur, no shadow, no gradient. the code of the glass stays for now
// (it is switched off here in one place) and is removed later
private const val FLAT_ONLY = true

// puts the background (solid or the gradient) behind [content] and makes it available as the backdrop of the glass surfaces
@Composable
fun AppBackdrop(content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val layer = rememberGraphicsLayer()
    val contentLayer = rememberGraphicsLayer()
    val backdrop = remember(layer, contentLayer) { Backdrop(layer, contentLayer) }
    // the slow drift runs only while the app is in the foreground, only when it is switched on and animations are allowed
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var started by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, _ -> started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o) }
    }
    val drifting = !FLAT_ONLY && BackgroundStore.animate && MotionStore.active && BackgroundStore.type == BackgroundType.GRADIENT && started
    val phase = if (drifting) slowPhase() else 0.5f
    val dark = c.background.luminance() < 0.5f
    Box(Modifier.fillMaxSize().onGloballyPositioned { backdrop.origin = it.positionInRoot() }) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                layer.record(this, layoutDirection, size.toIntSize()) { drawAppBackground(c.background, c.primary, c.secondary, dark, phase) }
                drawLayer(layer)
            },
        )
        CompositionLocalProvider(LocalBackdrop provides backdrop) { content() }
    }
}

// records what the node draws (the screens of the app) into the content layer, so that an overlay (the navigation bar) can blur what scrolls
// under it. the overlay must not be inside this node
@Composable
fun Modifier.captureContent(): Modifier {
    val layer = LocalBackdrop.current?.content ?: return this
    return this.drawWithContent {
        layer.record(this, layoutDirection, size.toIntSize()) { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }
}

// 0..1..0 over four minutes: the gradient moves by a few degrees at most, nobody should see it move
@Composable
private fun slowPhase(): Float {
    val t = rememberInfiniteTransition(label = "drift")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(120_000, easing = LinearEasing), RepeatMode.Reverse), label = "phase")
    return v
}

private fun DrawScope.drawAppBackground(bg: Color, primary: Color, secondary: Color, dark: Boolean, phase: Float) {
    drawRect(bg)
    if (FLAT_ONLY || BackgroundStore.type != BackgroundType.GRADIENT) return
    val g = BackgroundStore.gradient
    // the one decoration of PROXYglass "Spoj" (drawn after the gradient, see below), only with the effects on
    val f = (g.intensity ?: BackgroundStore.intensities[BackgroundStore.intensity])
    // two or three colors: the ones of the theme (or the ones a theme file brought), or the accent / the second color alone
    val own = if (dark) g.dark else g.light
    val a: Color
    val b: Color
    when {
        BackgroundStore.colors == BackgroundColors.THEME && own != null && own.size >= 2 -> { a = own.first(); b = own.last() }
        BackgroundStore.colors == BackgroundColors.SECONDARY -> { a = secondary; b = secondary }
        BackgroundStore.colors == BackgroundColors.PRIMARY -> { a = primary; b = primary }
        else -> { a = primary; b = secondary }
    }
    val colors = if (BackgroundStore.colors == BackgroundColors.THEME && own != null && own.size == 3) {
        listOf(lerp(bg, own[0], f), lerp(bg, own[1], f * 0.5f), lerp(bg, own[2], f))
    } else listOf(lerp(bg, a, f), bg, lerp(bg, b, f * 0.8f))
    // the angle drifts by +-4 degrees, the middle stop by +-4 percent; with the drift off both stay where they are
    val angle = (g.angle + (phase - 0.5f) * 8f) * (PI.toFloat() / 180f)
    val half = kotlin.math.hypot(size.width, size.height) / 2f
    val dx = cos(angle) * half
    val dy = sin(angle) * half
    val center = Offset(size.width / 2f, size.height / 2f)
    val mid = 0.5f + (phase - 0.5f) * 0.08f
    drawRect(
        Brush.linearGradient(
            colorStops = arrayOf(0f to colors[0], mid to colors[1], 1f to colors[2]),
            start = center - Offset(dx, dy), end = center + Offset(dx, dy),
        ),
    )
    if (GlassStore.mode != GlassMode.SOLID) {
        drawWaves(primary)
        drawLogoOutline(primary.copy(alpha = 0.05f))
    }
}

// two static waves along the bottom edge (LAB_UI_PODKLADY 5.1): the accent color of the theme at 6 % (back) and 10 % (front), closed by the bottom edge.
// the zone starts at about 78 % of the height; the bottom bar covers part of it. no movement, no setting of its own: they are part of the gradient
// background and go away with it (background "one color"). the strongest tint is far below the limit where text would drop under 4.5:1 (about 36 %)
private fun DrawScope.drawWaves(accent: Color) {
    val w = size.width
    val h = size.height
    // the curves are in units of the width and the height (cubic Bezier segments; the second segment of each wave is the smooth continuation of the first)
    fun wave(y0: Float, c1: Offset, c2: Offset, p1: Offset, s1: Offset, s2: Offset, p2: Offset, color: Color) {
        val path = Path().apply {
            moveTo(0f, y0 * h)
            cubicTo(c1.x * w, c1.y * h, c2.x * w, c2.y * h, p1.x * w, p1.y * h)
            cubicTo(s1.x * w, s1.y * h, s2.x * w, s2.y * h, p2.x * w, p2.y * h)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(path, color)
    }
    // back: M 0,.80  C .22,.74 .48,.88 .74,.82  S .92,.78 1,.80   (the reflected control point of S is 1.00,.76)
    wave(0.80f, Offset(0.22f, 0.74f), Offset(0.48f, 0.88f), Offset(0.74f, 0.82f), Offset(1.00f, 0.76f), Offset(0.92f, 0.78f), Offset(1f, 0.80f), accent.copy(alpha = 0.06f))
    // front: M 0,.89  C .28,.84 .52,.95 .78,.90  S .94,.87 1,.89   (the reflected control point of S is 1.04,.85)
    wave(0.89f, Offset(0.28f, 0.84f), Offset(0.52f, 0.95f), Offset(0.78f, 0.90f), Offset(1.04f, 0.85f), Offset(0.94f, 0.87f), Offset(1f, 0.89f), accent.copy(alpha = 0.10f))
}

// the outline of the geometry of the logo (the two brackets and the bridge, from the original svg: 100 x 100 units, stroke centers), about
// 520 dp wide, a 1.5 dp line, the center on the right edge at about 62 % of the height, so half of it is cut off by the screen. no movement
private fun DrawScope.drawLogoOutline(color: Color) {
    val k = 520.dp.toPx() / 50f                       // the glyph is about 50 units wide (x 25 to 75)
    val cx = size.width
    val cy = size.height * 0.62f
    val line = Stroke(width = 1.5.dp.toPx())
    translate(cx - 50f * k, cy - 50f * k) {
        scale(k, k, pivot = Offset.Zero) {
            val left = Path().apply { moveTo(47.5f, 39.75f); lineTo(38f, 39.75f); arcTo(Rect(27.75f, 39.75f, 48.25f, 60.25f), 270f, -180f, false); lineTo(47.5f, 60.25f) }
            val right = Path().apply { moveTo(52.5f, 39.75f); lineTo(62f, 39.75f); arcTo(Rect(51.75f, 39.75f, 72.25f, 60.25f), 270f, 180f, false); lineTo(52.5f, 60.25f) }
            drawPath(left, color, style = Stroke(width = line.width / k))
            drawPath(right, color, style = Stroke(width = line.width / k))
            drawRoundRect(color, topLeft = Offset(39.5f, 47.25f), size = Size(21f, 5.5f), cornerRadius = CornerRadius(1f), style = Stroke(width = line.width / k))
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------

private class LevelStyle(val blur: Float, val cover: Float, val shadowDp: Float, val shadowAlpha: Float)

private fun GlassLevel.style() = when (this) {
    GlassLevel.SURFACE -> LevelStyle(blur = 0.9f, cover = 0f, shadowDp = 0f, shadowAlpha = 0f)
    GlassLevel.INTERACTIVE -> LevelStyle(blur = 0.7f, cover = 0.04f, shadowDp = 3f, shadowAlpha = 0.10f)
    GlassLevel.FLOATING -> LevelStyle(blur = 1.6f, cover = 0.14f, shadowDp = 16f, shadowAlpha = 0.18f)
}

private enum class Look { REAL, STAND_IN, FLAT, WINDOW, SOLID }

// The glass behind the content of this node.
//  [level]       how deep it is (see above)
//  [press]       0..1, a held surface gets a little more light
//  [tint]        a filled control: the accent color covers the glass ([tintAmount] of it); the blur stays under it
//  [overContent] the surface sits over scrolling content (the navigation bar): the blur sees the content as well, not only the background
//  [lens]        a gentle lens at the rim of the blurred backdrop (real glass only; stronger while pressed); round and rectangular shapes
//  [windowBlur]  the surface lies on a window that the system blurs behind it (a dialog, the share sheet): true = real system blur is on,
//                false = it is not, so the surface covers more (the stand-in); nothing of the app is sampled in that case
// Real glass needs a backdrop (inside the app window), no glass around it and the effect not switched down; otherwise the look falls back
// to a stand-in or a flat tint. The content of the node is never blurred or tinted.
@Composable
fun Modifier.glass(
    shape: Shape,
    level: GlassLevel = GlassLevel.SURFACE,
    press: State<Float>? = null,
    tint: Color? = null,
    tintAmount: Float = 0.88f,
    overContent: Boolean = false,
    lens: Boolean = false,
    windowBlur: Boolean? = null,
): Modifier {
    val backdrop = LocalBackdrop.current
    val nested = LocalInGlass.current
    val c = MaterialTheme.colorScheme
    val dark = c.background.luminance() < 0.5f
    // the three levels keep their own character; the theme may give the INTERACTIVE one its own numbers (glass_button)
    val spec = if (level == GlassLevel.INTERACTIVE) GlassStore.buttonSpec else GlassStore.spec
    val ls = level.style()
    val look = when {
        FLAT_ONLY || GlassStore.mode == GlassMode.SOLID -> Look.SOLID
        windowBlur != null -> Look.WINDOW
        nested -> Look.FLAT
        GlassStore.mode == GlassMode.REAL && backdrop != null -> Look.REAL
        else -> Look.STAND_IN
    }
    val layer = rememberGraphicsLayer()
    val painter = remember { LensPainter() }
    var pos by remember { mutableStateOf(Offset.Zero) }
    val surface = c.surfaceContainer
    val accent = c.primary
    val edge = c.outlineVariant
    // PROXYglass "Spoj": the cards (SURFACE) get a soft shadow in the real mode, and every surface a vertical hairline (lighter at the top,
    // fainter at the bottom). the screen "about" keeps the old look (LocalLegacyLook)
    val legacy = LocalLegacyLook.current
    val hairTop = c.onSurface.copy(alpha = if (dark) 0.14f else 0.16f)
    val hairBottom = c.onSurface.copy(alpha = if (dark) 0.05f else 0.06f)
    return this
        .then(if (look == Look.REAL) Modifier.onGloballyPositioned { val p = it.positionInRoot(); if (p != pos) pos = p } else Modifier)
        .drawBehind {
            val p = press?.value ?: 0f
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }

            // 1) the soft shadow, only outside of the shape (the glass is translucent, so nothing is drawn under it)
            // a card casts a soft shadow (about 0/8 dp offset, 24 dp spread, black 0.28) only with the real glass; the other looks keep it flat
            val shadowDp = if (!legacy && level == GlassLevel.SURFACE && look == Look.REAL) 24f else ls.shadowDp
            val shadowAlpha = if (!legacy && level == GlassLevel.SURFACE && look == Look.REAL) 0.28f else ls.shadowAlpha
            if (shadowDp > 0f && look != Look.FLAT && look != Look.SOLID) {
                val r = shadowDp * density
                drawIntoCanvas { canvas ->
                    val paint = androidx.compose.ui.graphics.Paint()
                    paint.color = Color.Black
                    paint.asFrameworkPaint().setShadowLayer(r, 0f, r * 0.35f, Color.Black.copy(alpha = shadowAlpha * (1f + 0.3f * p)).toArgb())
                    clipPath(path, ClipOp.Difference) { canvas.drawPath(path, paint) }
                }
            }

            // 2) the blurred background (or background and content) behind the surface, slightly saturated, clipped to the shape
            if (look == Look.REAL && backdrop != null) {
                val blurPx = spec.blurDp * ls.blur * density
                if (blurPx > 0.5f) {
                    layer.record(this, layoutDirection, size.toIntSize()) {
                        translate(-(pos.x - backdrop.origin.x), -(pos.y - backdrop.origin.y)) {
                            drawLayer(backdrop.background)
                            if (overContent) drawLayer(backdrop.content)
                        }
                    }
                    val lensAmount = if (lens) 5.dp.toPx() * (1f + 0.6f * p) else 0f
                    val lensRadius = when (outline) {
                        is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                        is Outline.Rectangle -> 0f
                        else -> -1f
                    }
                    val lensEffect = if (lensAmount > 0.5f && lensRadius >= 0f) {
                        painter.effect(
                            0f, 0f, size.width, size.height, size.width, size.height, lensRadius,
                            min(12.dp.toPx(), min(size.width, size.height) / 2f), lensAmount, blurPx,
                        )
                    } else null
                    layer.renderEffect = lensEffect ?: BlurEffect(blurPx, blurPx, TileMode.Clamp)
                    layer.colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.15f) })
                    clipPath(path) { drawLayer(layer) }
                }
            }

            // 3) the tint over it: the color of the surface with a touch of the accent, or the accent itself for a filled control
            val fill: Color = when {
                tint != null -> if (look == Look.SOLID) tint else tint.copy(alpha = tintAmount.coerceIn(0f, 1f))
                look == Look.REAL -> lerp(surface, accent, spec.tint * 0.5f).copy(alpha = (spec.opacity + ls.cover + 0.08f * p).coerceAtMost(0.97f))
                look == Look.STAND_IN -> lerp(surface, accent, spec.tint * 0.3f).copy(alpha = (0.80f + ls.cover * 0.5f + 0.06f * p).coerceAtMost(0.97f))
                look == Look.FLAT -> surface.copy(alpha = 0.34f + 0.05f * p)
                look == Look.WINDOW -> surface.copy(alpha = if (windowBlur == true) 0.66f else 0.95f)
                else -> surface
            }
            drawPath(path, fill)

            if (look != Look.SOLID) {
                // 4) a faint soft light on the top inside and a faint shade at the bottom inside: depth without shine
                val hi = (if (dark) 0.07f else 0.30f) * spec.highlight * (1f + 0.6f * p)
                val lo = if (dark) 0.10f else 0.05f
                clipPath(path) {
                    drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = hi.coerceAtMost(0.5f)), 0.38f to Color.Transparent))
                    drawRect(Brush.verticalGradient(0.72f to Color.Transparent, 1f to Color.Black.copy(alpha = lo)))
                }
            }
            // 5) the edge: a thin directional hairline, light where the light falls (upper left), the outline of the theme on the other side
            val litA = (if (dark) 0.22f else 0.80f) * spec.border
            val litB = (if (dark) 0.05f else 0.20f) * spec.border
            drawOutline(
                outline,
                if (look == Look.SOLID) androidx.compose.ui.graphics.SolidColor(edge) else if (legacy) Brush.linearGradient(
                    0f to Color.White.copy(alpha = litA), 0.45f to Color.White.copy(alpha = litB), 1f to edge.copy(alpha = if (dark) 0.55f else 0.85f),
                    start = Offset.Zero, end = Offset(size.width, size.height),
                ) else Brush.verticalGradient(
                    0f to hairTop.copy(alpha = (hairTop.alpha * spec.border).coerceIn(0f, 1f)),
                    1f to hairBottom.copy(alpha = (hairBottom.alpha * spec.border).coerceIn(0f, 1f)),
                ),
                style = Stroke(1.dp.toPx()),
            )
        }
}

// ---------------------------------------------------------------------------------------------------------------------------------


// ---------------------------------------------------------------------------------------------------------------------------------
// The lens. One small AGSL shader (RuntimeShader, api 33 = minSdk of the app, no library) that bends what lies behind a rounded shape near
// its edge: inside a band of [height] px along the edge the picture is taken from up to [amount] px further OUT, so the rim of the surface
// shows a little of its surroundings, like the rim of a thick glass lens. The middle is not touched, there is no color split (no chromatic
// aberration). It is applied to the blurred backdrop of a glass surface (buttons) and to the knob of a switch / slider while it is held.
// It exists only while the glass is in the real mode (see GlassStore.mode); in the stand-in and off modes nothing of it is drawn.
// On a calm background the effect is quiet by design (there is little to bend); it shows best over a gradient, a track or a tick.
// ---------------------------------------------------------------------------------------------------------------------------------

private const val LENS_AGSL = """
uniform shader src;
uniform float2 origin;
uniform float2 size;
uniform float2 bounds;
uniform float radius;
uniform float height;
uniform float amount;
uniform float magnify;
half4 main(float2 p) {
    float2 c = origin + size * 0.5;
    float2 d = p - c;
    float r = min(radius, min(size.x, size.y) * 0.5);
    float2 q = abs(d) - (size * 0.5 - float2(r));
    float2 m = max(q, float2(0.0));
    float depth = -(length(m) + min(max(q.x, q.y), 0.0) - r);
    if (depth <= 0.0) return src.eval(p);
    float u = clamp(depth / (min(size.x, size.y) * 0.5), 0.0, 1.0);
    float2 base = c + d * (1.0 - magnify * u * u);
    float t = depth >= height ? 0.0 : 1.0 - depth / height;
    float2 s = float2(d.x < 0.0 ? -1.0 : 1.0, d.y < 0.0 ? -1.0 : 1.0);
    float2 n;
    if (m.x > 0.0 || m.y > 0.0) n = normalize(m) * s;
    else if (q.x > q.y) n = float2(s.x, 0.0);
    else n = float2(0.0, s.y);
    float2 uv = clamp(base + n * amount * t * t, float2(0.5), bounds - float2(0.5));
    return src.eval(uv);
}
"""

// builds (and keeps) the render effect of the lens, optionally after a blur; it is rebuilt only when a number changes
class LensPainter {
    private val shader by lazy { android.graphics.RuntimeShader(LENS_AGSL) }
    private var key: List<Float>? = null
    private var cached: androidx.compose.ui.graphics.RenderEffect? = null
    // when the shader cannot be built on a device, the lens stays off for good and the plain blur / disc is used (the fallback)
    private var failed = false

    // [ox], [oy], [w], [h]: the shape inside the layer; [lw], [lh]: the size of the layer; the rest in px
    fun effect(ox: Float, oy: Float, w: Float, h: Float, lw: Float, lh: Float, radius: Float, height: Float, amount: Float, blur: Float, magnify: Float = 0f): androidx.compose.ui.graphics.RenderEffect? {
        if (failed) return null
        val k = listOf(ox, oy, w, h, lw, lh, radius, height, amount, blur, magnify)
        val old = cached
        if (old != null && k == key) return old
        return try {
        shader.setFloatUniform("origin", ox, oy)
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("bounds", lw, lh)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("height", height)
        shader.setFloatUniform("amount", amount)
        shader.setFloatUniform("magnify", magnify)
        var e = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "src")
        if (blur > 0.5f) {
            e = android.graphics.RenderEffect.createChainEffect(e, android.graphics.RenderEffect.createBlurEffect(blur, blur, android.graphics.Shader.TileMode.CLAMP))
        }
        val result = e.asComposeRenderEffect()
        key = k; cached = result
        result
        } catch (t: Throwable) { failed = true; null }
    }
}

// the lens is drawn only with the real glass (not in the stand-in, not when the effect is off)
val lensAvailable: Boolean get() = GlassStore.mode == GlassMode.REAL

class LensKnob(val layer: GraphicsLayer, val painter: LensPainter)

@Composable
fun rememberLensKnob(): LensKnob {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LensKnob(layer, LensPainter()) }
}

// a round lens over the knob at [center] ([radius] px), faded in by [strength] 0..1 (a held knob). [paintBehind] paints what lies behind the
// knob (the track) in the coordinates of the whole control; the lens bends it by up to [amount] px at the rim. the knob keeps a part of its
// own color (the lens layer is not fully opaque), so it never vanishes
fun DrawScope.drawLensKnob(k: LensKnob, center: Offset, radius: Float, amount: Float, strength: Float, paintBehind: DrawScope.() -> Unit) {
    if (strength <= 0.01f || amount <= 0.5f || !lensAvailable) return
    val m = amount + 2f
    val side = ((radius + m) * 2f).toInt().coerceAtLeast(2)
    val left = center.x - radius - m
    val top = center.y - radius - m
    val effect = k.painter.effect(m, m, radius * 2f, radius * 2f, side.toFloat(), side.toFloat(), radius, radius * 0.9f, amount, 0f) ?: return
    k.layer.record(this, layoutDirection, IntSize(side, side)) {
        translate(-left, -top) { paintBehind() }
    }
    k.layer.renderEffect = effect
    k.layer.alpha = (0.7f * strength).coerceIn(0f, 1f)
    val clip = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, radius)) }
    clipPath(clip) { translate(left, top) { drawLayer(k.layer) } }
}

// ---------------------------------------------------------------------------------------------------------------------------------

// the knob ("bead") of the switch and the sliders when it is not glass: a light disc inside a thin ring of the background color, so it reads on
// the accent fill and on the dark track alike (the ring separates it from both)
internal fun DrawScope.drawBead(c: ColorScheme, center: Offset, radius: Float) {
    drawCircle(c.background, radius, center)
    drawCircle(c.onSurface, radius - 2.dp.toPx(), center)
}

// THE REFERENCE OF REAL GLASS (the knob of StepSlider; nothing else uses it): a round bead that really bends what lies behind it. [paintBehind]
// paints the track (with its edge, fill and dots) in the coordinates of the control; the bead shows it MAGNIFIED about 1.4 times in the middle
// and, near the rim, taken from further out (the rim bends the edge and the dots of the track), through the AGSL lens above. no text is ever
// behind it, and nothing is blurred or distorted over text. on top: a light tint, a thin rim of light (brighter at the upper left) and a ring of
// the background color. returns false when the lens is not available (the glass is not in the real mode, or the shader could not be built),
// and the caller draws the solid bead instead
internal fun DrawScope.drawGlassBead(k: LensKnob, center: Offset, radius: Float, c: ColorScheme, paintBehind: DrawScope.() -> Unit): Boolean {
    if (!lensAvailable) return false
    val amount = radius * 0.32f
    val m = amount + 2f
    val side = ((radius + m) * 2f).toInt().coerceAtLeast(2)
    val left = center.x - radius - m
    val top = center.y - radius - m
    val effect = k.painter.effect(m, m, radius * 2f, radius * 2f, side.toFloat(), side.toFloat(), radius, radius * 0.55f, amount, 0f, 0.30f) ?: return false
    k.layer.record(this, layoutDirection, IntSize(side, side)) {
        translate(-left, -top) { paintBehind() }
    }
    k.layer.renderEffect = effect
    k.layer.alpha = 1f
    val clip = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, radius)) }
    clipPath(clip) {
        translate(left, top) { drawLayer(k.layer) }
        drawCircle(c.onSurface.copy(alpha = 0.14f), radius, center)
    }
    drawCircle(
        Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.75f), 0.5f to Color.White.copy(alpha = 0.25f), 1f to Color.White.copy(alpha = 0.45f),
            start = Offset(center.x - radius, center.y - radius), end = Offset(center.x + radius, center.y + radius),
        ),
        radius - 0.75.dp.toPx(), center, style = Stroke(1.5.dp.toPx()),
    )
    drawCircle(c.background.copy(alpha = 0.9f), radius + 1.dp.toPx(), center, style = Stroke(2.dp.toPx()))
    return true
}

// how far a surface is pressed, 0..1. it follows the finger softly (a spring without overshoot unless the theme asks for some); with
// animations off it jumps, so the response is still visible
@Composable
fun rememberPress(source: InteractionSource): State<Float> {
    val pressed by source.collectIsPressedAsState()
    val spec = if (MotionStore.active) {
        spring<Float>(dampingRatio = (1f - MotionStore.bounce).coerceIn(0.7f, 1f), stiffness = Spring.StiffnessMedium)
    } else snap()
    return animateFloatAsState(if (pressed) 1f else 0f, spec, label = "press")
}

// the whole component (icon and text included) grows a little while it is held and settles back softly. the growth is limited so that
// the component can never reach past its own gap: each side grows by at most [maxGrow] (the gap to the neighbour divided by two, minus a
// little), so it cannot cover the next control or be cut off, and a small gap gives a small growth, not an overlap
fun Modifier.pressScale(press: State<Float>, maxGrow: Dp = 2.dp): Modifier = graphicsLayer {
    val p = press.value
    if (p > 0f && MotionStore.active) {
        val big = max(size.width, size.height).coerceAtLeast(1f)
        val grow = min(0.035f * MotionStore.spec.pressGrow, 2f * maxGrow.toPx() / big)
        val s = 1f + p * grow
        scaleX = s; scaleY = s
    }
}

// ---------------------------------------------------------------------------------------------------------------------------------
// Dialogs. The system blurs everything behind the dialog window (cross-window blur), the card is a FLOATING glass tint over it. When the
// system does not allow that blur (the setting is off, a low-end device, battery saver) the effect is switched off by the user, the card
// covers more (the stand-in) and the screen behind is only dimmed more. Same parameters as the Material dialog it replaces.
// ---------------------------------------------------------------------------------------------------------------------------------

fun applyWindowBlur(window: Window, real: Boolean, radiusPx: Int = 56) {
    if (real && !FLAT_ONLY) {
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.also { it.blurBehindRadius = radiusPx }
        window.setDimAmount(0.16f)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.setDimAmount(0.5f)
    }
}

@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    if (!dev.proxylink.ui.theme.LocalLegacyLook.current) { SpojDialog(onDismissRequest, confirmButton, modifier, dismissButton, title, text); return }
    val real = GlassStore.mode == GlassMode.REAL && GlassStore.windowBlur
    val density = LocalContext.current.resources.displayMetrics.density
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.let { applyWindowBlur(it, real, (28 * density).toInt()) } }
        // nothing of the app window is sampled here (a dialog is another window), and the bottom bar inset does not apply
        CompositionLocalProvider(LocalBackdrop provides null, LocalInGlass provides false, LocalBottomBarInset provides 0.dp) {
            Column(
                modifier.padding(horizontal = 24.dp).widthIn(max = 560.dp).fillMaxWidth()
                    .glass(MaterialTheme.shapes.extraLarge, GlassLevel.FLOATING, windowBlur = real)
                    .padding(24.dp),
            ) {
                CompositionLocalProvider(LocalInGlass provides true) {
                    if (title != null) {
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) { Box(Modifier.padding(bottom = 16.dp)) { title() } }
                    }
                    if (text != null) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { Box(Modifier.padding(bottom = 24.dp)) { text() } }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}

// a dialog of the final spec (8.11): a solid raised card, the extra-large corner, the soft shadow e2 (0 4 12, 32 % / 12 %), padding 28 dp, no blur of what
// is behind it, only the scrim (dim) of the theme. enters with a fade and a scale .96 -> 1 in 160 ms. the order and the places of the buttons are the
// same as before. the title is the section title in text, the body the plain text in text-2
@Composable
private fun SpojDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier,
    dismissButton: (@Composable () -> Unit)?, title: (@Composable () -> Unit)?, text: (@Composable () -> Unit)?,
) {
    val sc = dev.proxylink.ui.theme.Spoj.colors
    val shape = dev.proxylink.ui.theme.SpojShapes.xl
    var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    val t by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f, dev.proxylink.ui.theme.Spoj.anim(160), label = "dialogIn")
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let {
                it.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                it.setDimAmount(sc.scrim.alpha)
            }
        }
        CompositionLocalProvider(LocalBackdrop provides null, LocalInGlass provides false, LocalBottomBarInset provides 0.dp, LocalOnRaised provides true) {
            Column(
                modifier.padding(horizontal = 24.dp).widthIn(max = 560.dp).fillMaxWidth()
                    .graphicsLayer { alpha = t; scaleX = 0.96f + 0.04f * t; scaleY = 0.96f + 0.04f * t }
                    .androidx_shadow(shape, sc.shadow.copy(alpha = if (sc.dark) 0.32f else 0.12f))
                    .background(sc.raised, shape)
                    .padding(28.dp),
            ) {
                if (title != null) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides sc.text) {
                        ProvideTextStyle(MaterialTheme.typography.titleLarge) { Box(Modifier.padding(bottom = 16.dp)) { title() } }
                    }
                }
                if (text != null) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides sc.text2) {
                        ProvideTextStyle(MaterialTheme.typography.bodyLarge) { Box(Modifier.padding(bottom = 24.dp)) { text() } }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

private fun Modifier.androidx_shadow(shape: androidx.compose.ui.graphics.Shape, color: androidx.compose.ui.graphics.Color): Modifier =
    this   // v3: no shadows (the dialog is told apart by its edge, not by a shadow)
