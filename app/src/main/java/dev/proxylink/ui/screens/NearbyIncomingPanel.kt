package dev.proxylink.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.NearbyProtocol.RecvStage
import dev.proxylink.core.NearbyShare
import dev.proxylink.ui.components.*
import kotlinx.coroutines.delay

// the bottom panel of an incoming request from a device nearby (docs/nearby.md, point 5): who sends what, the code to compare, the time left, decline
// and accept. it shows nothing at all while no request is there. the notice about the network comes before the person accepts
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyIncomingPanel() {
    val st = NearbyShare.recv
    if (st.stage == RecvStage.IDLE) return
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(st.stage) { while (st.stage == RecvStage.REQUEST) { delay(1000); now = System.currentTimeMillis() } }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dismiss = {
        when (st.stage) {
            RecvStage.REQUEST -> NearbyShare.declineReceive()
            RecvStage.JOIN, RecvStage.TRANSFER -> NearbyShare.cancelReceive()
            else -> NearbyShare.dismissReceive()
        }
    }
    ModalBottomSheet(onDismissRequest = { dismiss() }, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (st.stage) {
                RecvStage.REQUEST -> {
                    Text(stringResource(R.string.nearby_req_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.nearby_req_text, st.sender, st.name, Formatter.formatShortFileSize(ctx, st.size)),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(stringResource(R.string.nearby_req_code, st.code), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.nearby_req_wifi), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(R.string.nearby_request_wait, ((st.deadline - now) / 1000).coerceAtLeast(0).toInt()),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppOutlinedButton(onClick = { NearbyShare.declineReceive() }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.nearby_decline)) }
                        AppButton(onClick = { NearbyShare.acceptReceive() }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.nearby_accept)) }
                    }
                }
                RecvStage.JOIN -> {
                    Text(stringResource(R.string.nearby_joining), style = MaterialTheme.typography.titleLarge)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    AppOutlinedButton(onClick = { NearbyShare.cancelReceive() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
                }
                RecvStage.TRANSFER -> {
                    val frac = if (st.size > 0) (st.bytes.toFloat() / st.size).coerceIn(0f, 1f) else 0f
                    Text(stringResource(R.string.nearby_receiving, (frac * 100).toInt()), style = MaterialTheme.typography.titleLarge)
                    LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                    AppOutlinedButton(onClick = { NearbyShare.cancelReceive() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
                }
                RecvStage.DONE -> {
                    Text(stringResource(R.string.nearby_received, st.name), style = MaterialTheme.typography.titleLarge)
                    AppButton(onClick = { NearbyShare.dismissReceive() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.close)) }
                }
                RecvStage.FAILED -> {
                    Text(stringResource(failureText(st.failure)), style = MaterialTheme.typography.titleLarge)
                    AppButton(onClick = { NearbyShare.dismissReceive() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.close)) }
                }
                RecvStage.IDLE -> {}
            }
        }
    }
}
