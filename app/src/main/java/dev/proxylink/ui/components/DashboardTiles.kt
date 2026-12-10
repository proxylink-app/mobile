package dev.proxylink.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Headphones
import dev.proxylink.core.PcAudio
import dev.proxylink.core.ScreenShare
import android.app.Activity
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.proxylink.R
import dev.proxylink.core.Capabilities
import dev.proxylink.core.DashboardLayout
import dev.proxylink.core.Feature
import dev.proxylink.core.Link
import dev.proxylink.core.LinkState
import dev.proxylink.core.TileAction
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.SpojShapes
import kotlin.math.roundToInt

// what a tile of the dashboard can do right now. [hidden]: the tile is not shown at all. [reason]: why the tile cannot be used at the moment, in plain
// words; the tile then looks unavailable and says why, it is never presented as working
class TileInfo(val label: Int, val icon: ImageVector, val hidden: Boolean = false, val reason: Int? = null, val state: Int? = null, val active: Boolean = false) {
    val enabled get() = reason == null
}

fun tileInfo(a: TileAction): TileInfo {
    val connected = Link.state == LinkState.CONNECTED
    return when (a) {
        TileAction.FILE -> TileInfo(
            R.string.tile_file, Icons.Rounded.Description,
            reason = when {
                !connected -> R.string.tile_reason_offline
                Link.transfersBlocked -> R.string.tile_reason_blocked
                !Capabilities.supports(Feature.FILES) -> R.string.tile_reason_peer
                else -> null
            },
        )
        // an image can also go to a phone nearby (nfc or qr), which needs no pc, so this tile is always usable; the sharing step offers
        // only the ways that work for the picked content
        TileAction.IMAGE -> TileInfo(R.string.tile_image, Icons.Rounded.Image)
        // the clipboard is no longer a dashboard action: the value stays in TileAction only so that an older stored layout or layout file that
        // mentions it is still read (it is never shown or edited). the clipboard itself (automatic sync, the send paths, its settings) is untouched
        TileAction.CLIPBOARD -> TileInfo(R.string.tile_clipboard, Icons.Rounded.ContentPaste, hidden = true)
        TileAction.NEARBY_RECEIVE -> TileInfo(R.string.tile_nearby_receive, Icons.Rounded.Nfc)
        // showing the phone screen on the pc: the tile starts and stops it; the state is the real one of the session
        TileAction.SCREEN -> when (ScreenShare.stage) {
            ScreenShare.Stage.IDLE -> TileInfo(R.string.tile_screen, Icons.Rounded.Cast, reason = ScreenShare.unavailable)
            ScreenShare.Stage.ASKING -> TileInfo(R.string.tile_screen, Icons.Rounded.Cast, state = R.string.tile_state_asking, active = true)
            ScreenShare.Stage.LIVE -> TileInfo(R.string.tile_screen, Icons.Rounded.Cast, state = R.string.tile_state_screen_live, active = true)
        }
        // the sound of the pc: the tile opens the choice of where it plays (the pc or this phone with its headphones)
        TileAction.AUDIO -> when (PcAudio.stage) {
            PcAudio.Stage.IDLE -> TileInfo(R.string.tile_audio, Icons.Rounded.Headphones, reason = PcAudio.unavailable)
            PcAudio.Stage.STARTING -> TileInfo(R.string.tile_audio, Icons.Rounded.Headphones, state = R.string.tile_state_starting, active = true)
            PcAudio.Stage.PLAYING -> TileInfo(R.string.tile_audio, Icons.Rounded.Headphones, state = R.string.tile_state_audio_live, active = true)
        }
    }
}

// the width an automatic tile starts from: a base plus a little per letter of its label, so longer names get more room
fun autoTileWidthDp(label: String): Float = (84f + label.length * 7f).coerceIn(112f, 220f)

