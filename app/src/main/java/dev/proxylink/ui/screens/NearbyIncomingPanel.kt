package dev.proxylink.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.NearbyProtocol.Failure
import dev.proxylink.core.NearbyProtocol.RecvStage
import dev.proxylink.core.NearbyShare
import dev.proxylink.ui.components.*

// a request from a device nearby (docs/nearby.md, point 5). the request, the result and the failure use the one bottom panel of the app (ProxyPanel,
// the same as every other incoming request); only the short joining and receiving, which the panel has no progress for, show a small sheet.
// nothing is shown while there is no request. the notice about the network comes before the person accepts
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyIncomingPanel() {
    val st = NearbyShare.recv
    val ctx = LocalContext.current
    LaunchedEffect(st.stage, st.failure, st.name) {
        when (st.stage) {
            RecvStage.REQUEST -> ProxyPanel.show(
                PanelContent(
                    kind = PanelKind.REQUEST,
                    title = ctx.getString(R.string.nearby_req_title),
                    message = ctx.getString(R.string.nearby_req_text, st.sender, st.name, Formatter.formatShortFileSize(ctx, st.size)) + ". " + ctx.getString(R.string.nearby_req_wifi),
                    closeLabel = ctx.getString(R.string.panel_reject),
                    onClose = { NearbyShare.declineReceive() },
                    details = listOf(
                        ctx.getString(R.string.demo_label_name) to st.name,
                        ctx.getString(R.string.demo_label_size) to Formatter.formatShortFileSize(ctx, st.size),
                        ctx.getString(R.string.demo_label_from) to st.sender,
                    ),
                    primaryLabel = ctx.getString(R.string.panel_accept), onPrimary = { NearbyShare.acceptReceive() },
                    secondaryLabel = ctx.getString(R.string.panel_reject), onSecondary = { NearbyShare.declineReceive() },
                    expiresAtMs = st.deadline,
                    note = ctx.getString(R.string.nearby_req_code, st.code),
                ),
            )
            RecvStage.DONE -> ProxyPanel.show(PanelContent(PanelKind.SUCCESS, ctx.getString(R.string.nearby_received, st.name), "", ctx.getString(R.string.panel_close), { NearbyShare.dismissReceive() }))
            RecvStage.FAILED -> ProxyPanel.show(
                PanelContent(
                    if (st.failure == Failure.EXPIRED) PanelKind.EXPIRED else PanelKind.FAILED, ctx.getString(failureText(st.failure)), "",
                    ctx.getString(R.string.panel_close), { NearbyShare.dismissReceive() },
                ),
            )
            else -> {}
        }
    }
    if (st.stage != RecvStage.JOIN && st.stage != RecvStage.TRANSFER) return
    ModalBottomSheet(onDismissRequest = { NearbyShare.cancelReceive() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (st.stage == RecvStage.JOIN) {
                Text(stringResource(R.string.nearby_joining), style = MaterialTheme.typography.titleLarge)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                val frac = if (st.size > 0) (st.bytes.toFloat() / st.size).coerceIn(0f, 1f) else 0f
                Text(stringResource(R.string.nearby_receiving, (frac * 100).toInt()), style = MaterialTheme.typography.titleLarge)
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
            }
            AppOutlinedButton(onClick = { NearbyShare.cancelReceive() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
        }
    }
}
