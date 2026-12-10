package dev.proxylink.ui.components

import dev.proxylink.ui.theme.accentQuiet
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.text.style.Hyphens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.SpojColors
import dev.proxylink.ui.theme.SpojShapes
import dev.proxylink.ui.theme.ShapeStyle
import dev.proxylink.ui.theme.monoStyle
import androidx.compose.animation.core.FastOutSlowInEasing
import dev.proxylink.ui.theme.GlassStore
import dev.proxylink.ui.theme.GlassMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import dev.proxylink.ui.theme.proxyControlShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import dev.proxylink.ui.theme.ShapeStore
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.indication
import androidx.compose.foundation.selection.selectable
import dev.proxylink.ui.theme.LocalLegacyLook
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.proxyColors
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalIndication
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.lerp
import dev.proxylink.ui.theme.ControlsStore
import dev.proxylink.ui.theme.MotionStore
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import dev.proxylink.ui.theme.UiStore
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.Capabilities
import dev.proxylink.core.Feature
import dev.proxylink.core.Link
import dev.proxylink.core.LinkState
import dev.proxylink.core.Transfer

// buttons are glass of the INTERACTIVE level: a filled button is the accent color over the blurred background (the blur stays under it), an
// outlined one is plain glass with the edge. a held button grows a little (see pressScale: it can never reach over its neighbour), gets a bit
// more light and uses the one ripple of the app. with the glass switched off or in the stand-in mode the same shapes are drawn without blur
@Composable
fun AppButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    GlassButton(onClick, modifier, enabled, tint = c.primary, contentColor = c.onPrimary, content = content)
}

@Composable
fun AppOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    GlassButton(onClick, modifier, enabled, tint = null, contentColor = MaterialTheme.colorScheme.primary, content = content)
}

// the 2 dp keyboard focus ring: 2 dp outside the edge of the shape, drawn outside the bounds (it is not clipped by the element itself)
internal fun Modifier.focusRing(show: Boolean, shape: Shape, color: Color): Modifier =
    if (!show) this else this.drawBehind {
        val grow = 3.dp.toPx()     // 2 dp gap + half of the 2 dp stroke
        val o = shape.createOutline(size, layoutDirection, this)
        val r = (if (o is Outline.Rounded) o.roundRect.topLeftCornerRadius.x else 0f) + grow
        drawRoundRect(
            color, topLeft = Offset(-grow, -grow), size = Size(size.width + 2 * grow, size.height + 2 * grow),
            cornerRadius = CornerRadius(r, r), style = Stroke(2.dp.toPx()),
        )
    }

@Composable
private fun GlassButton(
    onClick: () -> Unit, modifier: Modifier, enabled: Boolean, tint: Color?, contentColor: Color, content: @Composable RowScope.() -> Unit,
) {
    if (!LocalLegacyLook.current) {
        SpojButton(onClick, modifier, enabled, if (tint != null) ButtonKind.PRIMARY else ButtonKind.SECONDARY, content = content)
        return
    }
    val src = remember { MutableInteractionSource() }
    val press = rememberPress(src)
    val shape = MaterialTheme.shapes.small
    Box(
        modifier.alpha(if (enabled) 1f else 0.38f).pressScale(press).glass(shape, GlassLevel.INTERACTIVE, press, tint = tint, tintAmount = 0.90f, lens = true),
        propagateMinConstraints = true,
    ) {
        Row(
            Modifier.clip(shape)
                .clickable(interactionSource = src, indication = LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
                .defaultMinSize(minWidth = 58.dp, minHeight = 40.dp).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) { ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() } }
        }
    }
}

// a card (final spec 8.4): the card fill, the 1 dp outline edge, the large corner, solid (no glass); the title is the card title style. the
// padding is the density the user chose (UiStore.density). what sits inside shares the one card
@Composable
fun Panel(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val legacy = LocalLegacyLook.current
    val s = Spoj.colors
    val base = if (legacy) modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium, GlassLevel.SURFACE)
    else modifier.fillMaxWidth().clip(SpojShapes.lg).background(s.card, SpojShapes.lg).border(1.dp, s.outline, SpojShapes.lg)
    Column(base.padding(UiStore.density.pad.dp)) {
        CompositionLocalProvider(LocalInGlass provides true) {
            if (title != null) {
                Text(
                    title, style = if (legacy) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = if (legacy) MaterialTheme.colorScheme.onSurfaceVariant else s.text,
                    modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
                )
            }
            content()
        }
    }
}

// a group heading (8.15): the label style in accent-text. the screens already have their own side margin, so no extra 16 dp is added at the sides
@Composable
fun SectionTitle(text: String) {
    val legacy = LocalLegacyLook.current
    Text(
        text,
        style = if (legacy) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
        color = if (legacy) MaterialTheme.colorScheme.onSurfaceVariant else Spoj.colors.accentQuiet,
        modifier = Modifier.padding(top = if (legacy) 4.dp else 12.dp, bottom = if (legacy) 0.dp else 0.dp).semantics { heading() },
    )
}

