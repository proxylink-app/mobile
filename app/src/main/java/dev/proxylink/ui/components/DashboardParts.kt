package dev.proxylink.ui.components

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.DeviceKind
import dev.proxylink.core.Link
import dev.proxylink.core.NfcShare
import dev.proxylink.core.NfcShare.SendStage
import dev.proxylink.ui.theme.LocalSuccessColor
import androidx.compose.ui.graphics.Color

// the top of the dashboard while connected: this device (small, so it is clear which one is local) and the connected device with its
// state and the way to disconnect. the remote device is the pc the app is connected to; devices seen through the pc are only named
@Composable
fun DeviceHeader() {
    val ctx = LocalContext.current
    val local = DeviceKind.local(ctx)
    Panel {
        // the label says which device this is; an icon beside it only repeated the text
        Text(
            stringResource(if (local == DeviceKind.TABLET) R.string.this_tablet else R.string.this_phone),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            DeviceIcon(DeviceKind.PC, size = 32.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (Link.guest) stringResource(R.string.guest_name, Link.pcName) else Link.pcName,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (Link.prefs.briefStatus) Text(
                    if (Link.latency >= 0) stringResource(R.string.connected_ms, Link.latency.toInt()) else stringResource(R.string.connected),
                    style = MaterialTheme.typography.bodySmall, color = LocalSuccessColor.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.primary,
                )
            }
            ProxyActionButton(Icons.Rounded.LinkOff, stringResource(R.string.disconnect), onClick = { Link.disconnect() }, size = ProxyButtonSize.SMALL)
        }
        if (Link.others.isNotEmpty()) {
            Text(
                stringResource(R.string.others_line, Link.others.joinToString { it.name }),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

// what is running right now, and only while it runs: a file that is being sent or received (progress, cancel) and an open image offer
// to a phone nearby. nothing is shown when nothing runs; the history of transfers lives in the share tab
@Composable
fun ActiveOperations(onOpenNearby: () -> Unit) {
    val live = Link.transfers.values.filter { it.status == "active" || it.status == "waiting" }.sortedByDescending { it.ts }
    val nearby = NfcShare.send
    if (live.isEmpty() && !nearby.active) return
    Panel {
        live.forEach { TransferRow(it) }
        if (nearby.active) {
            val text = when (nearby.stage) {
                SendStage.WAITING -> stringResource(R.string.nfc_ready_main)
                SendStage.SEEN -> stringResource(R.string.nfc_send_seen)
                SendStage.CONNECTED -> stringResource(R.string.nfc_send_connected, nearby.receiver)
                SendStage.SENDING -> stringResource(R.string.nfc_send_sending)
                else -> stringResource(R.string.nfc_send_preparing)
            }
            Column(Modifier.fillMaxWidth().padding(top = if (live.isEmpty()) 0.dp else 12.dp)) {
                Text(stringResource(R.string.share_nearby_name) + " · " + nearby.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (nearby.stage == SendStage.SENDING && nearby.size > 0) {
                    LinearProgressIndicator(progress = { (nearby.bytes.toFloat() / nearby.size).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                Row {
                    AppTextButton(onClick = onOpenNearby, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text(stringResource(R.string.op_open)) }
                    AppTextButton(onClick = { NfcShare.cancelSend() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}
