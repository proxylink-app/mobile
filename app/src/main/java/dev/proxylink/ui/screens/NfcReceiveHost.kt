package dev.proxylink.ui.screens
import dev.proxylink.ui.components.AppTextButton
import dev.proxylink.ui.components.AppDialog
import dev.proxylink.ui.components.ResultMark

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import dev.proxylink.core.AuthPurpose
import dev.proxylink.core.NfcShare
import dev.proxylink.core.NfcShare.RecvStage
import dev.proxylink.ui.components.rememberAuthGuard

// the receiving side of an image offer, shown over any screen: who sends what (asked after the connection is pinned to the phone that was
// touched), accept / decline, progress with cancel, and the result. accepting is verified first when the user switched that on for
// senders that are not the paired pc (a phone that shows up by nfc or qr always is one)
@Composable
fun NfcReceiveHost() {
    val r = NfcShare.recv
    if (r.stage == RecvStage.IDLE) return
    val ctx = LocalContext.current
    val guard = rememberAuthGuard()
    val size = Formatter.formatShortFileSize(ctx, r.size)
    when (r.stage) {
        RecvStage.CONNECTING -> AppDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.nfc_recv_connecting)) },
            text = { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Text(stringResource(R.string.nfc_recv_connecting_text)) } },
            confirmButton = {},
            dismissButton = { AppTextButton(onClick = { NfcShare.cancelReceive() }) { Text(stringResource(R.string.cancel)) } },
        )
        RecvStage.OFFERED -> AppDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.nfc_recv_offer_title, r.sender)) },
            text = {
                Column {
                    Text("${r.name} ($size)", style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.nfc_recv_offer_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { AppTextButton(onClick = { guard.run(AuthPurpose.RECEIVE_UNKNOWN) { NfcShare.acceptReceive() } }) { Text(stringResource(R.string.accept)) } },
            dismissButton = { AppTextButton(onClick = { NfcShare.declineReceive() }) { Text(stringResource(R.string.deny)) } },
        )
        RecvStage.RECEIVING -> AppDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.nfc_recv_receiving, r.name)) },
            text = { LinearProgressIndicator(progress = { if (r.size > 0) (r.bytes.toFloat() / r.size).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {},
            dismissButton = { AppTextButton(onClick = { NfcShare.cancelReceive() }) { Text(stringResource(R.string.cancel)) } },
        )
        else -> AppDialog(
            onDismissRequest = { NfcShare.dismissReceive() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // the receiving finished or failed: the small result mark before the title
                    if (r.stage == RecvStage.DONE || r.stage == RecvStage.FAILED) { ResultMark(success = r.stage == RecvStage.DONE, large = false); Spacer(Modifier.width(12.dp)) }
                Text(
                    stringResource(
                        when (r.stage) {
                            RecvStage.DONE -> R.string.nfc_recv_done
                            RecvStage.DENIED -> R.string.nfc_recv_denied
                            RecvStage.CANCELLED -> R.string.nfc_recv_cancelled
                            else -> R.string.nfc_recv_failed
                        },
                    ),
                )
                }
            },
            text = {
                Text(
                    when {
                        r.stage == RecvStage.DONE -> stringResource(R.string.nfc_recv_done_text, r.name)
                        r.stage == RecvStage.FAILED && r.error == "hash" -> stringResource(R.string.nfc_err_hash_recv)
                        r.stage == RecvStage.FAILED && r.error == "offer" -> stringResource(R.string.nfc_err_offer)
                        r.stage == RecvStage.FAILED -> stringResource(R.string.nfc_err_network)
                        else -> ""
                    },
                )
            },
            confirmButton = { AppTextButton(onClick = { NfcShare.dismissReceive() }) { Text(stringResource(R.string.done)) } },
        )
    }
}