@Composable
fun ScreenHeader(title: String) {
    // v3.0.0: the title in the same type as the name on the dashboard, without the icon (the legacy look keeps its logo)
    if (LocalLegacyLook.current) {
        Row(Modifier.fillMaxWidth().heightIn(min = ProxyTokens.headerHeight), verticalAlignment = Alignment.CenterVertically) {
            ProxyLogo(size = 32.dp)
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        }
    } else {
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                title, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium),
                color = Spoj.colors.text, modifier = Modifier.semantics { heading() },
            )
        }
    }
}

// a settings page: no separate top bar. the first line of the scrolling content is the back button and the title (8.14): min 64 dp high, the
// section title style in text, at most 2 lines, a 48 dp icon button; the system back gesture works as before
@Composable
fun SubScreen(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val legacy = LocalLegacyLook.current
    Column(Modifier.fillMaxSize().verticalScrollCompat()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (legacy) 48.dp else 64.dp).padding(start = if (legacy) 4.dp else 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (legacy) 0.dp else 4.dp),
        ) {
            if (legacy) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            else AppIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back)) }
            Text(
                title, style = MaterialTheme.typography.titleLarge, color = if (legacy) Color.Unspecified else Spoj.colors.text, maxLines = 2,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp).semantics { heading() },
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = if (legacy) 16.dp else ProxyTokens.screenMargin, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(UiStore.density.gap.dp),
        ) { content() }
    }
}

// a filter chip (8.6): at least 40 dp high (it grows with the text), the pill corner, 18 x 8 dp padding, the label wraps whole, never cut; the touch
// area is 48 dp. unselected: card fill, 1.5 dp outline-strong edge (outline-control on a raised surface), text-2. selected: accent-container, 1.5 dp
// accent-ui edge, accent-text and a leading check (18 dp). selection stays in the semantics (selected); no joint on chips
@Composable
fun AppFilterChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier) {
    val s = Spoj.colors
    val onRaised = LocalOnRaised.current
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val pressed by src.collectIsPressedAsState()
    val shape = SpojShapes.pill
    val fill by androidx.compose.animation.animateColorAsState(if (selected) s.accentContainer else if (pressed) s.raised else s.card, Spoj.anim(140), label = "chipFill")
    val edge by androidx.compose.animation.animateColorAsState(
        if (selected) s.accentUi else if (onRaised) s.outlineControl else s.outlineStrong, Spoj.anim(140), label = "chipEdge",
    )
    val tick by animateFloatAsState(if (selected) 1f else 0f, Spoj.anim(140), label = "chipCheck")
    Box(
        modifier.defaultMinSize(minWidth = ProxyTokens.touchMin, minHeight = ProxyTokens.touchMin)
            .selectable(selected = selected, interactionSource = src, indication = null, role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.defaultMinSize(minHeight = 40.dp)
                .focusRing(focused, shape, s.focusRing)
                .clip(shape).background(fill, shape).border(1.5.dp, edge, shape)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check, contentDescription = null, tint = s.accentText,
                    modifier = Modifier.size(18.dp).graphicsLayer { alpha = tick; scaleX = 0.8f + 0.2f * tick; scaleY = 0.8f + 0.2f * tick },
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) s.accentText else s.text2)
        }
    }
}

// the bottom navigation (8.12): a raised plate (card fill, the top corners of the extra-large size, the soft upward shadow of section 5), no top line,
// no sliding bridge, no moving indicator. content at least 80 dp (grows with a large font) plus the system bar. the items are equally wide, at least
// 64 dp touchable: the icon (24 dp) over the label (12/16, always shown, at most 2 lines; the whole name is in the description). active: a 64 x 32 dp
// capsule under the icon (fade + scaleX .6 -> 1 in 180 ms), accent-text icon, the label bold in text. inactive: text-2, regular
class NavBarItem(val icon: ImageVector, val label: String)

