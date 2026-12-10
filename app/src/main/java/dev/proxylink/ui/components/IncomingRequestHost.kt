package dev.proxylink.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import dev.proxylink.R
import dev.proxylink.core.Link
import dev.proxylink.core.ShareReq

// the first waiting request as the bottom panel (state "request"). used by the app (MainActivity) and by the full-screen request (RequestActivity).
// [acceptUnknown] takes over the acceptance of a sender that is not the paired pc (the check from settings > privacy comes first). the panel is closed
// when the request is gone: accepted, declined, expired or withdrawn by the sender
@Composable
fun IncomingRequestHost(acceptUnknown: (ShareReq) -> Unit) {
    val r = Link.requests.firstOrNull() ?: return
    val device = r.from.ifBlank { Link.pcName }
    val title = stringResource(if (r.kind == "file") R.string.req_title_file else R.string.req_title_text)
    val line = if (r.kind == "file") stringResource(R.string.req_from_file, device, r.name, fmtSize(r.size)) else stringResource(R.string.req_from_text, device, r.name)
    val note = stringResource(R.string.req_screen_on)
    val accept = stringResource(R.string.req_accept)
    val deny = stringResource(R.string.req_deny)
    LaunchedEffect(r) {
        ProxyPanel.show(
            PanelContent(
                kind = PanelKind.REQUEST, title = title, message = line,
                closeLabel = deny, onClose = { Link.deny(r) },
                primaryLabel = accept, onPrimary = { if (r.unknown) acceptUnknown(r) else Link.accept(r) }, keepOpenOnPrimary = r.unknown,
                secondaryLabel = deny, onSecondary = { Link.deny(r) },
                expiresAtMs = r.expiresAt, note = note,
            ),
        )
    }
    DisposableEffect(r) { onDispose { ProxyPanel.dismiss() } }
}
