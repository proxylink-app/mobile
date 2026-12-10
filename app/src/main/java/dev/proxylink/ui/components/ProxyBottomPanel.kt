package dev.proxylink.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.ui.theme.ProxyRadius
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.UiStore

// the five states of the bottom panel. a state is told apart by the SHAPE of its icon and by its text, not by the color alone:
// request (arrow out of a box), warning (triangle), failed (circle with a cross), passed (circle with a tick), expired (clock)
enum class PanelKind { REQUEST, WARNING, FAILED, SUCCESS, EXPIRED }

// what the panel shows. onClose is the cross on the left: for an incoming request it is "reject" (closeLabel says so for a screen reader), and the
// system back does the same. the primary action is a button, or a slide when slideToConfirm is set (a risky action)
class PanelContent(
    val kind: PanelKind,
    val title: String,
    val message: String,
    val closeLabel: String,
    val onClose: () -> Unit,
    val details: List<Pair<String, String>> = emptyList(),
    val primaryLabel: String? = null,
    val onPrimary: (() -> Unit)? = null,
    val slideToConfirm: Boolean = false,
    val secondaryLabel: String? = null,
    val onSecondary: (() -> Unit)? = null,
    val keepOpenOnPrimary: Boolean = false,   // the panel stays after the primary action (e.g. a verification may still fail); the owner closes it
    val expiresAtMs: Long = 0L,               // REQUEST: when the request expires (epoch ms); 0 = no countdown
    val note: String? = null,                 // REQUEST: the sentence under the countdown
)

// the panel is always black, so its text colors are fixed (they do not follow the light or the dark theme)
private val PanelText = Color(0xFFF2F5FA)
private val PanelText2 = Color(0xFFB7C2D6)
private val PanelRaised = Color(0xFF151D2E)

private fun kindIcon(k: PanelKind): Int = when (k) {
    PanelKind.REQUEST -> R.drawable.ic_share
    PanelKind.WARNING -> R.drawable.ic_warning
    PanelKind.FAILED -> R.drawable.ic_reject
    PanelKind.SUCCESS -> R.drawable.ic_accept
    PanelKind.EXPIRED -> R.drawable.ic_clock   // temporary icon (no ic_expired in the supplied set)
}

private fun kindColor(k: PanelKind): Color = when (k) {
    PanelKind.REQUEST -> Color(0xFF8FB4FF)
    PanelKind.WARNING -> Color(0xFFF5B342)
    PanelKind.FAILED -> Color(0xFFFF7A7A)
    PanelKind.SUCCESS -> Color(0xFF4ADE80)
    PanelKind.EXPIRED -> Color(0xFFB7C2D6)
}

@Composable
private fun kindLabel(k: PanelKind): String = stringResource(
    when (k) {
        PanelKind.REQUEST -> R.string.panel_kind_request
        PanelKind.WARNING -> R.string.panel_kind_warning
        PanelKind.FAILED -> R.string.panel_kind_failed
        PanelKind.SUCCESS -> R.string.panel_kind_success
        PanelKind.EXPIRED -> R.string.panel_kind_expired
    },
)

// the panel itself (no scrim, no host): black #000000, joined to the left, right and bottom edge and going under the navigation bar (its content keeps
// out of the system bars), square bottom corners, the top corners rounded ~24 dp, a flat top edge, at least ~40 % of the screen high (the content may
// make it taller). header: the cross on the left, the title centered
@Composable
fun ProxyBottomPanel(c: PanelContent, modifier: Modifier = Modifier) {
    val minHeight = (LocalConfiguration.current.screenHeightDp * 0.4f).dp
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(c) { runCatching { closeFocus.requestFocus() } }
    val top = RoundedCornerShape(topStart = ProxyRadius.xxl, topEnd = ProxyRadius.xxl)
    Column(
        modifier.fillMaxWidth().heightIn(min = minHeight).clip(top).background(Color.Black, top)
            .navigationBarsPadding().padding(bottom = ProxyTokens.section),
    ) {
        Box(Modifier.fillMaxWidth().height(ProxyTokens.headerHeight)) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = ProxyTokens.gap).size(48.dp).clip(CircleShape)
                    .focusRequester(closeFocus)
                    .clickable(role = Role.Button, onClick = c.onClose)
                    .semantics { contentDescription = c.closeLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = null, tint = PanelText, modifier = Modifier.size(ProxyTokens.iconSize))
            }
            Text(
                c.title, color = PanelText, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 64.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite },
            )
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ProxyTokens.screenMargin),
            verticalArrangement = Arrangement.spacedBy(ProxyTokens.section),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(PanelRaised, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(kindIcon(c.kind)), contentDescription = null, tint = kindColor(c.kind), modifier = Modifier.size(ProxyTokens.iconSize))
                }
                Text(kindLabel(c.kind), color = kindColor(c.kind), style = MaterialTheme.typography.titleMedium)
            }
            Text(c.message, color = PanelText, style = MaterialTheme.typography.bodyLarge)
            c.details.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
                    Text(label, color = PanelText2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.4f))
                    Text(value, color = PanelText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
                }
            }
            Spacer(Modifier.height(ProxyTokens.gap))
            val primary = c.primaryLabel
            val onPrimary = c.onPrimary
            if (primary != null && onPrimary != null) {
                if (c.slideToConfirm) ProxySlideAction(primary, onPrimary)
                else ProxyActionButton(proxyIcon(R.drawable.ic_accept), primary, onPrimary, Modifier, ProxyActionVariant.WIDE)
            }
            val secondary = c.secondaryLabel
            val onSecondary = c.onSecondary
            if (secondary != null && onSecondary != null) {
                ProxyActionButton(proxyIcon(R.drawable.ic_reject), secondary, onSecondary, Modifier, ProxyActionVariant.WIDE)
            }
        }
    }
}