@Composable
fun ProxyNavBar(items: List<NavBarItem>, selected: Int, onSelect: (Int) -> Unit) {
    // v3.0.0: a floating capsule, 56 dp high, fully rounded, a 0.5 dp edge, no shadow. the selected item is only shown by the text of the accent (the text
    // variant of it, so it keeps its contrast on a light theme too), no plate
    val s = Spoj.colors
    val capsule = RoundedCornerShape(50)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).background(s.bg, capsule).border(0.5.dp, s.outline, capsule).padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.forEachIndexed { i, item ->
                val src = remember { MutableInteractionSource() }
                val focused by src.collectIsFocusedAsState()
                val on = i == selected
                Row(
                    Modifier.weight(1f).fillMaxHeight().focusRing(focused, capsule, s.focusRing)
                        .selectable(selected = on, interactionSource = src, indication = null, role = Role.Tab, onClick = { onSelect(i) })
                        .semantics { contentDescription = item.label },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(item.icon, contentDescription = null, tint = if (on) navInk(s) else s.text2, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        item.label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (on) navInk(s) else s.text2, modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}

// the ink of the active item of the navigation: the text variant of the accent; in the black-and-white theme the chosen accent (by state: the state of the link)
@Composable
private fun navInk(s: SpojColors): Color {
    val st = when (dev.proxylink.core.Link.state) {
        dev.proxylink.core.LinkState.CONNECTED -> dev.proxylink.ui.theme.DotState.CONNECTED
        dev.proxylink.core.LinkState.CONNECTING -> dev.proxylink.ui.theme.DotState.WAITING
        else -> dev.proxylink.ui.theme.DotState.IDLE
    }
    return dev.proxylink.ui.theme.AccentStore.mark(s, s.accentText, st)
}

// a tablet (600 dp and wider) gets the side rail and two columns on the dashboard
@Composable
fun isWideScreen(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600

// v3.0.0 on a tablet: the side rail instead of the capsule, 64 dp wide, the three items one under the other (icons; the name is the description for
// the screen reader). the selected item has the surface of a card and the icon of the accent
@Composable
fun ProxyNavRail(items: List<NavBarItem>, selected: Int, onSelect: (Int) -> Unit) {
    val s = Spoj.colors
    val shape = RoundedCornerShape(50)
    Column(
        Modifier.fillMaxHeight().width(64.dp).background(s.bg).statusBarsPadding().navigationBarsPadding().padding(vertical = 8.dp).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items.forEachIndexed { i, item ->
            val src = remember { MutableInteractionSource() }
            val focused by src.collectIsFocusedAsState()
            val on = i == selected
            Box(
                Modifier.size(48.dp).focusRing(focused, shape, s.focusRing).clip(shape)
                    .selectable(selected = on, interactionSource = src, indication = null, role = Role.Tab, onClick = { onSelect(i) })
                    .semantics { contentDescription = item.label },
                contentAlignment = Alignment.Center,
            ) { Icon(item.icon, contentDescription = null, tint = if (on) navInk(s) else s.text2, modifier = Modifier.size(24.dp)) }
        }
    }
}

// the one switch of the app: a pill with a round knob that slides, in the language of the slider (a pill track, the same colors). off: the
// outline of the theme (3:1 against the panel), on: the accent color. the move takes the animation time of the theme, or none when
// animations are off. no glow, nothing besides the color and the move
@Composable
fun AppSwitch(checked: Boolean, onChecked: ((Boolean) -> Unit)?, label: String? = null) {
    val c = MaterialTheme.colorScheme
    val legacy = LocalLegacyLook.current
    if (!legacy) { SpojSwitch(checked, onChecked, label); return }
    val pc = proxyColors()
    // PROXYglass "Spoj": a capsule track (the height is the theme's switch height, 32 dp by default, 56 dp wide) and a round bead 24 dp, centered with
    // an equal gap on all sides. off: the dark track with the 2 dp edge of the theme, the light bead; on: the accent track and the bead with a check
    // mark, so the state is told by the position, the check and the color together (not by the color alone)
    val h = ControlsStore.spec.switchHeightDp.dp
    val w = if (legacy) h * 1.65f else h * 1.75f
    val t by animateFloatAsState(if (checked) 1f else 0f, if (legacy) MotionStore.tween() else ProxyTokens.motion<Float>(160), label = "switch")
    val knob = if (legacy) h - 10.dp else h - 8.dp
    val inset = if (legacy) 5.dp else 4.dp
    val shape = if (legacy) RoundedCornerShape(50) else proxyControlShape()
    // a small springy stretch of the knob while it is pressed; with animations off (theme or system) it does not move at all
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lensP by animateFloatAsState(if (pressed) 1f else 0f, if (MotionStore.active) tween<Float>(140) else snap<Float>(), label = "switchLens")
    val lens = rememberLensKnob()
    val stretch by animateFloatAsState(
        if (pressed && MotionStore.active) 1f else 0f,
        if (MotionStore.active) spring<Float>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium) else snap<Float>(),
        label = "switchPress",
    )
    Box(
        Modifier.minimumInteractiveComponentSize().size(w, h).clip(shape)
            .background(lerp(if (legacy) c.surfaceVariant else pc.switchOff, c.primary, t), shape)
            .border(2.dp, lerp(c.outline, c.primary, t), shape)
            .then(if (onChecked != null) Modifier.toggleable(value = checked, interactionSource = source, indication = LocalIndication.current, role = Role.Switch, onValueChange = onChecked) else Modifier)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = lerp(inset, w - knob - inset, t)).size(knob)
                .graphicsLayer { scaleX = 1f + 0.18f * stretch; scaleY = 1f - 0.04f * stretch }
                .drawBehind {
                    val kr = size.minDimension / 2f
                    if (!legacy) {
                        // the bead: a soft contact shadow, the light disc in its ring, and the check mark that fades in when the switch is on
                        drawCircle(Color.Black.copy(alpha = 0.18f), kr + 1.dp.toPx(), center + Offset(0f, 1.dp.toPx()))
                        drawBead(c, center, kr)
                        if (t > 0.01f) {
                            val s = size.minDimension
                            val tick = Path().apply { moveTo(s * 0.31f, s * 0.52f); lineTo(s * 0.44f, s * 0.65f); lineTo(s * 0.70f, s * 0.37f) }
                            drawPath(tick, c.onPrimary.copy(alpha = t), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        return@drawBehind
                    }
                    drawCircle(Color.Black.copy(alpha = 0.10f), kr + 1.5.dp.toPx(), center + Offset(0f, 1.dp.toPx()))
                    drawCircle(lerp(c.outline, c.onPrimary, t), kr, center)
                    // held: a gentle lens over the track behind the knob (the track is painted again here, in the coordinates of the knob)
                    val tw = w.toPx(); val th = h.toPx()
                    val kx = lerp(5.dp, w - knob - 5.dp, t).toPx(); val ky = (th - size.height) / 2f
                    val fill = lerp(c.surfaceVariant, c.primary, t); val edge = lerp(c.outline, c.primary, t)
                    drawLensKnob(lens, center, kr, 4.5.dp.toPx(), lensP) {
                        translate(-kx, -ky) {
                            drawRect(fill, size = Size(tw, th))
                            drawRoundRect(edge, topLeft = Offset(1.dp.toPx(), 1.dp.toPx()), size = Size(tw - 2.dp.toPx(), th - 2.dp.toPx()), cornerRadius = CornerRadius(th / 2f - 1.dp.toPx()), style = Stroke(2.dp.toPx()))
                        }
                    }
                },
        )
    }
}

// the switch of the final spec (8.7): track 52 x 32 dp, pill. off: raised track, 2 dp outline-control edge, small thumb (16 dp, text-2); on: accent-ui
// track without an edge, thumb 24 dp in thumb-on with a check (16 dp). 160 ms. the state is told by the position, the size of the thumb and the check,
// not by the color alone. the touch area is 48 dp. onChecked and the semantics are as before
@Composable
private fun SpojSwitch(checked: Boolean, onChecked: ((Boolean) -> Unit)?, label: String?) {
    val s = Spoj.colors
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val t by animateFloatAsState(if (checked) 1f else 0f, Spoj.anim(160), label = "switch")
    val w = 52.dp; val h = 32.dp
    val thumb = lerp(16.dp, 24.dp, t)
    val track = lerp(s.raised, s.accentUi, t)
    val edgeW = 2.dp * (1f - t)
    Box(
        Modifier.minimumInteractiveComponentSize()
            .focusRing(focused, SpojShapes.pill, s.focusRing)
            .size(w, h).clip(SpojShapes.pill).background(track, SpojShapes.pill)
            .then(if (edgeW > 0.05.dp) Modifier.border(edgeW, s.outlineControl, SpojShapes.pill) else Modifier)
            .then(if (onChecked != null) Modifier.toggleable(value = checked, interactionSource = src, indication = null, role = Role.Switch, onValueChange = onChecked) else Modifier)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbShape = if (ShapeStore.current == ShapeStyle.SQUARE) RoundedCornerShape(4.dp) else CircleShape
        Box(
            Modifier.offset(x = lerp(16.dp, 36.dp, t) - thumb / 2).size(thumb)
                .background(lerp(s.text2, s.thumbOn, t), thumbShape).clip(thumbShape),
            contentAlignment = Alignment.Center,
        ) {
            if (t > 0.01f) Icon(Icons.Rounded.Check, contentDescription = null, tint = s.thumbOnIcon.copy(alpha = t), modifier = Modifier.size(16.dp))
        }
    }
}

// one row for every switch: a short title on the left, the switch on the right, nothing under the title. a longer explanation, when there
// is one, is behind the small info button next to the switch. the title wraps with a large font and never covers the switch. tapping the title
// toggles too; for a screen reader the switch is the one control (it carries the title)
@Composable
fun SwitchRow(title: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = if (LocalLegacyLook.current) 48.dp else 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.weight(1f).padding(end = 8.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChecked(!checked) }
                .clearAndSetSemantics {}.padding(vertical = 8.dp),
        ) { Text(title, style = MaterialTheme.typography.bodyLarge, color = if (LocalLegacyLook.current) Color.Unspecified else Spoj.colors.text) }
        AppSwitch(checked = checked, onChecked = onChecked, label = title)
    }
}

