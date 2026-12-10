@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.proxylink.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size
import android.nfc.NfcAdapter
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.proxylink.LinkService
import dev.proxylink.R
import dev.proxylink.core.AuthPurpose
import dev.proxylink.core.Capabilities
import dev.proxylink.core.Feature
import dev.proxylink.core.Link
import dev.proxylink.core.LinkState
import dev.proxylink.core.NfcShare
import dev.proxylink.ui.theme.GlassMode
import dev.proxylink.ui.theme.GlassStore
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.Spoj
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class ShareMode { SHEET, NFC, QR, NEARBY }

private enum class SharePhase { CHOOSE, PROGRESS }

// small preview of a shared image, made here from the shared uri while the permission is valid; nothing is stored
@Composable
private fun UriThumb(uri: Uri) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            if (ctx.contentResolver.getType(uri)?.startsWith("image/") != true) return@withContext null
            runCatching { ctx.contentResolver.loadThumbnail(uri, Size(240, 240), null).asImageBitmap() }.getOrNull()
                ?: runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { s ->
                        BitmapFactory.decodeStream(s, null, BitmapFactory.Options().apply { inSampleSize = 8 })
                    }?.asImageBitmap()
                }.getOrNull()
        }
    }
    bmp?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp).clip(MaterialTheme.shapes.small)) }
}

// "x:" keys: "pc:<id>" a paired pc, "dev:<id>" another device through the connected pc
private fun normalize(k: String?): String? = when {
    k == null || k == "pc" -> null           // the old shortcut id, means the connected pc
    k.startsWith("pc:") || k.startsWith("dev:") -> k
    else -> "dev:$k"                         // ids of other devices from older shortcuts
}

