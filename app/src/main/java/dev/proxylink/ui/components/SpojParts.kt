package dev.proxylink.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.proxylink.ui.theme.MotionStore
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.SpojShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The three signature elements of the final visual spec ("Clanek") and the shared small parts: icon plate (8.1), joint (8.2), keyboard-edge buttons (8.3),
// status icons (7) and the result mark (8.13). Everything is solid: no glass, no blur, no gradient. Colors come only from the tokens of Spoj.colors.

// true inside a surface that is itself `raised` (dialog, menu, sheet): a secondary button or an unselected chip there uses outline-control (8.3)
val LocalOnRaised = compositionLocalOf { false }

// ---- 8.1 the icon plate: a dark rounded square with a green symbol; selected: green fill, dark symbol. decorative (no touch area, no semantics)
@Composable
fun IconPlate(icon: ImageVector, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 40.dp, selected: Boolean = false, enabled: Boolean = true) {
    val s = Spoj.colors
    val fill by androidx.compose.animation.animateColorAsState(if (selected) s.accent else s.plate, Spoj.anim(160), label = "plateFill")
    val tint by androidx.compose.animation.animateColorAsState(
        if (!enabled) s.disabledText else if (selected) s.onAccent else s.onPlate, Spoj.anim(160), label = "plateTint",
    )
    Box(
        modifier.size(size).clip(SpojShapes.plate).background(fill, SpojShapes.plate).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(if (size >= 44.dp) 24.dp else 22.dp)) }
}

// ---- 8.2 the joint: a 24 x 4 dp link on the top edge of a selected card or tile, inside its bounds. scaleX 0 -> 1 in 180 ms, fade out 100 ms
@Composable
fun Modifier.spojJoint(selected: Boolean): Modifier {
    val s = Spoj.colors
    val grow by animateFloatAsState(if (selected) 1f else 0f, if (selected) Spoj.anim(180, Spoj.Enter) else Spoj.anim(100), label = "joint")
    val radius = SpojShapes.spojRadius
    return this.drawBehind {
        if (grow <= 0.001f) return@drawBehind
        val w = 24.dp.toPx() * grow
        drawRoundRect(
            s.accentUi.copy(alpha = if (selected) 1f else grow), topLeft = Offset((size.width - w) / 2f, 0f),
            size = Size(w, 4.dp.toPx()), cornerRadius = CornerRadius(radius.toPx()),
        )
    }
}

// ---- 8.3 buttons
enum class ButtonKind { PRIMARY, SECONDARY, TEXT, ICON, DESTRUCTIVE, DESTRUCTIVE_TONAL }