// a row with a choice: the title on the left, the current value with an arrow on the right; the choices open in a menu (8.10: raised fill, the medium
// corner, items at least 48 dp, the selected one on accent-container with a check on the right)
@Composable
fun DropdownRow(
    title: String, entries: List<String>, selected: Int, onSelect: (Int) -> Unit,
    info: String? = null, itemStyle: ((Int) -> TextStyle)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val s = Spoj.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = s.text, modifier = Modifier.weight(1f).padding(end = 8.dp, top = 8.dp, bottom = 8.dp))
        if (info != null) InfoButton(title, info)
        Box {
            Row(
                Modifier.spojClickable(role = Role.DropdownList) { open = true }
                    .defaultMinSize(minHeight = 48.dp).padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(entries[selected.coerceIn(0, entries.lastIndex)], style = MaterialTheme.typography.bodyMedium, color = s.accentText, textAlign = TextAlign.End)
                val turn by animateFloatAsState(if (open) 180f else 0f, Spoj.anim(200), label = "expand")
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = s.text2, modifier = Modifier.graphicsLayer { rotationZ = turn })
            }
            DropdownMenu(
                expanded = open, onDismissRequest = { open = false }, containerColor = s.raised, shape = SpojShapes.md,
                shadowElevation = 6.dp, tonalElevation = 0.dp,
            ) {
                CompositionLocalProvider(LocalOnRaised provides true) {
                    entries.forEachIndexed { i, e ->
                        val on = i == selected
                        DropdownMenuItem(
                            text = { Text(e, style = itemStyle?.invoke(i) ?: MaterialTheme.typography.bodyLarge) },
                            onClick = { open = false; onSelect(i) },
                            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp).clip(SpojShapes.sm)
                                .background(if (on) s.accentContainer else Color.Transparent, SpojShapes.sm),
                            colors = MenuDefaults.itemColors(textColor = s.text),
                            trailingIcon = if (on) ({ Icon(Icons.Rounded.Check, contentDescription = null, tint = s.accentText) }) else null,
                        )
                    }
                }
            }
        }
    }
}