// the dashboard tiles in the order, sizes and visibility the user set. the layout is edited right here: hold a tile (editing = true), then drag a tile
// to move it (the others reflow, never overlap), drag the handles of the selected tile to change its width and / or height continuously, tap outside
// to finish. nothing is started while editing and the layout is saved when a gesture ends
@Composable
fun DashboardTiles(actions: SendActions, onNearbyReceive: () -> Unit, editing: Boolean, onEditChange: (Boolean) -> Unit) {
    val specs = DashboardLayout.tiles.map { it to tileInfo(it.action) }.filter { !it.second.hidden }
    var selected by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    // the system dialog that asks for the screen capture; only after the user agrees does the sharing begin
    val projection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == Activity.RESULT_OK && d != null) ScreenShare.start(ctx, r.resultCode, d)
    }
    var chooseAudio by remember { mutableStateOf(false) }
    if (chooseAudio) AudioDeviceDialog { chooseAudio = false }
    LaunchedEffect(editing) { if (!editing) selected = null }
    if (editing) {
        if (specs.isNotEmpty()) EditableTiles(specs.map { it.first.action to it.second }, selected) { selected = it }
        return
    }
    val shown = specs.filter { it.first.visible }
    if (shown.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TileFlow(
            items = shown.map { (spec, info) ->
                val label = stringResource(info.label)
                TileItem(
                    key = spec.action.id, width = spec.width, height = spec.height, autoWidthDp = autoTileWidthDp(label),
                    content = {
                        TileBody(
                            label, info.icon, info.reason?.let { stringResource(it) },
                            onClick = when (spec.action) {
                                TileAction.FILE -> actions.file
                                TileAction.IMAGE -> actions.image
                                TileAction.NEARBY_RECEIVE -> onNearbyReceive
                                TileAction.CLIPBOARD -> ({})
                                TileAction.SCREEN -> ({
                                    if (ScreenShare.stage == ScreenShare.Stage.IDLE) projection.launch(ctx.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
                                    else ScreenShare.stop()
                                })
                                TileAction.AUDIO -> ({ chooseAudio = true })
                            },
                            onLongClick = { selected = spec.action.id; onEditChange(true) },
                            state = info.state?.let { stringResource(it) }, active = info.active,
                        )
                    },
                )
            },
            modifier = Modifier.fillMaxWidth(),
            gap = DashboardLayout.gapDp.dp,
        )
        RemoteStatusNotes()
    }
}