// one panel at a time, shown by anything in the app: ProxyPanel.show(...). ProxyPanelHost (at the root of the app) draws it
object ProxyPanel {
    var current by mutableStateOf<PanelContent?>(null)
        private set

    fun show(c: PanelContent) { current = c }
    fun dismiss() { current = null }
}

// the host: no scrim (what is under the panel stays visible), the panel rises from the bottom in 220 ms (only a fade when motion is off), the screen
// stays on while it is open, the system back is the cross (reject), the focus goes to the cross
@Composable
fun ProxyPanelHost(modifier: Modifier = Modifier) {
    val c = ProxyPanel.current
    if (c != null) {
        BackHandler { c.onClose(); ProxyPanel.dismiss() }
        // only an incoming request holds the screen on, and at most 70 s (the request itself lasts 60 s); other panels never do
        if (c.kind == PanelKind.REQUEST) RequestKeepScreenOn()
    }
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = c != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = if (UiStore.animations) slideInVertically(tween<IntOffset>(250, easing = CubicBezierEasing(0.2f, 1.1f, 0.4f, 1f))) { it } else fadeIn(tween(150)),
            exit = ExitTransition.None,
        ) {
            if (c != null) {
                if (c.kind == PanelKind.REQUEST) ProxyRequestPanel(c.withDismiss(), Modifier.widthIn(max = 560.dp).fillMaxWidth())
                else ProxyBottomPanel(c.withDismiss())
            }
        }
    }
}

// the cross and the buttons of a panel shown by the host also close it
private fun PanelContent.withDismiss(): PanelContent = PanelContent(
    kind = kind, title = title, message = message, closeLabel = closeLabel,
    onClose = { onClose(); ProxyPanel.dismiss() },
    details = details, primaryLabel = primaryLabel,
    onPrimary = onPrimary?.let { f -> { f(); if (!keepOpenOnPrimary) ProxyPanel.dismiss() } },
    slideToConfirm = slideToConfirm, secondaryLabel = secondaryLabel,
    onSecondary = onSecondary?.let { f -> { f(); ProxyPanel.dismiss() } },
    keepOpenOnPrimary = keepOpenOnPrimary, expiresAtMs = expiresAtMs, note = note,
)

// FLAG_KEEP_SCREEN_ON of the window while a request is shown, taken off after 70 s at the latest and when the request is gone. never kept for good
private const val KEEP_SCREEN_MAX_MS = 70_000L

private tailrec fun Context.findWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findWindow()
    else -> null
}

@Composable
private fun RequestKeepScreenOn() {
    val window = LocalView.current.context.findWindow()
    DisposableEffect(window) {
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(window) {
        delay(KEEP_SCREEN_MAX_MS)
        window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

// the incoming request (v3.0.0): joined to the bottom edge, the top corners 28 dp, the bottom corners flat, the surface of a popover with a 0.5 dp edge.
// from the top: the handle, the title, who sends what, the countdown (the color of waiting), the note, two buttons side by side (decline, accept).
// no cross and no third button; the system back declines
@Composable
fun ProxyRequestPanel(c: PanelContent, modifier: Modifier = Modifier) {
    val s = Spoj.colors
    val top = RoundedCornerShape(topStart = ProxyRadius.xxl, topEnd = ProxyRadius.xxl)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(c.expiresAtMs) { while (c.expiresAtMs > 0) { now = System.currentTimeMillis(); delay(500) } }
    val left = ((c.expiresAtMs - now + 999) / 1000).coerceAtLeast(0)
    Column(
        modifier.clip(top).background(s.raised, top).border(0.5.dp, s.outline, top)
            .navigationBarsPadding().padding(start = ProxyTokens.screenMargin, end = ProxyTokens.screenMargin, bottom = ProxyTokens.section),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(top = 12.dp, bottom = 12.dp).size(width = 36.dp, height = 4.dp).background(s.outlineStrong, CircleShape))
        Text(c.title, color = s.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite })
        Spacer(Modifier.height(ProxyTokens.gap))
        Text(c.message, color = s.text2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (c.expiresAtMs > 0) {
            Spacer(Modifier.height(ProxyTokens.gap))
            Text(stringResource(R.string.req_expires, left.toInt()), color = s.warning, style = MaterialTheme.typography.bodyMedium)
        }
        c.note?.let {
            Spacer(Modifier.height(ProxyTokens.gap))
            Text(it, color = s.text2, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(ProxyTokens.section))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
            c.onSecondary?.let { f -> ProxyPillButton(c.secondaryLabel ?: c.closeLabel, primary = false, modifier = Modifier.weight(1f), onClick = f) }
            c.onPrimary?.let { f -> ProxyPillButton(c.primaryLabel ?: "", primary = true, modifier = Modifier.weight(1f), onClick = f) }
        }
    }
}