// the small "i" next to a title: the longer explanation of a setting, in a dialog
@Composable
fun InfoButton(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    AppIconButton(onClick = { open = true }) {
        Icon(Icons.Rounded.Info, contentDescription = stringResource(R.string.info_about, title), tint = Spoj.colors.text2, modifier = Modifier.size(22.dp))
    }
    if (open) {
        AppDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = { AppTextButton(onClick = { open = false }) { Text(stringResource(R.string.close)) } },
        )
    }
}

// a text field (8.9): the inset fill, the edge always there (outline-control, 3:1), 2 dp accent-ui when focused, error when in error; the text in
// text, the label in text-2, the placeholder in text-3; disabled: disabled-fill and disabled-text. the cursor and the selection handles are accent-ui
// (see the theme). callers keep their own shape; the standard field edge is 1 dp unfocused / 2 dp focused (the material default)
@Composable
fun appFieldColors(): TextFieldColors {
    val s = Spoj.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = s.text, unfocusedTextColor = s.text, disabledTextColor = s.disabledText, errorTextColor = s.text,
        focusedLabelColor = s.text2, unfocusedLabelColor = s.text2, disabledLabelColor = s.disabledText, errorLabelColor = s.error,
        focusedPlaceholderColor = s.text3, unfocusedPlaceholderColor = s.text3, disabledPlaceholderColor = s.disabledText,
        unfocusedBorderColor = s.outlineControl, disabledBorderColor = s.outline, focusedBorderColor = s.accentUi, errorBorderColor = s.error,
        unfocusedContainerColor = s.inset, focusedContainerColor = s.inset, disabledContainerColor = s.disabledFill, errorContainerColor = s.inset,
        cursorColor = s.accentUi, errorCursorColor = s.error,
        focusedLeadingIconColor = s.text2, unfocusedLeadingIconColor = s.text2, errorLeadingIconColor = s.error,
        focusedTrailingIconColor = s.text2, unfocusedTrailingIconColor = s.text2, errorTrailingIconColor = s.error,
    )
}

// the minimum height of a field (56 dp). the fill and the edge are drawn by the field itself (appFieldColors), so nothing glass is added here
@Composable
fun Modifier.glassField(): Modifier {
    if (LocalLegacyLook.current) return this.glass(MaterialTheme.shapes.small, GlassLevel.INTERACTIVE)
    return this.defaultMinSize(minHeight = ProxyTokens.fieldMin)
}