// the one button of the app: face + a reserved 2 dp at the bottom. primary and destructive have a solid 2 dp key edge under the face that the face
// sinks onto when pressed (80 ms down, 140 ms back); the others shrink to .98 (100 ms down, 140 ms back). no ripple, no shadow. the touch area is the
// whole box (>= 54 dp high). focus: a 2 dp ring 2 dp away from the shape
@Composable
internal fun SpojButton(
    onClick: () -> Unit, modifier: Modifier, enabled: Boolean, kind: ButtonKind,
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    active: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val s = Spoj.colors
    val onRaised = LocalOnRaised.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val focused by src.collectIsFocusedAsState()
    val shape: Shape = SpojShapes.md
    val keyEdge = kind == ButtonKind.PRIMARY || kind == ButtonKind.DESTRUCTIVE
    val down = pressed && enabled

    val sink by animateDpAsState(if (down && keyEdge) 2.dp else 0.dp, if (down) Spoj.anim(80) else Spoj.anim(140), label = "sink")
    val scale by animateFloatAsState(if (down && !keyEdge) 0.98f else 1f, if (down) Spoj.anim(100) else Spoj.anim(140), label = "pressScale")

    val fill: Color = when (kind) {
        ButtonKind.PRIMARY -> if (!enabled) s.disabledFill else if (down) s.accentPressed else s.accent
        ButtonKind.DESTRUCTIVE -> if (!enabled) s.disabledFill else if (down) s.destructivePressed else s.destructiveFill
        ButtonKind.SECONDARY -> if (!enabled) Color.Transparent else if (down) s.raisedHigh else s.raised
        ButtonKind.TEXT -> if (down && enabled) s.raised else Color.Transparent
        ButtonKind.ICON -> when {
            active && enabled -> s.accentContainer
            down && enabled -> s.raisedHigh
            else -> Color.Transparent
        }
        ButtonKind.DESTRUCTIVE_TONAL -> if (!enabled) s.disabledFill else if (down) lerp(s.errorContainer, Color.Black, 0.12f) else s.errorContainer
    }
    val textColor: Color = when {
        !enabled -> s.disabledText
        kind == ButtonKind.PRIMARY -> s.onAccent
        kind == ButtonKind.DESTRUCTIVE -> s.onDestructive
        kind == ButtonKind.SECONDARY -> s.text
        kind == ButtonKind.TEXT -> s.accentText
        kind == ButtonKind.ICON -> if (active) s.accentText else s.text2
        else -> s.error
    }
    val edge: Color? = when {
        !enabled -> null
        kind == ButtonKind.PRIMARY -> s.accentEdge
        kind == ButtonKind.DESTRUCTIVE -> s.destructiveEdge
        else -> null
    }
    val borderColor: Color? = when (kind) {
        ButtonKind.SECONDARY -> if (!enabled) s.outline else if (onRaised) s.outlineControl else s.outlineStrong
        ButtonKind.DESTRUCTIVE_TONAL -> if (enabled) s.errorOutline else null
        else -> null
    }
    val minH = if (kind == ButtonKind.ICON) 50.dp else 54.dp
    val minW = if (kind == ButtonKind.ICON) 48.dp else 64.dp

    Box(
        modifier
            .focusRing(focused && enabled, shape, s.focusRing)
            .defaultMinSize(minWidth = minW, minHeight = minH)
            .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .drawBehind {
                if (edge != null) {
                    val o = shape.createOutline(Size(size.width, size.height - 2.dp.toPx()), layoutDirection, this)
                    val r = (o as? androidx.compose.ui.graphics.Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
                    drawRoundRect(edge, topLeft = Offset(0f, 2.dp.toPx()), size = Size(size.width, size.height - 2.dp.toPx()), cornerRadius = CornerRadius(r, r))
                }
            }
            .padding(bottom = 2.dp),
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier
                .offset { IntOffset(0, sink.roundToPx()) }
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(shape).background(fill, shape)
                .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
                .padding(contentPadding),
            contentAlignment = Alignment.Center,
            propagateMinConstraints = true,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalContentColor provides textColor) {
                    ProvideTextStyle(
                        MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
                    ) { content() }
                }
            }
        }
    }
}

// text button (replaces the Material TextButton everywhere): accent-text label, no fill, raised when pressed
@Composable
fun AppTextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit,
) = SpojButton(onClick, modifier, enabled, ButtonKind.TEXT, contentPadding, content = content)

// icon button 48 x 48 dp (replaces the Material IconButton): text-2 icon, accent-text on accent-container when [active] (a toggled state)
@Composable
fun AppIconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = false,
    content: @Composable () -> Unit,
) = SpojButton(onClick, modifier, enabled, ButtonKind.ICON, PaddingValues(0.dp), active) { content() }

// the existing destructive actions: filled where a main button is today, tonal where a secondary / inline action is
@Composable
fun AppDestructiveButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    SpojButton(onClick, modifier, enabled, ButtonKind.DESTRUCTIVE, content = content)

@Composable
fun AppDestructiveTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    SpojButton(onClick, modifier, enabled, ButtonKind.DESTRUCTIVE_TONAL, content = content)

// ---- 7 status icons: always together with a text, never alone
enum class StatusKind { SUCCESS, ERROR, WARNING, INFO }

@Composable
fun StatusIcon(kind: StatusKind, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 24.dp) {
    val s = Spoj.colors
    val (icon, tint) = when (kind) {
        StatusKind.SUCCESS -> Icons.Rounded.CheckCircle to s.accentText
        StatusKind.ERROR -> Icons.Rounded.Error to s.error
        StatusKind.WARNING -> Icons.Rounded.Warning to s.warning
        StatusKind.INFO -> Icons.Rounded.Info to s.info
    }
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier.size(size))
}

