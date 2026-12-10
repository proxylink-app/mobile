package dev.proxylink.ui.screens

import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import android.provider.Settings
import dev.proxylink.ui.theme.accentQuiet
import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.proxylink.R
import dev.proxylink.core.Hotspot
import dev.proxylink.core.History
import dev.proxylink.core.Link
import dev.proxylink.core.LinkState
import dev.proxylink.core.PhoneLink
import dev.proxylink.ui.components.ProxyPillButton
import dev.proxylink.ui.components.isWideScreen
import dev.proxylink.ui.components.proxyIcon
import dev.proxylink.ui.components.rememberSendActions
import dev.proxylink.ui.theme.LocalSuccessColor
import dev.proxylink.ui.theme.AccentStore
import dev.proxylink.ui.theme.DotState
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.monoStyle

// the dashboard of v3.0.0: a title, ONE status card and a 2x2 grid of the actions. nothing scrolls: the grid takes the height that is left.
// the five states of the card come from what is really running (the link, the phone offer, the hotspot, a transfer); nothing is simulated
private enum class Status { NOT_CONNECTED, CONNECTING, QR, HOTSPOT, CONNECTED, TRANSFER }

@Composable
fun DashboardScreen(
    onScan: () -> Unit, onShowQr: () -> Unit, onNfc: () -> Unit, onNearbySend: () -> Unit, onNearbyReceive: () -> Unit,
    onOpenSettings: (String) -> Unit = {}, onOpenShare: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val actions = rememberSendActions()
    val connected = Link.state == LinkState.CONNECTED
    val needConnect = stringResource(R.string.dash_need_connect)
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) Hotspot.start(ctx) else Hotspot.fail("permission denied")
    }
    val live = Link.transfers.values.filter { it.status == "active" || it.status == "waiting" }.maxByOrNull { it.ts }
    val status = when {
        connected && live != null -> Status.TRANSFER
        connected -> Status.CONNECTED
        Link.state == LinkState.CONNECTING -> Status.CONNECTING
        Hotspot.ssid != null -> Status.HOTSPOT
        PhoneLink.state.stage == PhoneLink.Stage.PREPARING || PhoneLink.state.stage == PhoneLink.Stage.WAITING -> Status.QR
        else -> Status.NOT_CONNECTED
    }
    fun needDevice() { Toast.makeText(ctx, needConnect, Toast.LENGTH_SHORT).show() }
    // the third row: small facts and quick actions from what really exists (the history file, the clipboard setting, the link)
    var textDialog by remember { mutableStateOf(false) }
    val clipOn = Link.prefs.clipEnabled
    val received = remember(History.items.size) { History.items.count { it.dir == "in" } }
    val lastTs = remember(History.items.size) { History.items.maxOfOrNull { it.ts } }
    // a short phone in landscape has no room for it: the row is shown from 520 dp of height
    val statRow = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 520

    val wide = isWideScreen()
    // the three parts of the page, put one under the other on a phone, in two columns on a tablet (the card of the device on the left, the grid on
    // the right)
    val header: @Composable () -> Unit = {
        // 1. the top: only the name, no icons
        Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                stringResource(R.string.dash_app_title),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium), color = Spoj.colors.text,
            )
        }
    }
    // 3 + 4. the heading of the grid and the grid: every tile takes half of the height that is left
    val grid: @Composable ColumnScope.() -> Unit = {
        Text(
            stringResource(R.string.dash_send),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = Spoj.colors.text2,
            modifier = Modifier.padding(top = if (wide) 0.dp else ProxyTokens.section, bottom = ProxyTokens.gap),
        )
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
                Tile(R.drawable.ic_file, stringResource(R.string.dash_tile_file), stringResource(R.string.dash_tile_file_hint), !connected, needConnect) {
                    if (connected) actions.file() else needDevice()
                }
                Tile(R.drawable.ic_image, stringResource(R.string.dash_tile_image), stringResource(R.string.dash_tile_image_hint), !connected, needConnect) {
                    if (connected) actions.image() else needDevice()
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
                Tile(R.drawable.ic_qr_show, stringResource(R.string.dash_tile_qr), stringResource(R.string.dash_tile_qr_hint), false, null) { onShowQr() }
                Tile(R.drawable.ic_link, stringResource(R.string.dash_tile_net), stringResource(R.string.dash_tile_net_hint), false, null) {
                    // the hotspot is started here; its network name and password are on the connection page of the settings
                    if (Hotspot.ssid != null) onOpenSettings("connection")
                    else perms.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES))
                }
            }
        }
        if (statRow) {
            Spacer(Modifier.height(ProxyTokens.gap))
            Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
                StatTile(stringResource(R.string.dash_stat_received), received.toString(), false, null) { onOpenShare() }
                if (clipOn) StatTile(stringResource(R.string.dash_stat_clipboard), stringResource(R.string.share_send), !connected, needConnect) {
                    if (connected) actions.clipboard() else needDevice()
                }
                StatTile(stringResource(R.string.dash_stat_text), stringResource(R.string.dash_stat_write), !connected, needConnect) {
                    if (connected) textDialog = true else needDevice()
                }
                StatTile(
                    stringResource(R.string.dash_stat_last),
                    if (lastTs == null) stringResource(R.string.dash_stat_none)
                    else android.text.format.DateUtils.getRelativeTimeSpanString(lastTs, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS, android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                    false, null,
                ) { onOpenShare() }
            }
        }
    }
    if (textDialog) TextSendDialog(onClose = { textDialog = false })
    if (!wide) {
        Column(Modifier.fillMaxSize().padding(horizontal = ProxyTokens.screenMargin)) {
            header()
            Spacer(Modifier.height(ProxyTokens.gap))
            // 2. the status card
            StatusCard(status, live, onScan)
            grid()
            Spacer(Modifier.height(ProxyTokens.gap))
        }
    } else {
        Row(Modifier.fillMaxSize().padding(horizontal = ProxyTokens.screenMargin), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.section)) {
            Column(Modifier.weight(0.4f).fillMaxHeight()) {
                header()
                Spacer(Modifier.height(ProxyTokens.gap))
                StatusCard(status, live, onScan)
            }
            Column(Modifier.weight(0.6f).fillMaxHeight()) {
                Spacer(Modifier.height(44.dp + ProxyTokens.gap))
                grid()
                Spacer(Modifier.height(ProxyTokens.gap))
            }
        }
    }
}