// the one slider of the app: a choice out of a few named steps, drawn as one large rounded element: a thick pill track about as high as
// the knob, the part up to the knob filled with the accent color, the knob a round disc inside it, the steps marked by small dots.
// the knob follows the finger freely and, on release, settles on the nearest step (the value is applied as the knob passes each step).
// built by hand so that it can do that; it states its value, range and step buttons to TalkBack (increase / decrease move by one step)
// and answers the arrow keys. the size comes from the theme, no glow: only the knob grows a little while held and a ring shows the focus
@Composable
fun StepSlider(title: String, labels: List<String>, index: Int, subtitle: String? = null, onIndex: (Int) -> Unit) {
    val last = labels.lastIndex
    val i = index.coerceIn(0, last)
    val c = MaterialTheme.colorScheme
    val sp = Spoj.colors
    val density = LocalDensity.current
    // final spec 8.8: the touch height is 48 dp, the track is 8 dp, the thumb 28 dp with a 3 dp ring in the color of the surface under it. the size
    // (see the slider height below)
    // the slider height of the theme (controls.sliderHeightDp, 32 by default) scales the track and the thumb; the default gives exactly the spec 8.8
    // geometry (track 8 dp, thumb 28 dp + 3 dp ring), the touch height never goes under 48 dp
    val sk = ControlsStore.spec.sliderHeightDp / 32f
    val insetDp = (14f * sk + 3f).dp
    val trackH = maxOf(48.dp, insetDp * 2)
    val ticks = ControlsStore.spec.sliderTicks
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var held by remember { mutableStateOf(false) }
    // the knob grows a little while held, with a soft spring; with animations off it does not move
    val grow by animateFloatAsState(
        if (held && MotionStore.active) 1f else 0f,
        if (MotionStore.active) spring<Float>(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow) else snap<Float>(),
        label = "knob",
    )
    val pc = proxyColors()
    var widthPx by remember { mutableIntStateOf(0) }
    var raw by remember { mutableFloatStateOf(i.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val settle = remember { Animatable(i.toFloat()) }
    val scope = rememberCoroutineScope()
    val currentIndex by rememberUpdatedState(i)
    val apply by rememberUpdatedState(onIndex)
    // a value changed from outside (a reset, the keyboard) moves the knob
    LaunchedEffect(i) { if (!dragging) settle.animateTo(i.toFloat(), MotionStore.tween()) }
    val shown = if (dragging) raw else settle.value

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = sp.text2, modifier = Modifier.weight(1f))
            if (subtitle != null) InfoButton(title, subtitle)
            Text(labels[i], style = monoStyle(), color = sp.text)
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(trackH)
                .onSizeChanged { widthPx = it.width }
                .semantics {
                    contentDescription = title
                    stateDescription = labels[i]
                    progressBarRangeInfo = ProgressBarRangeInfo(i.toFloat(), 0f..last.toFloat(), (last - 1).coerceAtLeast(0))
                    setProgress { target -> apply(target.roundToInt().coerceIn(0, last)); true }
                }
                .focusable(interactionSource = source)
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false
                    else when (e.key) {
                        Key.DirectionLeft, Key.DirectionDown -> { apply((currentIndex - 1).coerceAtLeast(0)); true }
                        Key.DirectionRight, Key.DirectionUp -> { apply((currentIndex + 1).coerceAtMost(last)); true }
                        else -> false
                    }
                }
                .pointerInput(last) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val knobPx = insetDp.toPx() * 2
                        fun valueAt(x: Float): Float = if (widthPx <= knobPx) 0f else ((x - knobPx / 2f) / (widthPx - knobPx)).coerceIn(0f, 1f) * last
                        dragging = true; held = true
                        raw = valueAt(down.position.x)
                        if (raw.roundToInt() != currentIndex) apply(raw.roundToInt())
                        drag(down.id) { ch ->
                            raw = valueAt(ch.position.x)
                            if (raw.roundToInt() != currentIndex) apply(raw.roundToInt())
                            ch.consume()
                        }
                        held = false
                        val target = raw.roundToInt()
                        scope.launch { settle.snapTo(raw); dragging = false; settle.animateTo(target.toFloat(), MotionStore.tween()) }
                    }
                }
                .drawBehind {
                    val w = size.width
                    val cy = size.height / 2f
                    val inset = insetDp.toPx()                      // the thumb and its 3 dp ring stay inside the box
                    val th = (8f * sk).dp.toPx()
                    val tr = SpojShapes.sliderTrackRadius.toPx()
                    fun xAt(v: Float) = if (last == 0) inset else inset + (w - 2 * inset) * (v / last)
                    val cx = xAt(shown.coerceIn(0f, last.toFloat()))
                    drawRoundRect(sp.track, topLeft = Offset(0f, cy - th / 2f), size = Size(w, th), cornerRadius = CornerRadius(tr, tr))
                    drawRoundRect(sp.accentUi, topLeft = Offset(0f, cy - th / 2f), size = Size(cx, th), cornerRadius = CornerRadius(tr, tr))
                    if (ticks && last > 0) for (k in 0..last) {
                        val x = xAt(k.toFloat())
                        if (kotlin.math.abs(x - cx) > inset + 2.dp.toPx()) drawCircle(sp.outlineStrong, 2.dp.toPx(), Offset(x, cy))
                    }
                    drawCircle(sp.card, inset, Offset(cx, cy))
                    drawCircle(sp.accentUi, inset - 3.dp.toPx(), Offset(cx, cy))
                    if (focused) drawCircle(sp.focusRing, inset + 3.dp.toPx(), Offset(cx, cy), style = Stroke(2.dp.toPx()))
                },
        )
        StepLabels(labels, i, insetDp * 2)
    }
}

// the continuous sibling of StepSlider (any value in a range, no steps), in the same look: used where a value is free, like the size of a
// dashboard tile. [enabled] false draws it dimmed and ignores touch
@Composable
fun FreeSlider(value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, description: String, onValue: (Float) -> Unit, onFinished: () -> Unit) {
    val sp = Spoj.colors
    // the slider height of the theme (controls.sliderHeightDp, 32 by default) scales the track and the thumb; the default gives exactly the spec 8.8
    // geometry (track 8 dp, thumb 28 dp + 3 dp ring), the touch height never goes under 48 dp
    val sk = ControlsStore.spec.sliderHeightDp / 32f
    val insetDp = (14f * sk + 3f).dp
    val trackH = maxOf(48.dp, insetDp * 2)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var held by remember { mutableStateOf(false) }
    // the knob grows a little while held, with a soft spring; with animations off it does not move
    val grow by animateFloatAsState(
        if (held && MotionStore.active) 1f else 0f,
        if (MotionStore.active) spring<Float>(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow) else snap<Float>(),
        label = "knob",
    )
    val pcFree = proxyColors()
    var widthPx by remember { mutableIntStateOf(0) }
    val current by rememberUpdatedState(value)
    val apply by rememberUpdatedState(onValue)
    val done by rememberUpdatedState(onFinished)
    val span = range.endInclusive - range.start
    Box(
        Modifier.fillMaxWidth().height(trackH).alpha(if (enabled) 1f else 0.4f)
            .onSizeChanged { widthPx = it.width }
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range)
                if (enabled) setProgress { t -> apply(t.coerceIn(range.start, range.endInclusive)); done(); true }
            }
            .focusable(enabled, source)
            .onKeyEvent { e ->
                if (!enabled || e.type != KeyEventType.KeyDown) false
                else when (e.key) {
                    Key.DirectionLeft, Key.DirectionDown -> { apply((current - span * 0.05f).coerceAtLeast(range.start)); done(); true }
                    Key.DirectionRight, Key.DirectionUp -> { apply((current + span * 0.05f).coerceAtMost(range.endInclusive)); done(); true }
                    else -> false
                }
            }
            .pointerInput(enabled, range) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val knobPx = insetDp.toPx() * 2
                    fun valueAt(x: Float) = range.start + (if (widthPx <= knobPx) 0f else ((x - knobPx / 2f) / (widthPx - knobPx)).coerceIn(0f, 1f)) * span
                    held = true
                    apply(valueAt(down.position.x))
                    drag(down.id) { ch -> apply(valueAt(ch.position.x)); ch.consume() }
                    held = false
                    done()
                }
            }
            .drawBehind {
                val w = size.width
                val cy = size.height / 2f
                val inset = insetDp.toPx()
                val th = (8f * sk).dp.toPx()
                val tr = SpojShapes.sliderTrackRadius.toPx()
                val f = if (span <= 0f) 0f else ((value - range.start) / span).coerceIn(0f, 1f)
                val cx = inset + (w - 2 * inset) * f
                drawRoundRect(sp.track, topLeft = Offset(0f, cy - th / 2f), size = Size(w, th), cornerRadius = CornerRadius(tr, tr))
                drawRoundRect(sp.accentUi, topLeft = Offset(0f, cy - th / 2f), size = Size(cx, th), cornerRadius = CornerRadius(tr, tr))
                drawCircle(sp.card, inset, Offset(cx, cy))
                drawCircle(sp.accentUi, inset - 3.dp.toPx(), Offset(cx, cy))
                if (focused) drawCircle(sp.focusRing, inset + 3.dp.toPx(), Offset(cx, cy), style = Stroke(2.dp.toPx()))
            },
    )
}

