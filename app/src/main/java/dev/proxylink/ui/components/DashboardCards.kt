package dev.proxylink.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.AuthPurpose
import dev.proxylink.core.Biometrics
import dev.proxylink.core.History
import dev.proxylink.core.Item
import dev.proxylink.core.Link
import dev.proxylink.core.PhoneLink
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.SpojShapes

// the two qr actions of the connection: show the qr code of this phone, scan one. equal buttons side by side
@Composable
fun QrButtons(onShowQr: () -> Unit, onScan: () -> Unit, modifier: Modifier = Modifier) {
    val busy = PhoneLink.state.active
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
        ProxyActionButton(
            proxyIcon(R.drawable.ic_qr_show), stringResource(R.string.phone_show_qr), onShowQr, Modifier.weight(1f),
            if (busy) ProxyActionVariant.DISABLED else ProxyActionVariant.WIDE,
        )
        ProxyActionButton(proxyIcon(R.drawable.ic_qr_scan), stringResource(R.string.nc_scan_qr), onScan, Modifier.weight(1f), ProxyActionVariant.WIDE)
    }
}

// one tile of the 2x2 grid: a big value, a caption on the bottom line and a small arrow in the top right corner (the tile opens the page it counts)
@Composable
private fun RowScope.StatTile(value: String, label: String, onClick: () -> Unit) {
    val s = Spoj.colors
    Column(
        Modifier.weight(1f).fillMaxHeight().heightIn(min = 112.dp).clip(SpojShapes.lg).background(s.card, SpojShapes.lg).border(1.dp, s.outline, SpojShapes.lg)
            .spojClickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$label: $value" }
            .padding(ProxyTokens.section),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = s.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_arrow_up_right), contentDescription = null, tint = s.text2, modifier = Modifier.size(ProxyTokens.iconSize))
        }
        Spacer(Modifier.weight(1f))
        Text(label, style = MaterialTheme.typography.bodySmall, color = s.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// the 2x2 tiles: devices, sent, received, security. only real data: the number of remembered devices (pc and phones), the items of the history by
// direction, and whether the app asks for a verification for at least one important action (zero or off when there is nothing)
@Composable
fun StatTiles(onDevices: () -> Unit, onSent: () -> Unit, onReceived: () -> Unit, onSecurity: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { PhoneLink.load() }
    val devices = Link.known.size + PhoneLink.peers.size
    val sent = History.items.count { it.dir == "out" }
    val received = History.items.count { it.dir == "in" }
    val secured = AuthPurpose.entries.any { Biometrics.required(it) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
            StatTile("$devices", stringResource(R.string.tile_devices), onDevices)
            StatTile("$sent", stringResource(R.string.tile_sent), onSent)
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
            StatTile("$received", stringResource(R.string.tile_received), onReceived)
            StatTile(stringResource(if (secured) R.string.tile_security_on else R.string.tile_security_off), stringResource(R.string.tile_security), onSecurity)
        }
    }
}

private fun Item.iconRes(): Int = when (type) {
    "image" -> R.drawable.ic_image
    "file" -> R.drawable.ic_file
    "link" -> R.drawable.ic_link
    else -> R.drawable.ic_text
}

// the latest items of the sharing history: a round icon, the name, the direction and the time. empty history is an empty state
@Composable
fun HistoryCard(modifier: Modifier = Modifier) {
    val s = Spoj.colors
    val recent = History.items.sortedByDescending { it.ts }.take(5)
    Panel(modifier, title = stringResource(R.string.history_title)) {
        if (recent.isEmpty()) StateNote(stringResource(R.string.history_empty))
        recent.forEach { item ->
            val dir = stringResource(if (item.dir == "out") R.string.tile_sent else R.string.tile_received)
            val time = DateUtils.getRelativeTimeSpanString(item.ts, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
            Row(
                Modifier.fillMaxWidth().padding(vertical = ProxyTokens.gap).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(s.raised, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(item.iconRes()), contentDescription = null, tint = s.accentText, modifier = Modifier.size(ProxyTokens.iconSize))
                }
                Column(Modifier.weight(1f)) {
                    Text(item.text, style = MaterialTheme.typography.bodyMedium, color = s.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$dir · $time", style = MaterialTheme.typography.bodySmall, color = s.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
