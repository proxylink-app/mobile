package dev.proxylink.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.SlideGesture
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.rememberPressShape
import kotlin.math.roundToInt

// slide to confirm (v3): a track 56 dp high, the handle on the left 64 dp (as wide as high) with an arrow to the right. the label fades with the
// drag, the confirmation is at about 90 % of the track (a haptic tick at the threshold), an early release returns the handle (200 ms, at once when
// motion is off: the function stays). after the confirmation the handle sits at the end, shows a progress ring and the control is locked: onConfirm is
// called once. for a screen reader the whole control is one button with a custom action and a plain activation that confirm without dragging.
// the drag runs left to right (not mirrored for right-to-left languages)
@Composable
fun ProxySlideAction(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    resetKey: Int = 0,   // a change unlocks the control and returns the handle (the action did not happen, e.g. the verification was closed)
) {
    val s = Spoj.colors
    val density = LocalDensity.current
    val haptic = rememberHaptic()
    val confirmLabel = stringResource(R.string.slide_confirm_action)
    val thumb = ProxyTokens.slideThumb
    var dragPx by remember(resetKey) { mutableFloatStateOf(0f) }
    var done by remember(resetKey) { mutableStateOf(false) }
    val busy = done || loading
    val dragSrc = remember { MutableInteractionSource() }
    val dragging by dragSrc.collectIsDraggedAsState()
    val active = enabled && !busy

    BoxWithConstraints(modifier.fillMaxWidth().height(thumb)) {
        val travel = with(density) { (maxWidth - thumb).toPx() }
        val progress = SlideGesture.progress(dragPx, travel)
        val crossed = SlideGesture.isConfirmed(progress)
        LaunchedEffect(crossed) { if (crossed && active) haptic() }

        val confirm: () -> Unit = {
            if (active) {
                done = true
                dragPx = travel
                onConfirm()
            }
        }
        val trackShape = RoundedCornerShape(ProxyTokens.actionHeight / 2)
        val thumbShape = rememberPressShape(dragging, thumb)
        Box(
            Modifier.fillMaxWidth().height(thumb)
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = active,
                    interactionSource = dragSrc,
                    state = rememberDraggableState { delta -> dragPx = (dragPx + delta).coerceIn(0f, travel) },
                    onDragStopped = {
                        if (SlideGesture.isConfirmed(SlideGesture.progress(dragPx, travel))) confirm()
                        else animate(dragPx, 0f, animationSpec = Spoj.anim<Float>(SlideGesture.RETURN_MS)) { v, _ -> dragPx = v }
                    },
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = text
                    role = Role.Button
                    onClick(label = confirmLabel) { confirm(); true }
                    customActions = listOf(CustomAccessibilityAction(confirmLabel) { confirm(); true })
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // the track (56 dp) is centered in the 64 dp row of the handle
            Box(
                Modifier.align(Alignment.Center).fillMaxWidth().height(ProxyTokens.actionHeight)
                    .clip(trackShape)
                    .background(if (enabled) s.raised else s.disabledFill, trackShape)
                    .border(1.dp, if (enabled) s.outlineStrong else s.outline, trackShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.align(Alignment.CenterStart).fillMaxHeight()
                        .width(with(density) { dragPx.toDp() } + thumb)
                        .background(s.accentContainer),
                )
                Text(
                    text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (enabled) s.text else s.disabledText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(horizontal = thumb + 8.dp).graphicsLayer { alpha = SlideGesture.labelAlpha(progress) },
                )
            }
            Box(
                Modifier.offset { IntOffset(dragPx.roundToInt(), 0) }.size(thumb)
                    .clip(thumbShape).background(if (enabled) s.accent else s.disabledFill, thumbShape),
                contentAlignment = Alignment.Center,
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(ProxyTokens.iconSize), color = s.onAccent, strokeWidth = 2.dp)
                else Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null,
                    tint = if (enabled) s.onAccent else s.disabledText, modifier = Modifier.size(ProxyTokens.iconSize),
                )
            }
        }
    }
}