@Composable
private fun StatusCard(status: Status, live: dev.proxylink.core.Transfer?, onScan: () -> Unit) {
    val s = Spoj.colors
    val shape = RoundedCornerShape(12.dp)
    val success = LocalSuccessColor.current.takeIf { it != Color.Unspecified } ?: s.accentText
    // the dot says what is going on: grey = nothing is looked for, amber = a device is being looked for or waited for (connecting, a code, the hotspot),
    // green = connected or a transfer runs (the dot pulses during a transfer, only when the system animations are on). in the black-and-white theme the
    // colors follow the accent that was chosen in the settings
    val dotState = when (status) { Status.CONNECTED, Status.TRANSFER -> DotState.CONNECTED; Status.NOT_CONNECTED -> DotState.IDLE; else -> DotState.WAITING }
    val dot = AccentStore.dot(s, dotState, brandWaiting = s.warning, brandConnected = success)
    val deviceName = if (Link.guest) stringResource(R.string.guest_name, Link.pcName) else Link.pcName
    val host = Link.connectedHost
    var mono = false
    val title: String; val line: String
    when (status) {
        Status.NOT_CONNECTED -> { title = stringResource(R.string.dash_not_connected); line = stringResource(R.string.dash_not_connected_hint) }
        Status.CONNECTING -> { title = stringResource(R.string.dash_connecting); line = stringResource(R.string.dash_connecting_hint) }
        Status.QR -> { title = stringResource(R.string.dash_qr_created); line = stringResource(R.string.dash_qr_waiting) }
        Status.HOTSPOT -> { title = stringResource(R.string.dash_hotspot_ready); line = stringResource(R.string.dash_hotspot_waiting) }
        Status.CONNECTED -> {
            title = deviceName; mono = true
            line = if (host != null) stringResource(R.string.dash_connected_ip, host) else stringResource(R.string.dash_connected)
        }
        Status.TRANSFER -> {
            title = stringResource(R.string.dash_transfer)
            val pct = if (live != null && live.size > 0) (live.bytes * 100 / live.size).toInt().coerceIn(0, 100) else 0
            line = stringResource(R.string.dash_transfer_line, pct, live?.name ?: "")
        }
    }
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(shape).background(s.card, shape).border(0.5.dp, s.outline, shape).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(dot, pulse = status == Status.TRANSFER)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = s.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                line, style = (if (mono) monoStyle() else MaterialTheme.typography.bodySmall).copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
                color = s.text2, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        when (status) {
            Status.NOT_CONNECTED -> ProxyPillButton(stringResource(R.string.dash_scan), primary = true, onClick = onScan)
            Status.CONNECTING -> ProxyPillButton(stringResource(R.string.dash_cancel), primary = false) { Link.disconnect() }
            Status.QR -> ProxyPillButton(stringResource(R.string.dash_cancel), primary = false) { PhoneLink.cancel() }
            Status.HOTSPOT -> ProxyPillButton(stringResource(R.string.dash_cancel), primary = false) { Hotspot.stop() }
            Status.CONNECTED -> ProxyPillButton(stringResource(R.string.dash_disconnect), primary = false) { Link.disconnect() }
            Status.TRANSFER -> {
                val p = if (live != null && live.size > 0) (live.bytes.toFloat() / live.size).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { p }, modifier = Modifier.width(72.dp).height(4.dp).clip(CircleShape),
                    color = AccentStore.mark(s, s.accent, DotState.CONNECTED), trackColor = s.raisedHigh,
                )
            }
        }
    }
}

