package dev.proxylink.ui.screens

import dev.proxylink.ui.theme.monoStyle
import android.content.Intent
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.res.stringResource
import dev.proxylink.R
import dev.proxylink.core.KnownDevice
import dev.proxylink.core.Link
import dev.proxylink.core.LinkState
import dev.proxylink.core.Peer
import dev.proxylink.core.PhoneLink
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.MonoStyle

@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    Row(
        Modifier.fillMaxWidth()
            .spojClickable(enabled = enabled, role = Role.Button) { haptic(); onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// shown on the dashboard while no device is connected: connect, reconnect, forget
@Composable
fun NotConnectedScreen(
    onScan: () -> Unit, onShowQr: () -> Unit, onNfc: () -> Unit, onNearbySend: () -> Unit, onNearbyReceive: () -> Unit,
    onOpenSettings: (String) -> Unit = {}, onOpenShare: () -> Unit = {},
    editing: Boolean = false, onEditChange: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val actions = rememberSendActions()
    var pairFor by remember { mutableStateOf<Peer?>(null) }
    var forgetting by remember { mutableStateOf<KnownDevice?>(null) }

    // nfc state is re-read when the user comes back from the system settings
    val adapter = remember { NfcAdapter.getDefaultAdapter(ctx) }
    var nfcTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { nfcTick++ }
    val nfcOn = nfcTick >= 0 && adapter?.isEnabled == true

    Column(
        Modifier.fillMaxSize().verticalScrollCompat().padding(horizontal = dev.proxylink.ui.theme.ProxyTokens.screenMargin, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(dev.proxylink.ui.theme.ProxyTokens.section),
    ) {
        ScreenHeader("proxylink")

        Panel {
            Text(
                when (Link.state) {
                    LinkState.CONNECTING -> stringResource(R.string.nc_connecting, Link.pcName)
                    LinkState.NEEDS_PAIR -> stringResource(R.string.nc_needs_pair)
                    else -> stringResource(R.string.nc_not_connected)
                },
                style = MaterialTheme.typography.titleMedium,
            )
            if (Link.pairError) {
                StateNote(stringResource(R.string.nc_pair_failed), NoteKind.ERROR)
            }
            // why the last attempt failed, in plain words (the buttons to try again are in the panel of each known computer below)
            val err = Link.lastError
            if (Link.state == LinkState.IDLE && err != null && !Link.pairError) StateNote(linkErrorText(err), NoteKind.ERROR)
            // v3: the connection card also holds the two qr actions
            Spacer(Modifier.height(dev.proxylink.ui.theme.ProxyTokens.gap))
            QrButtons(onShowQr, onScan)
        }

        // an image offer to a phone nearby keeps showing while it is open, with or without a pc
        ActiveOperations(onNearbySend)
        StatTiles(
            onDevices = { onOpenSettings("connection") }, onSent = onOpenShare, onReceived = onOpenShare, onSecurity = { onOpenSettings("privacy") },
        )
        HistoryCard()

        SectionTitle(stringResource(R.string.nc_connect))
        Panel {
            // the nfc screen itself explains a switched off nfc and offers the system settings
            if (adapter == null) ActionRow(Icons.Default.Nfc, "nfc", stringResource(R.string.nfc_unsupported), enabled = false) {}
            else ActionRow(Icons.Default.Nfc, "nfc", stringResource(if (nfcOn) R.string.nfc_row_ready else R.string.nfc_off), onClick = onNfc)
            // new devices found on the network that are not paired yet
            Link.peers.filter { Link.prefs.secret(it.id) == null }.forEach { p ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ActionRow(Icons.Default.Devices, p.name, stringResource(R.string.nc_enter_code)) { pairFor = p }
            }
        }

        // the same tiles as when connected; what needs a pc says so, the image and receive tiles work for a phone nearby without one
        DashboardTiles(actions, onNearbyReceive, editing, onEditChange)

        if (Link.known.isNotEmpty()) {
            SectionTitle(stringResource(R.string.nc_paired_devices))
            Link.known.forEach { d ->
                val inRange = Link.peers.any { it.id == d.id }
                val searching = Link.reconnecting == d.id
                Panel {
                    Text(d.name, style = MaterialTheme.typography.titleMedium)
                    StateNote(
                        when {
                            searching -> stringResource(R.string.nc_searching)
                            inRange -> stringResource(R.string.nc_in_range)
                            else -> stringResource(R.string.nc_not_in_range)
                        },
                        if (searching) NoteKind.LOADING else NoteKind.EMPTY,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (searching) {
                            AppOutlinedButton(onClick = { Link.cancelReconnect() }) { Text(stringResource(R.string.nc_stop)) }
                        } else {
                            AppButton(onClick = { Link.reconnect(d.id) }) { Text(stringResource(R.string.nc_reconnect)) }
                        }
                        AppOutlinedButton(onClick = { forgetting = d }) { Text(stringResource(R.string.forget)) }
                    }
                }
            }
        }
    }

    forgetting?.let { d ->
        AppDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.nc_forget_title, d.name)) },
            text = { Text(stringResource(R.string.nc_forget_text)) },
            confirmButton = { AppTextButton(onClick = { Link.forget(d.id); forgetting = null }) { Text(stringResource(R.string.forget)) } },
            dismissButton = { AppTextButton(onClick = { forgetting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    pairFor?.let { p ->
        var code by remember { mutableStateOf("") }
        AppDialog(
            onDismissRequest = { pairFor = null },
            title = { Text(stringResource(R.string.nc_pair_with, p.name)) },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.nc_code_label)) },
                    singleLine = true,
                    colors = appFieldColors(), shape = dev.proxylink.ui.theme.SpojShapes.md,
                    modifier = Modifier.glassField(),
                    textStyle = monoStyle(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
            },
            confirmButton = {
                AppTextButton(onClick = { Link.connect(p, code); pairFor = null }, enabled = code.length == 6) { Text(stringResource(R.string.nc_pair)) }
            },
            dismissButton = { AppTextButton(onClick = { pairFor = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
