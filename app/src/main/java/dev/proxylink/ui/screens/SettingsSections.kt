package dev.proxylink.ui.screens

import android.Manifest
import android.app.NotificationManager
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.res.stringResource
import dev.proxylink.ActionsWidget
import dev.proxylink.ClipWidget
import dev.proxylink.LinkService
import dev.proxylink.LinkTile
import dev.proxylink.StatusWidget
import dev.proxylink.R
import dev.proxylink.core.AuthAvailability
import dev.proxylink.core.AuthPurpose
import dev.proxylink.core.Biometrics
import dev.proxylink.core.Capabilities
import dev.proxylink.core.DeviceKind
import dev.proxylink.core.SecChecks
import dev.proxylink.core.SecResult
import dev.proxylink.core.SecurityTest
import dev.proxylink.core.Compat
import dev.proxylink.core.Feature
import dev.proxylink.core.ImageOptimizer
import kotlinx.coroutines.delay
import dev.proxylink.core.History
import dev.proxylink.core.Hotspot
import dev.proxylink.core.LauncherIcon
import dev.proxylink.core.KnownDevice
import dev.proxylink.core.Link
import dev.proxylink.core.LinkState
import dev.proxylink.ui.components.*
import dev.proxylink.core.AppIdentity
import dev.proxylink.core.IdentityState
import dev.proxylink.ui.theme.AppFont
import dev.proxylink.ui.theme.FontStore
import dev.proxylink.ui.theme.LegacyLook
import dev.proxylink.ui.theme.MonoStyle
import dev.proxylink.ui.theme.monoStyle
import dev.proxylink.ui.theme.UiStore
import dev.proxylink.ui.theme.Palette
import dev.proxylink.ui.theme.PaletteStore
import dev.proxylink.ui.theme.ShapeStore
import dev.proxylink.ui.theme.ShapeStyle
import dev.proxylink.ui.theme.Palettes
import dev.proxylink.ui.theme.pair

// six sections, one page each: appearance and dashboard (with imported themes), connection and pairing (devices, connection, transfers,
// clipboard), language, security, notifications, about
@Composable
fun SettingsSection(section: String, onBack: () -> Unit, onScan: () -> Unit, onOpen: (String) -> Unit) {
    // v3.0.0: four pages (features, appearance, security, about). "connection" (devices, name, hotspot network) is reached from the security page and
    // from the hotspot card of the dashboard, "phones" from the one-time code tile; neither is listed in the settings
    when (section) {
        "appearance" -> AppearanceSection(onBack)
        "connection" -> ConnectionPairingSection(onBack, onScan)
        "privacy" -> PrivacySection(onBack, onOpen)
        "features" -> FeaturesSection(onBack)
        "phones" -> PhonesSection(onBack, onScan)
        else -> AboutSection(onBack)
    }
}

// one page for everything about the other devices: who is paired, how to connect, what is received, the clipboard
@Composable
private fun ConnectionPairingSection(onBack: () -> Unit, onScan: () -> Unit) {
    SubScreen(stringResource(R.string.title_connection), onBack) {
        DevicesBlock(onScan)
        ConnectionBlock()
    }
}