// a small tile of the third row (80 dp): the name on top, the value or action word below; same corners and edge as the big tiles
@Composable
private fun RowScope.StatTile(title: String, value: String, unavailable: Boolean, unavailableText: String?, onClick: () -> Unit) {
    val s = Spoj.colors
    val shape = RoundedCornerShape(12.dp)
    val fill = if (unavailable) s.disabledFill else s.card
    val ink = if (unavailable) s.disabledText else s.text
    val ink2 = if (unavailable) s.disabledText else s.text2
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(shape).background(fill, shape).border(0.5.dp, s.outline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (unavailable && unavailableText != null) stateDescription = unavailableText }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp), color = ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// the text to the connected device: the same Link.sendText as the share screen uses; nothing is sent when the link is gone
@Composable
private fun TextSendDialog(onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    dev.proxylink.ui.components.AppDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.dash_text_title)) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6,
                label = { Text(stringResource(R.string.dash_text_hint)) },
            )
        },
        confirmButton = {
            dev.proxylink.ui.components.AppTextButton(onClick = { if (text.isNotBlank()) Link.sendText(text); onClose() }, enabled = text.isNotBlank()) { Text(stringResource(R.string.share_send)) }
        },
        dismissButton = { dev.proxylink.ui.components.AppTextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

// a tile of the grid: 12 dp corners, a 0.5 dp edge, the icon 24 dp top left, the title 15 sp and the caption 12 sp at the bottom. a tile that
// cannot be used now (no connected device) is gray and still answers a touch with a short hint instead of staying silent
@Composable
private fun RowScope.Tile(icon: Int, title: String, caption: String, unavailable: Boolean, unavailableText: String?, onClick: () -> Unit) {
    val s = Spoj.colors
    val shape = RoundedCornerShape(12.dp)
    val fill = if (unavailable) s.disabledFill else s.card
    val ink = if (unavailable) s.disabledText else s.text
    val ink2 = if (unavailable) s.disabledText else s.text2
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(shape).background(fill, shape).border(0.5.dp, s.outline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (unavailable && unavailableText != null) stateDescription = unavailableText }
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(proxyIcon(icon), contentDescription = null, tint = if (unavailable) s.disabledText else s.accentQuiet, modifier = Modifier.size(24.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp), color = ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// the status dot, 10 dp. during a transfer it pulses, but only when the system animations are on (otherwise it stays steady)
@Composable
private fun StatusDot(color: Color, pulse: Boolean) {
    val ctx = LocalContext.current
    val animations = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    if (pulse && animations) {
        val t = rememberInfiniteTransition(label = "dot")
        val a by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dotAlpha")
        Box(Modifier.size(10.dp).alpha(a).background(color, CircleShape))
    } else {
        Box(Modifier.size(10.dp).background(color, CircleShape))
    }
}