// the names of the steps, each centered under its dot (kept inside the width); read out by the slider itself, so hidden from TalkBack
@Composable
private fun StepLabels(labels: List<String>, current: Int, trackH: androidx.compose.ui.unit.Dp) {
    val c = Spoj.colors
    val last = labels.lastIndex
    Layout(
        content = {
            labels.forEachIndexed { k, l ->
                Text(l, style = MaterialTheme.typography.labelSmall, color = if (k == current) c.accentText else c.text2, textAlign = TextAlign.Center)
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {},
    ) { items, constraints ->
        val w = constraints.maxWidth
        val t = trackH.roundToPx()
        val placed = items.map { it.measure(Constraints(maxWidth = (w / labels.size).coerceAtLeast(1))) }
        layout(w, placed.maxOfOrNull { it.height } ?: 0) {
            placed.forEachIndexed { k, p ->
                val cx = if (last == 0) w / 2 else t / 2 + (w - t) * k / last
                p.placeRelative((cx - p.width / 2).coerceIn(0, (w - p.width).coerceAtLeast(0)), 0)
            }
        }
    }
}

@Composable
fun NavRow(title: String, value: String? = null, onClick: () -> Unit) {
    val s = Spoj.colors
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).spojClickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = s.text, modifier = Modifier.weight(1f))
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = s.text2)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = s.text2)
    }
}