// ---- 8.13 the result mark: a tick (done) or a cross (not done) on a plate with a 2 dp key edge. it replaces a static result icon where the app already
// announces a real result; it adds no state, no delay and no text (decorative: the existing text and its live region carry the result). plays once for
// a given result: after a redraw, a rotation or a restore it shows the end state at once; with animations off it shows the end state at once
@Composable
fun ResultMark(success: Boolean, modifier: Modifier = Modifier, large: Boolean = true) {
    val s = Spoj.colors
    var played by rememberSaveable { mutableStateOf(false) }
    val animate = remember { !played && MotionStore.active }
    val plateIn = remember { Animatable(if (animate) 0f else 1f) }
    val g1 = remember { Animatable(if (animate) 0f else 1f) }
    val g2 = remember { Animatable(if (animate) 0f else 1f) }
    val settle = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        played = true
        if (!animate) return@LaunchedEffect
        launch { plateIn.animateTo(1f, tween(if (large) 200 else 160, easing = Spoj.Enter)) }
        if (success) {
            launch { delay(if (large) 120L else 80L); g1.animateTo(1f, tween(if (large) 280 else 220, easing = Spoj.Standard)) }
            if (large) launch { delay(400); settle.animateTo(1.05f, tween(90)); settle.animateTo(1f, tween(130)) }
        } else {
            launch { delay(if (large) 120L else 80L); g1.animateTo(1f, tween(if (large) 140 else 110)) }
            launch { delay(if (large) 240L else 190L); g2.animateTo(1f, tween(if (large) 140 else 110)) }
            if (large) launch { delay(380); shake.animateTo(-3f, tween(60)); shake.animateTo(3f, tween(60)); shake.animateTo(0f, tween(60)) }
        }
    }
    val plate = if (large) 72.dp else 40.dp
    val stroke = if (large) 4.dp else 3.dp
    val fill = if (success) s.accent else s.destructiveFill
    val edge = if (success) s.accentEdge else s.destructiveEdge
    val glyph = if (success) s.onAccent else s.onDestructive
    val radius = if (large) SpojShapes.plateLgDp() else SpojShapes.plateDp()
    Canvas(
        modifier.size(plate, plate + 2.dp).clearAndSetSemantics {}
            .graphicsLayer {
                val k = (0.72f + 0.28f * plateIn.value) * settle.value
                scaleX = k; scaleY = k; alpha = plateIn.value; translationX = shake.value.dp.toPx()
            },
    ) {
        val p = plate.toPx(); val e = 2.dp.toPx(); val cr = CornerRadius(radius.toPx())
        drawRoundRect(edge, topLeft = Offset(0f, e), size = Size(p, p), cornerRadius = cr)
        drawRoundRect(fill, topLeft = Offset.Zero, size = Size(p, p), cornerRadius = cr)
        // the glyph lives on a 24 x 24 grid and takes 44 % of the plate
        val box = p * 0.44f; val k = box / 24f
        val ox = (p - box) / 2f; val oy = (p - box) / 2f
        fun pt(x: Float, y: Float) = Offset(ox + x * k, oy + y * k)
        val st = Stroke(stroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun part(path: Path, progress: Float) {
            if (progress <= 0f) return
            val m = PathMeasure(); m.setPath(path, false)
            val out = Path(); m.getSegment(0f, m.length * progress, out, true)
            drawPath(out, glyph, style = st)
        }
        if (success) {
            val tick = Path().apply { moveTo(pt(6.5f, 12.5f).x, pt(6.5f, 12.5f).y); lineTo(pt(10.5f, 16.5f).x, pt(10.5f, 16.5f).y); lineTo(pt(17.5f, 8f).x, pt(17.5f, 8f).y) }
            part(tick, g1.value)
        } else {
            part(Path().apply { moveTo(pt(7.5f, 7.5f).x, pt(7.5f, 7.5f).y); lineTo(pt(16.5f, 16.5f).x, pt(16.5f, 16.5f).y) }, g1.value)
            part(Path().apply { moveTo(pt(16.5f, 7.5f).x, pt(16.5f, 7.5f).y); lineTo(pt(7.5f, 16.5f).x, pt(7.5f, 16.5f).y) }, g2.value)
        }
    }
}

// the press response of a clickable row (final spec 8.15 / section 9): the raised fill under the pressed row, 80 ms in, 140 ms out, no ripple.
// LegacyLook keeps the plain clickable
@Composable
fun Modifier.spojClickable(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    if (dev.proxylink.ui.theme.LocalLegacyLook.current) return this.clickable(enabled = enabled, role = role, onClick = onClick)
    val s = Spoj.colors
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val fill by androidx.compose.animation.animateColorAsState(
        if (pressed && enabled) s.raised else Color.Transparent, if (pressed) Spoj.anim(80) else Spoj.anim(140), label = "rowPress",
    )
    return this.clip(SpojShapes.md).background(fill).clickable(interactionSource = src, indication = null, enabled = enabled, role = role, onClick = onClick)
}
