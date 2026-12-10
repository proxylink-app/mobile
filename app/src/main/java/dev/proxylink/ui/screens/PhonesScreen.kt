package dev.proxylink.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.AuthPurpose
import dev.proxylink.core.DeviceKind
import dev.proxylink.core.PhoneLink
import dev.proxylink.core.PhonePeer
import dev.proxylink.ui.components.AppButton
import dev.proxylink.ui.components.AppDialog
import dev.proxylink.ui.components.AppOutlinedButton
import dev.proxylink.ui.components.AppTextButton
import dev.proxylink.ui.components.DeviceIcon
import dev.proxylink.ui.components.Panel
import dev.proxylink.ui.components.ProxySlideAction
import dev.proxylink.ui.components.StateNote
import dev.proxylink.ui.components.SubScreen
import dev.proxylink.ui.components.rememberAuthGuard

// the page "phones" of the settings: the phones and tablets paired for the direct link, and the two ways to pair a new one. while this phone
// waits for the other one the page holds the qr code and the way to cancel, nothing else (the code check and the result come from PhoneLinkHost)
@Composable
fun PhonesSection(onBack: () -> Unit, onScan: () -> Unit) {
    val ctx = LocalContext.current
    val guard = rememberAuthGuard()
    var forgetting by remember { mutableStateOf<PhonePeer?>(null) }
    var forgetReset by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { PhoneLink.load() }
    val st = PhoneLink.state

    SubScreen(stringResource(R.string.title_phones), onBack) {
        if (st.stage == PhoneLink.Stage.WAITING && st.qr != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrView(st.qr) }
            AppOutlinedButton(onClick = { PhoneLink.cancel() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
        } else {
            if (PhoneLink.peers.isEmpty()) StateNote(stringResource(R.string.no_paired_phones))
            PhoneLink.peers.forEach { p ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DeviceIcon(DeviceKind.from(p.kind) ?: DeviceKind.PHONE, modifier = Modifier.padding(end = 12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                DateUtils.formatDateTime(ctx, p.pairedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AppOutlinedButton(onClick = { forgetting = p }) { Text(stringResource(R.string.forget)) }
                    }
                }
            }
            AppButton(onClick = { PhoneLink.beginOffer(ctx) }, modifier = Modifier.fillMaxWidth(), enabled = !st.active) { Text(stringResource(R.string.phone_show_qr)) }
            AppOutlinedButton(onClick = onScan, modifier = Modifier.fillMaxWidth(), enabled = !st.active) { Text(stringResource(R.string.phone_scan_qr)) }
        }
    }

    forgetting?.let { p ->
        AppDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.forget_device_title, p.name)) },
            text = {
                Column {
                    Text(stringResource(R.string.forget_phone_text))
                    // v3: unpairing is confirmed by sliding; it is a change of security, so it is verified first when the user switched that on
                    ProxySlideAction(
                        text = stringResource(R.string.forget),
                        onConfirm = { guard.run(AuthPurpose.SECURITY_CHANGE, onNotDone = { forgetReset++ }) { PhoneLink.forget(p.id); forgetting = null } },
                        modifier = Modifier.padding(top = 16.dp), resetKey = forgetReset,
                    )
                }
            },
            confirmButton = {},
            dismissButton = { AppTextButton(onClick = { forgetting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// the dialogs of a pairing on any screen: connecting, the code both phones must show, and how it ended
@Composable
fun PhoneLinkHost() {
    val st = PhoneLink.state
    when (st.stage) {
        PhoneLink.Stage.CONNECTING -> AppDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.phone_pair_connecting)) },
            text = { CircularProgressIndicator(Modifier.size(24.dp)) },
            confirmButton = {},
            dismissButton = { AppTextButton(onClick = { PhoneLink.cancel() }) { Text(stringResource(R.string.cancel)) } },
        )
        PhoneLink.Stage.CODE -> AppDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.phone_pair_code_title, st.peer)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(st.code.chunked(3).joinToString(" "), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Medium)
                    if (st.answered) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.phone_pair_waiting))
                        }
                    } else {
                        Text(stringResource(R.string.phone_pair_code_text), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = { AppTextButton(onClick = { PhoneLink.answer(true) }, enabled = !st.answered) { Text(stringResource(R.string.phone_pair_same)) } },
            dismissButton = { AppTextButton(onClick = { PhoneLink.answer(false) }, enabled = !st.answered) { Text(stringResource(R.string.phone_pair_different)) } },
        )
        PhoneLink.Stage.DONE, PhoneLink.Stage.DENIED, PhoneLink.Stage.FAILED, PhoneLink.Stage.TIMEOUT, PhoneLink.Stage.NO_NETWORK -> AppDialog(
            onDismissRequest = { PhoneLink.dismiss() },
            title = {
                Text(
                    when (st.stage) {
                        PhoneLink.Stage.DONE -> stringResource(R.string.phone_pair_done, st.peer)
                        PhoneLink.Stage.DENIED -> stringResource(R.string.phone_pair_denied)
                        PhoneLink.Stage.TIMEOUT -> stringResource(R.string.phone_pair_timeout)
                        PhoneLink.Stage.NO_NETWORK -> stringResource(R.string.phone_pair_no_network)
                        else -> stringResource(if (st.error == "full") R.string.phone_pair_full else R.string.phone_pair_failed)
                    },
                )
            },
            confirmButton = { AppTextButton(onClick = { PhoneLink.dismiss() }) { Text(stringResource(R.string.phone_pair_ok)) } },
        )
        else -> Unit
    }
}