// a choice of a few named values (3 or 4) as one segmented control: equal segments in a pill track, the selected one on accent-container with
// the accent edge, no check mark (it would not fit 4 segments), each segment at least 48 dp high. it replaces a stepped slider where there are
// only a few values; the choice is announced as a radio group to TalkBack
@Composable
fun SegmentedChoice(title: String, labels: List<String>, index: Int, onIndex: (Int) -> Unit) {
    val s = Spoj.colors
    val shape = SpojShapes.pill
    val sel = index.coerceIn(0, labels.lastIndex)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = s.text2)
        Row(
            Modifier.fillMaxWidth().clip(shape).background(s.raised, shape).border(1.dp, s.outlineStrong, shape).padding(3.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            labels.forEachIndexed { i, label ->
                val on = i == sel
                val fill by androidx.compose.animation.animateColorAsState(if (on) s.accentContainer else Color.Transparent, Spoj.anim(160), label = "segFill")
                val edge by androidx.compose.animation.animateColorAsState(if (on) s.accentUi else Color.Transparent, Spoj.anim(160), label = "segEdge")
                Box(
                    Modifier.weight(1f).defaultMinSize(minHeight = ProxyTokens.touchMin - 6.dp).clip(shape).background(fill, shape).border(1.5.dp, edge, shape)
                        .selectable(selected = on, role = Role.RadioButton, onClick = { onIndex(i) })
                        .padding(horizontal = 2.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // the smaller label style and a second line instead of cutting: four segments on a narrow screen with a large system font
                    Text(label, style = MaterialTheme.typography.labelSmall, color = if (on) s.accentText else s.text2, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

// a button is hidden when the user turned the feature off (the clipboard) and disabled, not hidden, when only the connection
// or the pc is missing something
@Composable
fun SendButtons(actions: SendActions) {
    // the main actions (file, image, clipboard) are ALWAYS side by side in one row, equal in width and height. the icon is above the label, so the
    // label has the whole width of its button and wraps instead of being cut when the system font is large
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SendButtonItems(actions, Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun SendButtonItems(actions: SendActions, m: Modifier) {
    val connected = Link.state == LinkState.CONNECTED && !Link.transfersBlocked
    SendButton(stringResource(R.string.btn_file), Icons.Rounded.Description, connected && Capabilities.supports(Feature.FILES), actions.file, m)
    SendButton(stringResource(R.string.btn_image), Icons.Rounded.Image, connected && Capabilities.supports(Feature.FILES), actions.image, m)
    if (Link.clipEnabled) {
        SendButton(
            stringResource(R.string.btn_clipboard), Icons.Rounded.ContentPaste,
            connected && !Link.guest && Capabilities.supports(Feature.CLIPBOARD), actions.clipboard, m,
        )
    }
}

// buttons side by side, stacked under each other when the system text size is large
@Composable
fun AdaptiveButtons(content: @Composable () -> Unit) {
    if (LocalDensity.current.fontScale > 1.3f) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

// a Sharing tile (8.5): equal weight in one row (see SendButtons), the same height (they grow together), at least 96 dp, the large corner, the plate (44 dp)
// over the label, centered; the label has no line limit and no ellipsis (a word that does not fit is hyphenated). card fill + 1 dp outline; pressed:
// raised + scale .98. these are actions, not choices, so they have no selected state and no joint
@Composable
private fun SendButton(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val s = Spoj.colors
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val focused by src.collectIsFocusedAsState()
    val down = pressed && enabled
    val scale by animateFloatAsState(if (down) 0.98f else 1f, if (down) Spoj.anim(100) else Spoj.anim(140), label = "tileScale")
    val shape = SpojShapes.lg
    val fill by androidx.compose.animation.animateColorAsState(if (down) s.raised else s.card, Spoj.anim(160), label = "tileFill")
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .focusRing(focused && enabled, shape, s.focusRing)
            .defaultMinSize(minHeight = 96.dp).clip(shape).background(fill, shape)
            .border(1.dp, s.outline, shape)
            .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        IconPlate(icon, size = 44.dp, enabled = enabled)
        Spacer(Modifier.height(8.dp))
        Text(
            label, style = MaterialTheme.typography.labelLarge.copy(hyphens = Hyphens.Auto), textAlign = TextAlign.Center,
            color = if (enabled) s.text else s.disabledText,
        )
    }
}

// a transfer line says only what is known: "done" for an outgoing file means the receiver confirmed it, "waiting" means the receiver
// has not accepted yet, and an interrupted link ends as "failed". nothing here is a guess about delivery
@Composable
fun TransferRow(t: Transfer) {
    val who = t.who.ifBlank { "pc" }
    val label = when (t.status) {
        "waiting" -> stringResource(R.string.tr_waiting)
        "active" -> stringResource(if (t.outgoing) R.string.tr_sending else R.string.tr_receiving)
        "done" -> stringResource(if (t.outgoing) R.string.tr_done_out else R.string.tr_done_in)
        "denied" -> stringResource(R.string.tr_denied)
        "cancelled" -> stringResource(R.string.tr_cancelled)
        "timeout" -> stringResource(R.string.tr_timeout)
        else -> stringResource(R.string.tr_failed)
    }
    val bad = t.status == "failed" || t.status == "denied"
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(
            stringResource(if (t.outgoing) R.string.tr_to else R.string.tr_from, who) + " · " + t.name,
            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
        )
        if (t.status == "active" || t.status == "waiting") {
            val f = if (t.size > 0) (t.bytes.toFloat() / t.size).coerceIn(0f, 1f) else 0f
            val shown by animateFloatAsState(f, if (UiStore.animations) tween(150) else snap(), label = "progress")
            // the existing progress indicator only changes color: the active part accent-ui, the track
            LinearProgressIndicator(
                progress = { shown }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                color = Spoj.colors.accentUi, trackColor = Spoj.colors.track,
            )
        }
        Text(
            "$label · ${fmtSize(t.bytes)} / ${fmtSize(t.size)}",
            style = MaterialTheme.typography.bodySmall,
            color = if (bad) Spoj.colors.error else Spoj.colors.text2,
        )
        // the only transfer control the protocol allows from this phone; there is no pause, the pc has no such message
        if (t.status == "active" || t.status == "waiting") {
            AppTextButton(onClick = { Link.cancelTransfer(t.sid) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

fun fmtSize(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1_048_576 -> "%.1f KB".format(b / 1024.0)
    b < 1_073_741_824 -> "%.1f MB".format(b / 1_048_576.0)
    else -> "%.2f GB".format(b / 1_073_741_824.0)
}

enum class NoteKind { EMPTY, LOADING, ERROR }

// one look for "nothing here", "working" and "something failed". the kind is also told by an icon or a spinner, never by color alone
@Composable
fun StateNote(text: String, kind: NoteKind = NoteKind.EMPTY, modifier: Modifier = Modifier) {
    val s = Spoj.colors
    if (kind == NoteKind.EMPTY) {
        // an empty state: only the text (the inbox icon on a plate said nothing the text does not say)
        Column(modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = s.text2, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 320.dp))
        }
        return
    }
    val color = if (kind == NoteKind.ERROR) s.error else s.text2
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (kind) {
            NoteKind.LOADING -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = s.accentUi, trackColor = s.track)
            NoteKind.ERROR -> StatusIcon(StatusKind.ERROR, size = 18.dp)
            NoteKind.EMPTY -> {}
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