// where the sound of the pc plays: on the pc itself (the normal way) or in this phone (so in its headphones). choosing the phone starts the stream
// (only when the user allowed it in Settings and the pc offers it), choosing the pc stops it
@Composable
private fun AudioDeviceDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val onPhone = PcAudio.stage != PcAudio.Stage.IDLE
    AppDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.audio_choose_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFilterChip(selected = !onPhone, onClick = { PcAudio.stop(); onClose() }, label = stringResource(R.string.audio_device_pc))
                    AppFilterChip(
                        selected = onPhone, label = stringResource(R.string.audio_device_phone),
                        onClick = { if (PcAudio.unavailable == null) PcAudio.start(ctx); onClose() },
                    )
                }
                PcAudio.unavailable?.takeIf { !onPhone }?.let { Text(stringResource(it), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = Spoj.colors.text2) }
            }
        },
        confirmButton = { AppTextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

// the real state of the shown screen and the sound: why a session did not start or ended, and that the pc is asked. nothing is shown when all is quiet
@Composable
private fun RemoteStatusNotes() {
    val s = Spoj.colors
    val lines = buildList<Pair<Int, Boolean>> {
        ScreenShare.message?.let { add(it to true) }
        PcAudio.message?.let { add(it to true) }
        if (ScreenShare.stage == ScreenShare.Stage.ASKING) add(R.string.screen_asking to false)
    }
    lines.forEach { (res, error) ->
        Row(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusIcon(if (error) StatusKind.ERROR else StatusKind.INFO, size = 20.dp)
            Text(stringResource(res), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = if (error) s.error else s.text2)
        }
    }
}

// ---- direct editing ----
@Composable
private fun EditableTiles(tiles: List<Pair<TileAction, TileInfo>>, selected: String?, onSelect: (String?) -> Unit) {
    val density = LocalDensity.current
    val all = DashboardLayout.tiles
    val rects = remember { mutableStateMapOf<String, Rect>() }
    var contentW by remember { mutableIntStateOf(0) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    val sc = Spoj.colors

    fun indexOf(key: String) = all.indexOfFirst { it.action.id == key }
    fun minFraction(): Float =
        if (contentW > 0) (with(density) { DashboardLayout.MIN_WIDTH_DP.dp.toPx() } / contentW).coerceIn(DashboardLayout.MIN_WIDTH_FRACTION, 1f) else DashboardLayout.MIN_WIDTH_FRACTION
    // a width and / or a height in px; the one that is null stays as it is (an automatic size is not frozen by changing the other one)
    fun resize(key: String, wPx: Float?, hPx: Float?) {
        val i = indexOf(key); if (i < 0 || contentW <= 0) return
        all[i] = all[i].copy(
            width = wPx?.let { (it / contentW).coerceIn(minFraction(), 1f) } ?: all[i].width,
            height = hPx?.let { (it / density.density).coerceIn(DashboardLayout.MIN_HEIGHT_DP, DashboardLayout.MAX_HEIGHT_DP) } ?: all[i].height,
        )
    }
    fun toggleVisible(key: String) { val i = indexOf(key); if (i >= 0) all[i] = all[i].copy(visible = !all[i].visible) }
    // the same changes as the handles make, for a screen reader (the handles cannot be dragged with TalkBack)
    fun nudge(key: String, dw: Float, dh: Float) {
        val r = rects[key] ?: return
        resize(key, if (dw != 0f) r.width + dw * density.density else null, if (dh != 0f) r.height + dh * density.density else null)
        DashboardLayout.commit()
    }

    val wider = stringResource(R.string.layout_a11y_wider); val narrower = stringResource(R.string.layout_a11y_narrower)
    val taller = stringResource(R.string.layout_a11y_taller); val shorter = stringResource(R.string.layout_a11y_shorter)
    val earlier = stringResource(R.string.layout_earlier); val later = stringResource(R.string.layout_later)

    Box(
        Modifier.fillMaxWidth().onSizeChanged { contentW = it.width }
            .pointerInput(selected) {   // the key: the gesture must see the tile that is selected now
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val zone = 24.dp.toPx()      // half of the 48 dp touch zone of a handle (the drawn handle stays 28 dp)
                    val badge = 48.dp.toPx()
                    // the show / hide button of a tile: a tap (not a drag) on it switches the tile
                    val badgeKey = rects.entries.firstOrNull { Rect(it.value.right - badge, it.value.top, it.value.right, it.value.top + badge).contains(down.position) }?.key
                    if (badgeKey != null) {
                        down.consume()
                        var total = Offset.Zero
                        trackDrag(down.id) { d -> total += d }
                        if (total.getDistance() <= viewConfiguration.touchSlop) { toggleVisible(badgeKey); DashboardLayout.commit() }
                        return@awaitEachGesture
                    }
                    val sel = selected
                    val selRect = sel?.let { rects[it] }
                    if (sel != null && selRect != null) {
                        val corner = Rect(selRect.right - zone, selRect.bottom - zone, selRect.right + zone, selRect.bottom + zone).contains(down.position)
                        val right = Rect(selRect.right - zone, selRect.top + badge, selRect.right + zone, selRect.bottom - zone).contains(down.position)
                        val bottom = Rect(selRect.left + zone, selRect.bottom - zone, selRect.right - zone, selRect.bottom + zone).contains(down.position)
                        if (corner || right || bottom) {
                            down.consume()
                            var total = Offset.Zero
                            trackDrag(down.id) { d ->
                                total += d
                                resize(sel, if (!bottom) selRect.width + total.x else null, if (!right) selRect.height + total.y else null)
                            }
                            DashboardLayout.commit()
                            return@awaitEachGesture
                        }
                    }
                    val hit = rects.entries.firstOrNull { it.value.contains(down.position) }?.key ?: return@awaitEachGesture   // outside: the screen ends editing
                    down.consume()
                    var total = Offset.Zero
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (c.changedToUp()) { c.consume(); if (!moved) onSelect(hit); break }
                        total += c.positionChange()
                        if (!moved && total.getDistance() > viewConfiguration.touchSlop) {
                            moved = true; onSelect(hit); dragKey = hit
                            grab = down.position - (rects[hit]?.topLeft ?: down.position)
                        }
                        if (moved) {
                            dragPos = c.position
                            // the tile under the finger takes the place: the order changes and the flow places everything again, nothing overlaps
                            val target = rects.entries.firstOrNull { it.key != hit && it.value.contains(c.position) }?.key
                            if (target != null) DashboardLayout.move(indexOf(hit), indexOf(target))
                            c.consume()
                        }
                    }
                    dragKey = null
                    if (moved) DashboardLayout.commit()
                }
            },
    ) {
        TileFlow(
            items = tiles.map { (action, info) ->
                val spec = all.first { it.action == action }
                val label = stringResource(info.label)
                val key = action.id
                TileItem(
                    key = key, width = spec.width, height = spec.height, autoWidthDp = autoTileWidthDp(label),
                    modifier = (if (dragKey == key) Modifier.zIndex(1f).graphicsLayer {
                        val r = rects[key]
                        if (r != null) { translationX = dragPos.x - grab.x - r.left; translationY = dragPos.y - grab.y - r.top }
                        alpha = 0.92f
                    } else Modifier).semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(wider) { nudge(key, 24f, 0f); true }, CustomAccessibilityAction(narrower) { nudge(key, -24f, 0f); true },
                            CustomAccessibilityAction(taller) { nudge(key, 0f, 24f); true }, CustomAccessibilityAction(shorter) { nudge(key, 0f, -24f); true },
                            CustomAccessibilityAction(earlier) { val i = indexOf(key); DashboardLayout.move(i, i - 1); DashboardLayout.commit(); true },
                            CustomAccessibilityAction(later) { val i = indexOf(key); DashboardLayout.move(i, i + 1); DashboardLayout.commit(); true },
                        )
                    },
                    content = { TileBody(label, info.icon, null, onClick = null, selected = selected == key, dimmed = !spec.visible) },
                )
            },
            modifier = Modifier.fillMaxWidth(),
            gap = DashboardLayout.gapDp.dp,
            onPlaced = { k, r -> rects[k] = r },
        )
        // the show / hide button of every tile (a hidden tile stays reachable here, dimmed, until it is shown again)
        tiles.forEach { (action, _) ->
            val r = rects[action.id] ?: return@forEach
            val spec = all.first { it.action == action }
            val text = stringResource(if (spec.visible) R.string.layout_tile_hide else R.string.layout_tile_show)
            Box(
                Modifier.offset { IntOffset((r.right - 48.dp.toPx()).roundToInt(), r.top.roundToInt()) }.size(48.dp)
                    .semantics { role = Role.Button; onClick(text) { toggleVisible(action.id); DashboardLayout.commit(); true } },
                contentAlignment = Alignment.Center,
            ) { Icon(if (spec.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, contentDescription = text, tint = sc.text2) }
        }
        // the handles of the selected tile: the corner (both sizes), the right edge (width) and the bottom edge (height); the gesture above reads
        // their places, this is only the drawing
        val sel = selected
        val r = sel?.let { rects[it] }
        if (sel != null && r != null && dragKey == null) {
            val d = stringResource(R.string.layout_handle)
            Box(
                Modifier.offset { IntOffset((r.right - 14.dp.toPx()).roundToInt(), (r.bottom - 14.dp.toPx()).roundToInt()) }
                    .size(28.dp).clip(CircleShape).background(sc.card).padding(3.dp).clip(CircleShape).background(sc.accentUi).semantics { contentDescription = d },
            )
            Box(
                Modifier.offset { IntOffset((r.right - 3.dp.toPx()).roundToInt(), (r.center.y - 14.dp.toPx()).roundToInt()) }
                    .size(6.dp, 28.dp).background(sc.card, RoundedCornerShape(3.dp)).padding(1.dp).background(sc.accentUi, RoundedCornerShape(2.dp)),
            )
            Box(
                Modifier.offset { IntOffset((r.center.x - 14.dp.toPx()).roundToInt(), (r.bottom - 3.dp.toPx()).roundToInt()) }
                    .size(28.dp, 6.dp).background(sc.card, RoundedCornerShape(3.dp)).padding(1.dp).background(sc.accentUi, RoundedCornerShape(2.dp)),
            )
        }
    }
}