@Composable
private fun DevicesBlock(onScan: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var forgetting by remember { mutableStateOf<KnownDevice?>(null) }
    var forgetReset by remember { mutableStateOf(0) }
    var switching by remember { mutableStateOf<KnownDevice?>(null) }
    val ctx = LocalContext.current
    val guard = rememberAuthGuard()

    Column(verticalArrangement = Arrangement.spacedBy(UiStore.density.gap.dp)) {
        SectionTitle(stringResource(R.string.title_devices))
        if (Link.known.isEmpty()) {
            StateNote(stringResource(R.string.no_paired_devices))
        }
        Link.known.forEach { d ->
            val expanded = open == d.id
            Panel {
                val active = Link.connectedPcId == d.id
                Row(
                    Modifier.fillMaxWidth().spojClickable(role = Role.Button) { open = if (expanded) null else d.id },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // a paired device is the pc it was paired with
                    DeviceIcon(DeviceKind.PC, modifier = Modifier.padding(end = 12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (active) stringResource(R.string.connected_now) else stringResource(
                                R.string.last_connected,
                                DateUtils.formatDateTime(
                                    ctx, d.lastConnected, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL,
                                ),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (active) dev.proxylink.ui.theme.Spoj.colors.accentText else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AnimatedVisibility(visible = expanded) {
                    Column(Modifier.padding(top = 12.dp)) {
                        if (Link.lastAttempt > 0 && Link.lastAttemptId == d.id) {
                            Text(
                                stringResource(R.string.last_attempt, DateUtils.formatDateTime(ctx, Link.lastAttempt, DateUtils.FORMAT_SHOW_TIME)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Link.lastError?.let { StateNote(linkErrorText(it), NoteKind.ERROR) }
                        }
                        SwitchRow(stringResource(R.string.preferred_device), Link.preferred == d.id) {
                            Link.setPreferredDevice(if (it) d.id else null)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (Link.state != LinkState.CONNECTED) {
                                AppButton(onClick = { Link.reconnect(d.id) }) { Text(stringResource(if (Link.lastError != null) R.string.try_again else R.string.reconnect)) }
                            } else if (Link.connectedPcId != d.id) {
                                // there is one active connection: moving to another device is asked for, never done by itself
                                AppButton(onClick = { switching = d }) { Text(stringResource(R.string.switch_to_device)) }
                            }
                            AppOutlinedButton(onClick = { forgetting = d }) { Text(stringResource(R.string.forget)) }
                        }
                    }
                }
            }
        }
        AppOutlinedButton(onClick = onScan, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.pair_new_device)) }
    }

    switching?.let { d ->
        AppDialog(
            onDismissRequest = { switching = null },
            title = { Text(stringResource(R.string.switch_title, d.name)) },
            text = { Text(stringResource(R.string.switch_text, Link.pcName, d.name)) },
            confirmButton = {
                AppTextButton(onClick = { Link.disconnect(); Link.reconnect(d.id); switching = null }) { Text(stringResource(R.string.switch_confirm)) }
            },
            dismissButton = { AppTextButton(onClick = { switching = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    forgetting?.let { d ->
        AppDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.forget_device_title, d.name)) },
            text = {
                Column {
                    Text(stringResource(R.string.forget_device_text))
                    // v3: unpairing is confirmed by sliding; it is a change of security, so it is verified first when the user switched that on
                    ProxySlideAction(
                        text = stringResource(R.string.forget),
                        onConfirm = { guard.run(AuthPurpose.SECURITY_CHANGE, onNotDone = { forgetReset++ }) { Link.forget(d.id); forgetting = null; open = null } },
                        modifier = Modifier.padding(top = 16.dp), resetKey = forgetReset,
                    )
                }
            },
            confirmButton = {},
            dismissButton = { AppTextButton(onClick = { forgetting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ConnectionBlock() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Link.prefs.name) }
    var autoConnect by remember { mutableStateOf(Link.prefs.autoConnect) }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) Hotspot.start(ctx) else Hotspot.fail("permission denied")
    }

    Column(verticalArrangement = Arrangement.spacedBy(UiStore.density.gap.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; Link.prefs.name = it },
            label = { Text(stringResource(R.string.device_name)) },
            singleLine = true,
            colors = appFieldColors(), shape = dev.proxylink.ui.theme.SpojShapes.md,
            modifier = Modifier.fillMaxWidth().glassField(),
        )
        Panel {
            SwitchRow(
                stringResource(R.string.connect_automatically),
                autoConnect,
            ) { autoConnect = it; Link.prefs.autoConnect = it }
        }
        Panel {
            Text(stringResource(R.string.no_shared_wifi), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.hotspot_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            if (Hotspot.ssid == null) {
                AppButton(onClick = {
                    perms.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES))
                }) { Text(stringResource(R.string.start_hotspot)) }
            } else {
                Text(stringResource(R.string.network), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Hotspot.ssid ?: "", style = monoStyle())
                Text(stringResource(R.string.password), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Text(Hotspot.pass ?: "", style = monoStyle())
                Spacer(Modifier.height(8.dp))
                AppOutlinedButton(onClick = { Hotspot.stop() }) { Text(stringResource(R.string.stop_hotspot)) }
            }
            Hotspot.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

// one choice out of a few numbers, as a segmented control with named values (the last one is "no limit" / "keep")
@Composable
private fun LimitSlider(label: String, options: List<Pair<Int, String>>, value: Int, onSelect: (Int) -> Unit) {
    val i = options.indexOfFirst { it.first == value }.let { if (it < 0) options.lastIndex else it }
    SegmentedChoice(label, options.map { it.second }, i) { onSelect(options[it].first) }
}

// transfers block of the connection page: receiving, image quality, received files and the clipboard (it is a transfer too)
@Composable
private fun TransfersBlock() {
    var accept by remember { mutableStateOf(Link.prefs.autoAccept) }
    var quality by remember { mutableStateOf(Link.prefs.imageQuality) }
    var acceptMax by remember { mutableIntStateOf(Link.prefs.autoAcceptMaxMb) }
    var openRecv by remember { mutableStateOf(Link.prefs.openAfterReceive) }
    var clearing by remember { mutableStateOf(false) }
    val guard = rememberAuthGuard()
    Column(verticalArrangement = Arrangement.spacedBy(UiStore.density.gap.dp)) {
        Panel {
            SwitchRow(stringResource(R.string.accept_automatically), accept) { on ->
                // switching it on lowers a protection, so it is verified; switching it off is always allowed
                if (on) guard.run(AuthPurpose.SECURITY_CHANGE) { accept = true; Link.prefs.autoAccept = true } else { accept = false; Link.prefs.autoAccept = false }
            }
            if (accept) {
                LimitSlider(
                    stringResource(R.string.accept_max),
                    listOf(10 to stringResource(R.string.mb_value, 10), 100 to stringResource(R.string.mb_value, 100),
                        1000 to stringResource(R.string.mb_value, 1000), 0 to stringResource(R.string.limit_none)),
                    acceptMax,
                ) { v -> guard.run(AuthPurpose.SECURITY_CHANGE) { acceptMax = v; Link.prefs.autoAcceptMaxMb = v } }
            }
        }
        Panel {
            // economy - high - original: the step to the right keeps more of the picture
            val steps = listOf(
                Triple(ImageOptimizer.Quality.ECONOMY, R.string.image_economy, R.string.image_economy_desc),
                Triple(ImageOptimizer.Quality.HIGH, R.string.image_high, R.string.image_high_desc),
                Triple(ImageOptimizer.Quality.ORIGINAL, R.string.image_original, R.string.image_original_desc),
            )
            val i = steps.indexOfFirst { it.first.key == quality }.let { if (it < 0) steps.lastIndex else it }
            SegmentedChoice(
                stringResource(R.string.image_quality), steps.map { stringResource(it.second) }, i,
            ) { quality = steps[it].first.key; Link.prefs.imageQuality = quality }
        }
        Panel {
            Text(stringResource(R.string.received_files), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.saved_in),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.name_conflict_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            SwitchRow(stringResource(R.string.open_after_receive), openRecv) {
                openRecv = it; Link.prefs.openAfterReceive = it
            }
        }
        AppOutlinedButton(onClick = { clearing = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.clear_history)) }

        SectionTitle(stringResource(R.string.title_clipboard))
        ClipboardBlock()
    }

    if (clearing) {
        AppDialog(
            onDismissRequest = { clearing = false },
            title = { Text(stringResource(R.string.clear_history_title)) },
            text = { Text(stringResource(R.string.clear_history_text)) },
            confirmButton = { AppTextButton(onClick = { History.clear(); clearing = false }) { Text(stringResource(R.string.clear)) } },
            dismissButton = { AppTextButton(onClick = { clearing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// the clipboard part of the transfers page. off = only the switch and the deletion of saved items stay, the rest has no effect
@Composable
private fun ClipboardBlock() {
    val ctx = LocalContext.current
    var history by remember { mutableStateOf(Link.prefs.clipHistory) }
    var enabled by remember { mutableStateOf(Link.clipEnabled) }
    var maxItems by remember { mutableIntStateOf(Link.prefs.clipHistoryMax) }
    var keepDays by remember { mutableIntStateOf(Link.prefs.clipHistoryDays) }
    // the pause can run out while the screen is open, so the status is re-read now and then
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val paused = Link.clipPausedUntil > now
    fun time(t: Long) = if (t > 0) DateUtils.formatDateTime(ctx, t, DateUtils.FORMAT_SHOW_TIME) else null

    Panel {
        SwitchRow(stringResource(R.string.clip_enabled), enabled) { enabled = it; Link.changeClipEnabled(it) }
    }
    if (enabled) {
        Panel {
            SwitchRow(stringResource(R.string.clip_send), Link.clipSend) { Link.changeClipSend(it) }
            SwitchRow(stringResource(R.string.clip_receive), Link.clipReceive) { Link.changeClipReceive(it) }
        }
        Panel {
            Text(stringResource(R.string.clip_pause), style = MaterialTheme.typography.titleMedium)
            if (paused) {
                Text(
                    if (Link.clipPausedUntil == Long.MAX_VALUE) stringResource(R.string.clip_paused_manual)
                    else stringResource(R.string.clip_paused_until, time(Link.clipPausedUntil) ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                AppButton(onClick = { Link.resumeClip() }) { Text(stringResource(R.string.clip_resume)) }
            } else {
                Spacer(Modifier.height(8.dp))
                AdaptiveButtons {
                    AppOutlinedButton(onClick = { Link.pauseClip(15 * 60_000L) }) { Text(stringResource(R.string.clip_pause_15)) }
                    AppOutlinedButton(onClick = { Link.pauseClip(60 * 60_000L) }) { Text(stringResource(R.string.clip_pause_1h)) }
                    AppOutlinedButton(onClick = { Link.pauseClip(null) }) { Text(stringResource(R.string.clip_pause_manual)) }
                }
            }
        }
        Panel {
            Text(stringResource(R.string.clip_status), style = MaterialTheme.typography.titleMedium)
            // why nothing is synced is told apart: no connection, guest, pause, both directions off
            val reason = when {
                Link.state != LinkState.CONNECTED -> stringResource(R.string.clip_status_not_connected)
                Link.guest -> stringResource(R.string.clip_status_guest)
                !Capabilities.supports(Feature.CLIPBOARD) -> stringResource(R.string.clip_status_peer)
                paused -> stringResource(R.string.clip_status_paused)
                !Link.clipSend && !Link.clipReceive -> stringResource(R.string.clip_status_off)
                else -> stringResource(R.string.clip_status_active)
            }
            Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.clip_last_sent, time(Link.clipLastSent) ?: stringResource(R.string.clip_never)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.clip_last_received, time(Link.clipLastReceived) ?: stringResource(R.string.clip_never)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Text(stringResource(R.string.clip_status_disabled), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Panel {
        if (enabled) {
            SwitchRow(stringResource(R.string.clip_history), history) {
                history = it; Link.prefs.clipHistory = it
            }
            if (history) {
                LimitSlider(
                    stringResource(R.string.clip_history_max),
                    listOf(20 to "20", 50 to "50", 100 to "100", 0 to stringResource(R.string.limit_none)),
                    maxItems,
                ) { maxItems = it; Link.prefs.clipHistoryMax = it; History.enforceClipLimits() }
                LimitSlider(
                    stringResource(R.string.clip_history_days),
                    listOf(
                        1 to stringResource(R.string.keep_1d), 7 to stringResource(R.string.keep_7d),
                        30 to stringResource(R.string.keep_30d), 0 to stringResource(R.string.keep_forever),
                    ),
                    keepDays,
                ) { keepDays = it; Link.prefs.clipHistoryDays = it; History.enforceClipLimits() }
                Text(
                    stringResource(R.string.clip_history_limits_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        AppOutlinedButton(onClick = { History.clearClips() }) { Text(stringResource(R.string.clip_history_clear)) }
    }
    if (enabled) Text(
        stringResource(R.string.clipboard_limit) + " " + stringResource(R.string.clip_sensitive_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// these states can change in the system settings, so they are read again when the app resumes
@Composable
private fun rememberSystemTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    return tick
}

@Composable
private fun NotificationsSection(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var boot by remember { mutableStateOf(Link.prefs.startOnBoot) }
    var haptics by remember { mutableStateOf(Link.prefs.haptics) }
    var hideContent by remember { mutableStateOf(Link.prefs.notifHideContent) }
    var tick by remember { mutableIntStateOf(0) }
    val guard = rememberAuthGuard()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val exempt = tick >= 0 && ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    val notificationsOn = tick >= 0 && ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    val batt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }

    SubScreen(stringResource(R.string.title_notifications), onBack) {
        Panel {
            SwitchRow(stringResource(R.string.notif_hide), hideContent) { hide ->
                // showing the content on the lock screen lowers a protection, so it is verified; hiding it again is always allowed
                if (!hide) guard.run(AuthPurpose.SECURITY_CHANGE) { hideContent = false; Link.prefs.notifHideContent = false } else { hideContent = true; Link.prefs.notifHideContent = true }
            }
            SwitchRow(stringResource(R.string.haptic_feedback), haptics) { haptics = it; Link.prefs.haptics = it }
        }
        Panel {
            Text(stringResource(R.string.notifications), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(if (notificationsOn) R.string.state_on else R.string.off_in_system),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            AppOutlinedButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            }) { Text(stringResource(R.string.notification_settings)) }
        }
        Panel {
            SwitchRow(stringResource(R.string.start_after_reboot), boot) { boot = it; Link.prefs.startOnBoot = it }
            Text(stringResource(R.string.background), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Text(
                stringResource(if (exempt) R.string.battery_opt_off else R.string.battery_opt_on),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!exempt) {
                    AppButton(onClick = {
                        batt.launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                    }) { Text(stringResource(R.string.allow)) }
                }
                AppOutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }) { Text(stringResource(R.string.app_settings)) }
            }
        }
        SectionTitle(stringResource(R.string.widgets_title))
        WidgetsPanel()
    }
}

// widgets and the quick settings tile. the buttons only ask the system to add them: the system shows its own dialog and the launcher
// decides, so the app writes no "added" unless the system reports it (the tile reports a result, a widget request does not)
@Composable
private fun WidgetsPanel() {
    val ctx = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(ctx) }
    val canPin = remember { manager.isRequestPinAppWidgetSupported }
    var tileResult by remember { mutableStateOf<Int?>(null) }
    Panel {
        Text(stringResource(R.string.widgets_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!canPin) StateNote(stringResource(R.string.widgets_pin_unsupported))
        // the clipboard widget is hidden while the clipboard feature is off; it comes back with the switch in transfers
        listOf(
            ActionsWidget::class.java to R.string.widget_actions_label,
            StatusWidget::class.java to R.string.widget_status_label,
            ClipWidget::class.java to R.string.widget_clip_label,
        ).filter { it.first != ClipWidget::class.java || Link.clipEnabled }.forEach { (cls, label) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                AppOutlinedButton(enabled = canPin, onClick = { runCatching { manager.requestPinAppWidget(ComponentName(ctx, cls), null, null) } }) {
                    Text(stringResource(R.string.widgets_add))
                }
            }
        }
    }
    Panel {
        Text(stringResource(R.string.tile_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.tile_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        AppOutlinedButton(onClick = {
            val r = runCatching {
                ctx.getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(ctx, LinkTile::class.java), ctx.getString(R.string.app_name),
                    android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_tile), ctx.mainExecutor,
                ) { result -> tileResult = result }
            }
            if (r.isFailure) tileResult = -1
        }) { Text(stringResource(R.string.tile_add)) }
        tileResult?.let { r ->
            StateNote(
                stringResource(
                    when (r) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.tile_added
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.tile_already
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> R.string.tile_not_added
                        else -> R.string.tile_failed
                    },
                ),
                if (r == -1) NoteKind.ERROR else NoteKind.EMPTY,
            )
        }
    }
}

@Composable
private fun PrivacySection(onBack: () -> Unit, onOpen: (String) -> Unit) {
    var forgetAll by remember { mutableStateOf(false) }
    var forgetAllReset by remember { mutableStateOf(0) }
    val guard = rememberAuthGuard()

    // v3.0.0: the biometric checks, the fingerprint of this device, the SHA-256 check of a file. the paired devices (with the device name and the
    // network of the hotspot) are one row away, so they can still be forgotten
    SubScreen(stringResource(R.string.title_privacy), onBack) {
        AuthPanel(guard)
        AppSignaturePanel()
        SectionTitle(stringResource(R.string.title_hash))
        HashTool()
        CategoryCard(R.drawable.ic_link, stringResource(R.string.set_devices_title), stringResource(R.string.set_devices_sub)) { onOpen("connection") }
        if (Link.known.isNotEmpty()) {
            AppOutlinedButton(onClick = { forgetAll = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.forget_all)) }
        }
    }

    if (forgetAll) {
        AppDialog(
            onDismissRequest = { forgetAll = false },
            title = { Text(stringResource(R.string.forget_all_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.forget_all_text))
                    ProxySlideAction(
                        text = stringResource(R.string.forget),
                        onConfirm = { guard.run(AuthPurpose.SECURITY_CHANGE, onNotDone = { forgetAllReset++ }) { Link.known.toList().forEach { Link.forget(it.id) }; forgetAll = false } },
                        modifier = Modifier.padding(top = 16.dp), resetKey = forgetAllReset,
                    )
                }
            },
            confirmButton = {},
            dismissButton = { AppTextButton(onClick = { forgetAll = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// a simple test of the live connection (core/SecurityTest.kt). offered only while a paired device is connected, run only by this button.
// it checks that the pc answers and that the connection is the verified one; it is not a security audit and says so. the everyday
// protection of the connection (pinned certificate, pairing secret) works without this button
@Composable
private fun SecurityTestPanel() {
    val ctx = LocalContext.current
    val r = SecurityTest.result
    val live = Link.state == LinkState.CONNECTED && !Link.guest
    if (!live && !SecurityTest.running) return
    Panel {
        Text(stringResource(R.string.sec_test_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.sec_test_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        when {
            SecurityTest.running -> StateNote(stringResource(R.string.sec_test_running), NoteKind.LOADING)
            r != null -> {
                val problem = r == SecResult.NOT_VERIFIED || r == SecResult.COULD_NOT_VERIFY
                StateNote(
                    stringResource(
                        when (r) {
                            SecResult.SECURE -> R.string.sec_res_secure
                            SecResult.NOT_VERIFIED -> R.string.sec_res_not_verified
                            SecResult.COULD_NOT_VERIFY -> R.string.sec_res_could_not
                            SecResult.NEEDS_PC_UPDATE -> R.string.sec_res_needs_pc
                            SecResult.RATE_LIMITED -> R.string.sec_res_rate
                            SecResult.NOT_CONNECTED -> R.string.sec_res_not_connected
                            SecResult.CANCELLED -> R.string.sec_res_cancelled
                        },
                    ),
                    if (problem) NoteKind.ERROR else NoteKind.EMPTY,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (SecurityTest.running) AppOutlinedButton(onClick = { SecurityTest.cancel() }) { Text(stringResource(R.string.cancel)) }
        else AppButton(onClick = { SecurityTest.manual(ctx) }) { Text(stringResource(R.string.sec_test_button)) }
    }
}

// verification before sensitive actions (BiometricPrompt, see core/Biometrics.kt) and what the system can offer on this phone
@Composable
private fun AuthPanel(guard: AuthGuard) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }   // the user may come back from setting up a screen lock
    val availability = remember(tick) { Biometrics.availability(ctx) }
    var send by remember { mutableStateOf(Link.prefs.authSend) }
    var recv by remember { mutableStateOf(Link.prefs.authReceiveUnknown) }
    var sec by remember { mutableStateOf(Link.prefs.authSecurity) }

    // turning a verification on needs something to verify with; turning one off must stay possible even with no lock set on the phone,
    // otherwise the switches could not be reached any more. every change is itself verified while "change of security" is on
    fun change(on: Boolean, apply: (Boolean) -> Unit) {
        if (on && availability != AuthAvailability.AVAILABLE) Biometrics.unavailableFor = AuthPurpose.SECURITY_CHANGE
        else guard.run(AuthPurpose.SECURITY_CHANGE, escapeIfUnavailable = !on) { apply(on) }
    }

    Panel {
        Text(stringResource(R.string.auth_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.auth_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when (availability) {
            AuthAvailability.AVAILABLE -> StateNote(stringResource(R.string.auth_available))
            AuthAvailability.NOT_ENROLLED -> {
                StateNote(stringResource(R.string.auth_unavailable_none), NoteKind.ERROR)
                AppOutlinedButton(onClick = {
                    val enroll = Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, Biometrics.ALLOWED)
                    runCatching { ctx.startActivity(enroll) }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } }
                }) { Text(stringResource(R.string.auth_open_settings)) }
            }
            AuthAvailability.UNAVAILABLE -> StateNote(stringResource(R.string.auth_unavailable_other), NoteKind.ERROR)
        }
        SwitchRow(stringResource(R.string.auth_opt_send), send) { on -> change(on) { send = it; Link.prefs.authSend = it } }
        SwitchRow(stringResource(R.string.auth_opt_recv), recv) { on -> change(on) { recv = it; Link.prefs.authReceiveUnknown = it } }
        SwitchRow(stringResource(R.string.auth_opt_sec), sec) { on -> change(on) { sec = it; Link.prefs.authSecurity = it } }
    }
}

// about: what the project is for, who made it, the version, the licenses, and the diagnostics text for support (on request only)
@Composable
private fun AboutSection(onBack: () -> Unit) {
    val version = dev.proxylink.core.AppVersion.DISPLAY
    // v3.0.0: the version, the license, the text about security and privacy
    SubScreen(stringResource(R.string.title_about), onBack) {
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProxyLogo(size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(stringResource(R.string.dash_app_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.about_version, version), style = monoStyle().copy(fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        VersionPanel(version)
        LicensesPanel()
        Panel {
            listOf(R.string.sec_short_1, R.string.sec_short_2, R.string.sec_short_3, R.string.sec_short_4).forEachIndexed { i, line ->
                Text(
                    stringResource(line), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = if (i == 0) 0.dp else 6.dp),
                )
            }
        }
    }
}

// v3.0.0: the page of the features. automatic acceptance from paired devices (off by default; switching it on lowers a protection, so it is verified),
// its size limit, the clipboard sync, and the reception from devices nearby (off until the person switches it on; the permissions and the
// reason come first, and the service shows its notification while it runs)
@Composable
private fun FeaturesSection(onBack: () -> Unit) {
    var accept by remember { mutableStateOf(Link.prefs.autoAccept) }
    var acceptMax by remember { mutableIntStateOf(Link.prefs.autoAcceptMaxMb) }
    var clip by remember { mutableStateOf(Link.clipEnabled) }
    val guard = rememberAuthGuard()
    val fctx = LocalContext.current
    val enableNearby = {
        if (!dev.proxylink.core.NearbyBle.enabled(fctx)) android.widget.Toast.makeText(fctx, R.string.nearby_err_bt_off, android.widget.Toast.LENGTH_LONG).show()
        else { Link.prefs.nearbyReceive = true; dev.proxylink.NearbyService.start(fctx) }
    }
    val nearbyPerms = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) enableNearby() else android.widget.Toast.makeText(fctx, R.string.nearby_err_perm, android.widget.Toast.LENGTH_LONG).show()
    }
    SubScreen(stringResource(R.string.title_features), onBack) {
        Panel {
            SwitchRow(stringResource(R.string.set_accept_paired), accept) { on ->
                if (on) guard.run(AuthPurpose.SECURITY_CHANGE) { accept = true; Link.prefs.autoAccept = true } else { accept = false; Link.prefs.autoAccept = false }
            }
            if (accept) {
                LimitSlider(
                    stringResource(R.string.set_accept_limit),
                    listOf(10 to stringResource(R.string.mb_value, 10), 100 to stringResource(R.string.mb_value, 100),
                        1000 to stringResource(R.string.mb_value, 1000), 0 to stringResource(R.string.limit_none)),
                    acceptMax,
                ) { v -> guard.run(AuthPurpose.SECURITY_CHANGE) { acceptMax = v; Link.prefs.autoAcceptMaxMb = v } }
            }
        }
        Panel { SwitchRow(stringResource(R.string.set_clip), clip) { clip = it; Link.changeClipEnabled(it) } }
        Panel {
            SwitchRow(stringResource(R.string.nearby_recv_title), dev.proxylink.core.NearbyShare.receiving) { on ->
                if (on) {
                    val need = dev.proxylink.core.NearbyBle.missing(fctx, dev.proxylink.core.NearbyBle.RECEIVE_PERMISSIONS + android.Manifest.permission.POST_NOTIFICATIONS)
                    if (need.isEmpty()) enableNearby() else nearbyPerms.launch(need.toTypedArray())
                } else { Link.prefs.nearbyReceive = false; dev.proxylink.NearbyService.stop(fctx) }
            }
            Text(stringResource(R.string.nearby_recv_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// a sample of every state of the bottom panel with sample data (nothing is sent or received). it is also the way to look at the panel on a device
@Composable
private fun PanelDemoPanel() {
    val ctx = LocalContext.current
    fun sample(kind: PanelKind): PanelContent {
        val details = listOf(
            ctx.getString(R.string.demo_label_name) to "ukazka.jpg",
            ctx.getString(R.string.demo_label_size) to "2,4 MB",
            ctx.getString(R.string.demo_label_from) to ctx.getString(R.string.demo_device),
        )
        val close = ctx.getString(if (kind == PanelKind.REQUEST) R.string.panel_reject else R.string.panel_close)
        return when (kind) {
            PanelKind.REQUEST -> PanelContent(kind, ctx.getString(R.string.demo_request_title), ctx.getString(R.string.demo_request_msg), close, {}, details,
                primaryLabel = ctx.getString(R.string.panel_accept), onPrimary = {}, secondaryLabel = ctx.getString(R.string.panel_reject), onSecondary = {})
            PanelKind.WARNING -> PanelContent(kind, ctx.getString(R.string.demo_warning_title), ctx.getString(R.string.demo_warning_msg), close, {}, details,
                primaryLabel = ctx.getString(R.string.panel_accept_anyway), onPrimary = {}, slideToConfirm = true)
            PanelKind.FAILED -> PanelContent(kind, ctx.getString(R.string.demo_failed_title), ctx.getString(R.string.demo_failed_msg), close, {})
            PanelKind.SUCCESS -> PanelContent(kind, ctx.getString(R.string.demo_success_title), ctx.getString(R.string.demo_success_msg), close, {})
            PanelKind.EXPIRED -> PanelContent(kind, ctx.getString(R.string.demo_expired_title), ctx.getString(R.string.demo_expired_msg), close, {})
        }
    }
    Panel {
        Text(stringResource(R.string.demo_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.demo_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        listOf(
            PanelKind.REQUEST to R.string.panel_kind_request, PanelKind.WARNING to R.string.panel_kind_warning, PanelKind.FAILED to R.string.panel_kind_failed,
            PanelKind.SUCCESS to R.string.panel_kind_success, PanelKind.EXPIRED to R.string.panel_kind_expired,
        ).forEach { (kind, label) ->
            AppOutlinedButton(onClick = { ProxyPanel.show(sample(kind)) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
        }
    }
}

// the notices that have to travel with the app: the font licenses (full texts are in licenses/ in the source) and the open source
// libraries it is built with
@Composable
private fun LicensesPanel() {
    var open by rememberSaveable { mutableStateOf(false) }
    Panel {
        Text(stringResource(R.string.licenses_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.set_license_project), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth().spojClickable(role = Role.Button) { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.set_license_third), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(stringResource(if (open) R.string.hide else R.string.show), style = MaterialTheme.typography.bodyMedium, color = dev.proxylink.ui.theme.Spoj.colors.accentText)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.licenses_fonts), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.licenses_libs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// the diagnostics text exists only on request: a button opens a preview, the copy button is inside it
@Composable
private fun DiagnosticsButton(version: String) {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    // no names, ids, addresses, passwords, tokens or clipboard content
    val summary = listOf(
        "proxylink $version",
        "android ${android.os.Build.VERSION.RELEASE} (sdk ${android.os.Build.VERSION.SDK_INT})",
        "device: ${DeviceKind.local(ctx).key}",
        "link state: ${Link.state}",
        "protocol: app ${Capabilities.MOBILE_PROTOCOL}, peer ${Capabilities.protocol}, peer app ${Capabilities.peerApp ?: "not announced"}",
        "compatibility: ${Capabilities.compat}",
        "peer features: ${Feature.entries.filter { Capabilities.supports(it) }.joinToString { it.key }.ifEmpty { "none" }}",
        "last connect error: ${Link.lastError ?: "none"}",
        "failed attempts in a row: ${Link.retries}",
        "background service running: ${LinkService.running}",
        "disconnected by the user: ${Link.prefs.userDisconnected}, auto connect: ${Link.prefs.autoConnect}",
        "paired devices: ${Link.known.size}",
        "clipboard feature: ${Link.clipEnabled}, send: ${Link.clipSend}, receive: ${Link.clipReceive}",
        "auto accept: ${Link.prefs.autoAccept}",
        "app signature check: ${AppIdentity.state(ctx)}",
    ).joinToString("\n")
    AppOutlinedButton(onClick = { show = true; copied = false }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.diag_button)) }
    if (show) {
        AppDialog(
            onDismissRequest = { show = false },
            title = { Text(stringResource(R.string.diag_button)) },
            text = {
                Column(Modifier.verticalScrollCompat(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summary, style = MonoStyle)
                    Text(stringResource(R.string.diag_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                AppTextButton(onClick = {
                    val clip = android.content.ClipData.newPlainText("proxylink diagnostics", summary)
                    // marked sensitive so android 13 does not show a preview of it
                    clip.description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) }
                    ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
                    copied = true
                }) { Text(stringResource(if (copied) R.string.copied else R.string.copy_summary)) }
            },
            dismissButton = { AppTextButton(onClick = { show = false }) { Text(stringResource(R.string.close)) } },
        )
    }
}

// signature of this installed app: the real state of the local check, the fingerprint it found and what the check cannot do.
// it is not the fingerprint of a file, and not the identity of the other device
@Composable
private fun AppSignaturePanel() {
    val ctx = LocalContext.current
    val st = remember { AppIdentity.state(ctx) }
    val fps = remember { AppIdentity.signerFingerprints(ctx) }
    var copied by remember { mutableStateOf(false) }
    Panel {
        Text(stringResource(R.string.id_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(
                when (st) {
                    IdentityState.DEBUG -> R.string.id_debug
                    IdentityState.NOT_CONFIGURED -> R.string.id_not_configured
                    IdentityState.UNKNOWN -> R.string.id_unknown
                    IdentityState.MATCH -> R.string.id_match
                    IdentityState.MISMATCH -> R.string.id_mismatch
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = if (st == IdentityState.MISMATCH) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        fps.forEach { Text(it, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (fps.isNotEmpty()) {
            AppTextButton(onClick = {
                ctx.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("sha-256", fps.joinToString("\n")))
                copied = true
            }) { Text(stringResource(if (copied) R.string.copied else R.string.hash_copy)) }
        }
        Text(stringResource(R.string.id_limits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// the connection error is kept as a plain code in Link (diagnostics show it as it is); the screen translates it.
// the certificate case is an identity mismatch: the connection is refused and nothing is sent, it is never skipped by a dialog
@Composable
fun linkErrorText(e: String): String = stringResource(
    when (e) {
        "certificate does not match the paired device" -> R.string.err_cert
        "timeout" -> R.string.err_timeout
        "device not reachable" -> R.string.err_unreachable
        else -> R.string.err_lost
    },
)

// the versions of this app and of the connected computer app, and a plain line only when they do not fit together. protocol numbers and
// feature names are not shown; a blocked function says why where it is blocked
@Composable
private fun VersionPanel(version: String) {
    val connected = Link.state == LinkState.CONNECTED
    Panel {
        Row {
            Text(stringResource(R.string.ver_mobile), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(version, style = MaterialTheme.typography.bodyMedium)
        }
        if (connected) Row(Modifier.padding(top = 4.dp)) {
            Text(stringResource(R.string.ver_pc), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(Capabilities.peerApp ?: stringResource(R.string.ver_app_not_announced), style = MaterialTheme.typography.bodyMedium)
        }
        compatNote(Capabilities.compat)?.takeIf { connected }?.let { StateNote(stringResource(it), NoteKind.ERROR) }
    }
}