// the sharing step, the same for the android share sheet (ShareActivity) and for the actions of the app (the dashboard tiles and the share
// tab; [inApp]): the content is kept here until the user presses send, the target is chosen (the paired pc, another device through it,
// or a phone nearby for a single image) and the progress is shown. there is one link at a time: another pc is reached by switching the
// connection, never by pretending a second one. "phone nearby" is not a connection of its own: nfc or qr only hands over a one-time ticket
// (see core/NfcShare.kt), the image goes after the other phone accepted
@Composable
fun ShareConfirm(uris: List<Uri>, text: String?, shortcutId: String?, onDone: () -> Unit, inApp: Boolean = false) {
    val ctx = LocalContext.current
    val names = remember(uris) {
        uris.map { u ->
            runCatching {
                ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: u.lastPathSegment ?: "file"
        }
    }
    // only one image can be offered to a phone nearby (that is all the offer carries); other content does not get this target
    val nearbyImage = remember(uris) { uris.size == 1 && ctx.contentResolver.getType(uris[0])?.startsWith("image/") == true }
    var key by remember {
        mutableStateOf(normalize(shortcutId) ?: Link.connectedPcId?.let { "pc:$it" } ?: Link.known.firstOrNull()?.let { "pc:${it.id}" })
    }
    val k = key
    val isNearby = k == "nearby" && nearbyImage
    val isDev = k?.startsWith("dev:") == true
    val id = k?.substringAfter(':')
    val connected = Link.state == LinkState.CONNECTED
    val dev = if (isDev) Link.others.firstOrNull { it.id == id } else null
    val pc = if (!isDev) Link.known.firstOrNull { it.id == id } else null
    val ready = if (isNearby) true else if (isDev) connected && dev != null else connected && Link.connectedPcId == id
    val name = if (isNearby) stringResource(R.string.share_nearby_name) else dev?.name ?: pc?.name ?: stringResource(R.string.share_unavailable_device)
    val hasContent = uris.isNotEmpty() || !text.isNullOrBlank()
    val canSend = if (isNearby) hasContent else ready && hasContent && Capabilities.supports(if (uris.isNotEmpty()) Feature.FILES else Feature.TEXT)
    var phase by remember { mutableStateOf(SharePhase.CHOOSE) }
    var sentAt by remember { mutableLongStateOf(0L) }

    // nfc and the qr scanner open inside this window, over the shared content, so nothing is lost while connecting
    var mode by remember { mutableStateOf(ShareMode.SHEET) }
    val nfcAvailable = remember { NfcAdapter.getDefaultAdapter(ctx) != null }
    BackHandler(enabled = mode != ShareMode.SHEET) { mode = ShareMode.SHEET }

    val guard = rememberAuthGuard()
    var slideReset by remember { mutableStateOf(0) }

    fun send() {
        // a phone nearby: the offer is opened and the nearby screen takes over (nfc or qr hands over the ticket, nothing is sent yet)
        if (isNearby) { NfcShare.beginSend(ctx, uris.first()); mode = ShareMode.NEARBY; return }
        // the files are opened (streams held) inside Link.sendFile before this window closes, the foreground service keeps the process
        // alive while the transfer runs, also after this window is gone
        runCatching { ctx.startForegroundService(android.content.Intent(ctx, LinkService::class.java)) }
        val prev = Link.targetId
        Link.targetId = if (isDev) id else null
        // sendFile is false when the shared file could not be opened; the message says only what really started
        val total = if (uris.isNotEmpty()) uris.size else 1
        // pictures go through the image quality of the settings, other files as they are
        val started = if (uris.isNotEmpty()) uris.count { u ->
            if (ctx.contentResolver.getType(u)?.startsWith("image/") == true) { Link.sendImage(u); true } else Link.sendFile(u)
        } else if (!text.isNullOrBlank()) { Link.sendText(text); 1 } else 0
        Link.targetId = prev
        // in the app the progress is shown right here; in the share sheet the window closes and the transfer runs on in the service
        if (inApp && uris.isNotEmpty() && started > 0) { sentAt = System.currentTimeMillis(); phase = SharePhase.PROGRESS; return }
        Toast.makeText(
            ctx,
            when {
                started == 0 -> ctx.getString(R.string.share_open_failed)
                started < total -> ctx.getString(R.string.share_open_partial, total - started, name)
                else -> ctx.getString(R.string.toast_sent_to, name)
            },
            Toast.LENGTH_LONG,
        ).show()
        onDone()
    }

    if (mode != ShareMode.SHEET) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (mode == ShareMode.NEARBY) NfcSendScreen(onClose = { mode = ShareMode.SHEET; onDone() })
            else if (mode == ShareMode.NFC) NfcScreen(onClose = { mode = ShareMode.SHEET }, onScan = { mode = ShareMode.QR }, receiveOffers = false)
            else ScannerScreen(onResult = { raw -> Link.pairFromQr(raw) }, onClose = { mode = ShareMode.SHEET })
        }
        return
    }

    // the share sheet shows this as a sheet over the app behind it (blurred by the system when it allows that, otherwise only dimmed), the app
    // shows it as a page of its own
    // final spec: no blur of what is behind the sheet; only the scrim of the theme
    val windowBlurred = false
    val sheetShape = if (inApp) RoundedCornerShape(0.dp) else MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))
    // final spec 9: the sheet rises in 220 ms (translateY); the page in the app does not
    var sheetShown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { sheetShown = true }
    val sheetRise by androidx.compose.animation.core.animateFloatAsState(if (sheetShown || inApp) 0f else 1f, Spoj.anim(220, Spoj.Enter), label = "sheetRise")
    Box(
        Modifier.fillMaxSize().background(if (inApp) MaterialTheme.colorScheme.background else Spoj.colors.scrim),
        contentAlignment = if (inApp) Alignment.TopCenter else Alignment.BottomCenter,
    ) {
        Surface(
            shape = sheetShape,
            color = if (inApp) MaterialTheme.colorScheme.background else Spoj.colors.raised,
            modifier = if (inApp) Modifier.fillMaxSize() else Modifier.fillMaxWidth().graphicsLayer { translationY = sheetRise * size.height },
        ) {
            Column(
                (if (inApp) Modifier.verticalScrollCompat() else Modifier.navigationBarsPadding()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (phase == SharePhase.PROGRESS) {
                    // progress of what was just sent, only while it lasts; "done" ends it
                    Text(stringResource(R.string.share_progress_title, name), style = MaterialTheme.typography.titleLarge)
                    val mine = Link.transfers.values.filter { it.outgoing && it.ts >= sentAt - 2000 }.sortedBy { it.ts }
                    Panel {
                        if (mine.isEmpty()) StateNote(stringResource(R.string.share_progress_wait), NoteKind.LOADING)
                        mine.forEach { TransferRow(it) }
                    }
                    AppButton(onClick = onDone) { Text(stringResource(R.string.done)) }
                    return@Column
                }
                Text(stringResource(R.string.share_confirm_title), style = MaterialTheme.typography.titleLarge)

                // what is going to be sent (v3: the preview of every kind of item)
                SharePreview(uris, text)

                // where it is going: the chosen target, its state and the way to change it
                Panel {
                    Text(stringResource(R.string.share_target_line, name), style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            isNearby -> stringResource(R.string.share_nearby_note)
                            ready -> stringResource(R.string.connected)
                            isDev -> stringResource(R.string.share_device_offline)
                            connected -> stringResource(R.string.share_connected_other, Link.pcName)
                            Link.state == LinkState.CONNECTING -> stringResource(R.string.nc_connecting, name)
                            Link.reconnecting == id -> stringResource(R.string.nc_searching)
                            else -> stringResource(R.string.nc_not_connected)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // ways to connect to the chosen pc, the shared content stays in this window
                    if (!isDev && !ready && id != null && pc != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.horizontalScrollCompat(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (connected) {
                                AppOutlinedButton(onClick = { Link.disconnect(); Link.reconnect(id) }) { Text(stringResource(R.string.share_switch)) }
                            } else if (Link.state == LinkState.IDLE && Link.reconnecting != id) {
                                AppOutlinedButton(onClick = { Link.reconnect(id) }) { Text(stringResource(R.string.nc_connect)) }
                            }
                            if (!connected && Link.state == LinkState.IDLE) {
                                if (nfcAvailable) AppOutlinedButton(onClick = { mode = ShareMode.NFC }) { Text(stringResource(R.string.share_nfc)) }
                                AppOutlinedButton(onClick = { mode = ShareMode.QR }) { Text(stringResource(R.string.nc_scan_qr)) }
                            }
                        }
                    }
                    if (Link.known.size > 1 || Link.others.isNotEmpty() || nearbyImage) {
                        Spacer(Modifier.height(8.dp))
                        // the choice of the target: the same selectable chips as the filters of the history, wrapped (nothing hidden behind a sideways
                        // scroll). the logic of the choice is unchanged
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Link.known.forEach { d ->
                                AppFilterChip(selected = key == "pc:${d.id}", onClick = { key = "pc:${d.id}" }, label = d.name)
                            }
                            if (connected) Link.others.forEach { o ->
                                AppFilterChip(selected = key == "dev:${o.id}", onClick = { key = "dev:${o.id}" }, label = o.name)
                            }
                            if (nearbyImage) AppFilterChip(selected = isNearby, onClick = { key = "nearby" }, label = stringResource(R.string.share_nearby_name))
                        }
                    }
                }
                if (k == null) {
                    StateNote(stringResource(R.string.share_no_paired))
                }

                // why the send button is dimmed when the target itself is connected: the pc lacks the feature
                if (ready && hasContent && !canSend) {
                    Text(
                        stringResource(if (uris.isNotEmpty()) R.string.qa_files_unsupported else R.string.share_text_unsupported),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (!isNearby && uris.isNotEmpty()) {
                    // v3: sending files is confirmed by sliding; when the verification is closed the control unlocks again
                    ProxySlideAction(
                        text = stringResource(R.string.share_send),
                        onConfirm = { guard.run(AuthPurpose.SEND, onNotDone = { slideReset++ }) { send() } },
                        enabled = canSend, resetKey = slideReset,
                    )
                    AppOutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
                } else AdaptiveButtons {
                    AppButton(onClick = { guard.run(AuthPurpose.SEND) { send() } }, enabled = canSend) { Text(stringResource(if (isNearby) R.string.share_continue else R.string.share_send)) }
                    AppOutlinedButton(onClick = onDone) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}
