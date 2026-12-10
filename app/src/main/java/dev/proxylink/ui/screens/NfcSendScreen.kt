package dev.proxylink.ui.screens

import android.content.Intent
import android.nfc.NfcAdapter
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import dev.proxylink.ui.components.ProxyLogo
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.proxylink.R
import dev.proxylink.core.NfcShare
import dev.proxylink.core.NfcShare.SendStage
import dev.proxylink.core.QrCode
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.MonoStyle
import kotlinx.coroutines.delay

// sending one image to a nearby phone (see core/NfcShare.kt): hold the phones together (nfc hands over a one-time ticket) or show the
// qr code as the fallback. the image itself goes over an encrypted local connection only after the other person accepted
@Composable
fun NfcSendScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val st = NfcShare.send
    val adapter = remember { NfcAdapter.getDefaultAdapter(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }       // the user may come back from the nfc system settings
    val nfcOn = tick >= 0 && adapter?.isEnabled == true
    var showQr by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(st.stage) { while (st.stage == SendStage.WAITING) { delay(1000); now = System.currentTimeMillis() } }

    fun leave() { NfcShare.cancelSend(); NfcShare.dismissSend(); onClose() }
    BackHandler { leave() }

    val waiting = st.stage == SendStage.WAITING
    // without working nfc the qr code is shown by itself; with nfc it is one tap away
    val qrShown = waiting && st.qr != null && (showQr || !nfcOn)

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        // while the qr code is shown the screen holds the code, the small logo and the buttons, no text and no timer
        if (!qrShown) ScreenHeader(stringResource(R.string.nfc_send_title))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScrollCompat(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // the sending finished (done) or failed: the result mark instead of the pulse
            if (qrShown) QrView(st.qr!!)
            else if (st.stage == SendStage.DONE || st.stage == SendStage.FAILED) ResultMark(success = st.stage == SendStage.DONE)
            else NfcPulse(active = waiting && nfcOn)
            if (!qrShown) Spacer(Modifier.height(16.dp))
            if (!qrShown) Text(
                stringResource(
                    when (st.stage) {
                        SendStage.IDLE, SendStage.PREPARING -> R.string.nfc_send_preparing
                        SendStage.WAITING -> when {
                            qrShown -> R.string.nfc_send_qr_main
                            else -> R.string.nfc_ready_main
                        }
                        SendStage.SEEN -> R.string.nfc_send_seen
                        SendStage.CONNECTED -> R.string.nfc_send_connected
                        SendStage.SENDING -> R.string.nfc_send_sending
                        SendStage.DONE -> R.string.nfc_send_done
                        SendStage.DENIED -> R.string.nfc_send_denied
                        SendStage.FAILED -> R.string.nfc_send_failed
                        SendStage.CANCELLED -> R.string.nfc_send_cancelled
                        SendStage.TIMEOUT -> R.string.nfc_send_timeout
                        SendStage.NO_NETWORK -> R.string.nfc_send_no_network
                        SendStage.NOT_AN_IMAGE -> R.string.nfc_send_not_image
                    },
                    *(if (st.stage == SendStage.CONNECTED || st.stage == SendStage.DONE || st.stage == SendStage.DENIED) arrayOf(st.receiver) else emptyArray()),
                ),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            // what is offered, and how long the offer lasts
            if (st.name.isNotEmpty() && !qrShown) Text(
                "${st.name} (${Formatter.formatShortFileSize(ctx, st.size)})",
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
            )
            if (waiting && !qrShown) {
                Text(
                    stringResource(if (qrShown) R.string.nfc_send_qr_sub else R.string.nfc_ready_sub) + " " +
                        stringResource(R.string.nfc_send_seconds_left, ((st.expiresAt - now) / 1000).coerceAtLeast(0).toInt()),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                )
                if (adapter == null || !nfcOn) Text(
                    stringResource(if (adapter == null) R.string.nfc_unsupported else R.string.nfc_off) + ". " + stringResource(R.string.nfc_send_use_qr_hint),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (st.stage == SendStage.SENDING) {
                LinearProgressIndicator(
                    progress = { if (st.size > 0) (st.bytes.toFloat() / st.size).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
            }
            if (st.stage == SendStage.FAILED) Text(
                stringResource(if (st.error == "hash") R.string.nfc_err_hash else R.string.nfc_err_network),
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
            if (st.stage == SendStage.NO_NETWORK) Text(
                stringResource(R.string.nfc_hotspot_hint), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
            if (st.error != null && st.stage == SendStage.FAILED) Text(st.error!!, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(16.dp))
            if (waiting && adapter != null && !nfcOn) {
                AppButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }) { Text(stringResource(R.string.nfc_turn_on)) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (waiting && nfcOn && st.qr != null) {
                AppOutlinedButton(onClick = { showQr = !showQr }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (showQr) R.string.nfc_send_show_nfc else R.string.nfc_send_show_qr))
                }
            }
            AppOutlinedButton(onClick = { leave() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (st.active) R.string.cancel else R.string.done))
            }
        }
    }
}

// the qr code as black dots on a white square with a quiet zone, whatever the theme: scanners need that contrast. the data modules are round dots (84 % of the cell), the
// three corner marks are rounded squares (a ring and a block), so the code stays easy to find; the error correction is level H (about 30 %)
@Composable
fun QrView(text: String) {
    val modules = remember(text) { QrCode.encode(text) } ?: return
    val desc = stringResource(R.string.qr_desc)
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth(0.86f).widthIn(max = 340.dp).aspectRatio(1f).clip(shape).background(Color.White, shape)) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = desc }) {
            val count = modules.size
            val cell = size.minDimension / (count + 8)
            val origin = 4 * cell
            fun inMark(x: Int, y: Int) = (x < 7 && y < 7) || (x >= count - 7 && y < 7) || (x < 7 && y >= count - 7)
            for (y in 0 until count) for (x in 0 until count) {
                if (modules[y][x] && !inMark(x, y)) drawCircle(Color.Black, radius = cell * 0.42f, center = Offset(origin + (x + 0.5f) * cell, origin + (y + 0.5f) * cell))
            }
            for ((mx, my) in listOf(0 to 0, count - 7 to 0, 0 to count - 7)) {
                val left = origin + mx * cell
                val top = origin + my * cell
                drawRoundRect(Color.Black, Offset(left + cell / 2, top + cell / 2), Size(6 * cell, 6 * cell), CornerRadius(cell * 1.8f), Stroke(cell))
                drawRoundRect(Color.Black, Offset(left + 2 * cell, top + 2 * cell), Size(3 * cell, 3 * cell), CornerRadius(cell))
            }
        }
        // the logo sits in the empty corner of the quiet zone (outside the modules), so it never covers the code
        Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).clearAndSetSemantics {}) { ProxyLogo(size = 16.dp, useBrand = true) }
    }
}
