package dev.proxylink.ui.screens

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.NearbyBle
import dev.proxylink.core.NearbyProtocol
import dev.proxylink.core.NearbyProtocol.Failure
import dev.proxylink.core.NearbyProtocol.SendStage
import dev.proxylink.core.NearbyShare
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.MonoStyle
import kotlinx.coroutines.delay

// sending a file to a device nearby (docs/nearby.md, point 4): pick the file, search, pick the device, compare the code, wait for the answer, the temporary
// network, the transfer. nothing is asked or started before the person picks a file; the one sentence about the location comes before the system dialog
@Composable
fun NearbySendScreen(onClose: () -> Unit, onScanQr: () -> Unit) {
    val ctx = LocalContext.current
    val st = NearbyShare.send
    var pending by remember { mutableStateOf<Uri?>(null) }
    var denied by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(st.stage) { while (st.stage == SendStage.REQUEST) { delay(1000); now = System.currentTimeMillis() } }

    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val uri = pending
        if (uri != null && granted.values.all { it }) NearbyShare.beginSend(ctx, uri) else denied = true
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pending = uri; denied = false
            val missing = NearbyBle.missing(ctx, NearbyBle.SEND_PERMISSIONS)
            if (missing.isEmpty()) NearbyShare.beginSend(ctx, uri) else perms.launch(missing.toTypedArray())
        }
    }

    fun leave() { NearbyShare.cancelSend(); NearbyShare.dismissSend(); onClose() }
    BackHandler { leave() }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        ScreenHeader(stringResource(R.string.nearby_title))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScrollCompat(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (st.name.isNotEmpty()) Text(
                "${st.name} (${Formatter.formatShortFileSize(ctx, st.size)})", style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 16.dp),
            )
            when (st.stage) {
                SendStage.PICK -> {
                    Text(stringResource(R.string.nearby_why), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    if (denied) Text(
                        stringResource(R.string.nearby_err_perm), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    AppButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.nearby_pick)) }
                }
                SendStage.SEARCH -> {
                    Text(stringResource(R.string.nearby_searching), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
                }
                SendStage.LIST -> {
                    Text(stringResource(R.string.nearby_found, st.found.size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                    st.found.forEach { f ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.nearby_device), style = MaterialTheme.typography.bodyLarge)
                                Text("#${f.tag} · ${f.rssi} dBm", style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            AppButton(onClick = { NearbyShare.choose(f.address) }) { Text(stringResource(R.string.nearby_send)) }
                        }
                    }
                }
                SendStage.CONNECTING ->
                    Text(stringResource(R.string.nearby_connecting), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                SendStage.VERIFY -> {
                    Text(stringResource(R.string.nearby_verify), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(st.code, style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 16.dp))
                    if (st.receiver.isNotEmpty()) Text(stringResource(R.string.nearby_receiver, st.receiver), style = MaterialTheme.typography.bodyMedium)
                }
                SendStage.REQUEST ->
                    Text(
                        stringResource(R.string.nearby_request_wait, ((st.deadline - now) / 1000).coerceAtLeast(0).toInt()),
                        style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                    )
                SendStage.HOTSPOT -> {
                    Text(stringResource(R.string.nearby_hotspot), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
                }
                SendStage.TRANSFER -> {
                    val frac = if (st.size > 0) (st.bytes.toFloat() / st.size).coerceIn(0f, 1f) else 0f
                    Text(stringResource(R.string.nearby_sending, (frac * 100).toInt()), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                }
                SendStage.DONE -> {
                    ResultMark(success = true)
                    Text(stringResource(R.string.nearby_done), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
                }
                SendStage.FAILED -> {
                    ResultMark(success = false)
                    Text(
                        stringResource(failureText(st.failure)), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (st.stage == SendStage.VERIFY) {
                AppButton(onClick = { NearbyShare.confirmCode() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.nearby_code_ok)) }
                AppOutlinedButton(onClick = { NearbyShare.codeDiffers() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.nearby_code_differs)) }
            }
            if (st.stage == SendStage.FAILED && st.failure == Failure.NOTHING_FOUND) {
                AppButton(onClick = { NearbyShare.dismissSend(); pending?.let { u -> NearbyShare.beginSend(ctx, u) } }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.nearby_again))
                }
                AppOutlinedButton(onClick = { NearbyShare.dismissSend(); onClose(); onScanQr() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.nearby_scan_qr))
                }
            }
            AppOutlinedButton(onClick = { leave() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (st.active) R.string.cancel else R.string.close))
            }
        }
    }
}

// the text of a failure (docs/nearby.md, point 9)
internal fun failureText(f: Failure?): Int = when (f) {
    Failure.BLUETOOTH_OFF -> R.string.nearby_err_bt_off
    Failure.PERMISSION -> R.string.nearby_err_perm
    Failure.NOTHING_FOUND -> R.string.nearby_err_none
    Failure.DECLINED -> R.string.nearby_err_declined
    Failure.EXPIRED -> R.string.nearby_err_expired
    Failure.HOTSPOT_FAILED -> R.string.nearby_err_hotspot
    Failure.JOIN_CANCELLED -> R.string.nearby_err_join
    Failure.HASH_MISMATCH -> R.string.nearby_err_hash
    Failure.CODE_MISMATCH -> R.string.nearby_err_code
    Failure.TOO_BIG -> R.string.nearby_err_big
    null -> R.string.nearby_err_join
}