// follows one pointer until it is lifted and reports every movement; the events are taken in the first pass, so the tile under the finger and the
// scrolling page do not also react to this drag
private suspend fun AwaitPointerEventScope.trackDrag(id: PointerId, onDelta: (Offset) -> Unit) {
    while (true) {
        val ev = awaitPointerEvent(PointerEventPass.Initial)
        val c = ev.changes.firstOrNull { it.id == id } ?: return
        if (c.changedToUp()) { c.consume(); return }
        val d = c.positionChange()
        if (d != Offset.Zero) { onDelta(d); c.consume() }
    }
}

// the look of one tile: icon plate, label and, only when it cannot be used, why. [onClick] null = a tile that is only drawn (while editing: nothing
// is started). [onLongClick] starts the editing
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TileBody(
    label: String, icon: ImageVector, reason: String?, onClick: (() -> Unit)?, selected: Boolean = false, dimmed: Boolean = false,
    onLongClick: (() -> Unit)? = null, state: String? = null, active: Boolean = false,
) {
    val unavailable = reason != null
    val sc = Spoj.colors
    val shape = SpojShapes.lg
    // a solid card (outline edge 1 dp); the selected tile while editing: accent-container, 2 dp accent-ui edge and the joint
    val border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) sc.accentUi else sc.outline)
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val fill by androidx.compose.animation.animateColorAsState(if (selected) sc.accentContainer else if (down && !unavailable) sc.raised else sc.card, Spoj.anim(160), label = "tileFill")
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (down && !unavailable && onClick != null) 0.98f else 1f, if (down) Spoj.anim(100) else Spoj.anim(140), label = "tileScale",
    )
    val editLabel = stringResource(R.string.layout_edit_action)
    val look = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).background(fill, shape).border(border, shape).spojJoint(selected)
    val clickable = if (onClick != null) {
        Modifier.combinedClickable(
            interactionSource = src, indication = null, role = Role.Button,
            onClick = { if (!unavailable) onClick() },
            onLongClick = onLongClick, onLongClickLabel = editLabel,
        ).semantics { if (unavailable) disabled() }
    } else Modifier
    Box(look.then(clickable)) {
        Column(
            Modifier.fillMaxSize().padding(12.dp).alpha(if (dimmed) 0.65f else if (unavailable) 0.8f else 1f)
                .then(if (DashboardLayout.labels) Modifier else Modifier.semantics { contentDescription = label }),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            IconPlate(icon, size = 40.dp, selected = selected || active, enabled = !unavailable)
            if (DashboardLayout.labels) {
                Spacer(Modifier.height(6.dp))
                Text(label, style = androidx.compose.material3.MaterialTheme.typography.titleSmall, color = sc.text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (state != null) Text(state, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = sc.accentText, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (reason != null) Text(
                reason, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = sc.text2,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
