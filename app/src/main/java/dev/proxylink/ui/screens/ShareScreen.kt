package dev.proxylink.ui.screens

import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.proxylink.R
import dev.proxylink.core.History
import dev.proxylink.core.Item
import dev.proxylink.core.Link
import dev.proxylink.core.Transfer
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.AccentStore
import dev.proxylink.ui.theme.DotState
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj

// the share page of v3.0.0: a list of transfers, the newest first, and the filters as wrapping segments. the states are the real ones:
// what is finished comes from the history (it is written only when a transfer is done), what is not finished (in progress, waiting for the
// confirmation of the other side, cancelled, declined, expired, failed) comes from the transfers of this run of the app. nothing is simulated.
// the states of an older run that did not finish are not kept anywhere, so the list does not show them
private enum class ShareState { ACTIVE, WAITING, DONE, CANCELLED, DENIED, TIMEOUT, FAILED }

private class ShareRow(val key: String, val ts: Long, val state: ShareState, val item: Item?, val transfer: Transfer?)

private fun stateOf(status: String) = when (status) {
    "active" -> ShareState.ACTIVE
    "waiting" -> ShareState.WAITING
    "cancelled" -> ShareState.CANCELLED
    "denied" -> ShareState.DENIED
    "timeout" -> ShareState.TIMEOUT
    else -> ShareState.FAILED
}

@Composable
fun ShareScreen(onScan: () -> Unit, onShowQr: () -> Unit, onNearby: (() -> Unit)? = null) {
    var filter by rememberSaveable { mutableStateOf(0) }
    val rows by remember {
        derivedStateOf {
            val live = Link.transfers.values.filter { it.status != "done" }.map { ShareRow("t:" + it.sid, it.ts, stateOf(it.status), null, it) }
            val done = History.items.map { ShareRow("h:" + it.id, it.ts, ShareState.DONE, it, null) }
            (live + done).sortedByDescending { it.ts }
        }
    }
    val shown = rows.filter {
        when (filter) {
            1 -> it.state == ShareState.ACTIVE
            2 -> it.state == ShareState.WAITING
            3 -> it.state == ShareState.DONE
            4 -> it.state == ShareState.CANCELLED || it.state == ShareState.DENIED || it.state == ShareState.TIMEOUT || it.state == ShareState.FAILED
            else -> true
        }
    }
    val dayCtx = LocalContext.current
    val days = shown.groupBy { java.time.Instant.ofEpochMilli(it.ts).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
    Column(Modifier.fillMaxSize().padding(horizontal = ProxyTokens.screenMargin, vertical = ProxyTokens.gap), verticalArrangement = Arrangement.spacedBy(ProxyTokens.gap)) {
        ScreenHeader(stringResource(R.string.tab_share))
        if (onNearby != null) AppOutlinedButton(onClick = onNearby, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.nearby_title)) }
        ProxyRowSegments(
            listOf(
                stringResource(R.string.share_f_all), stringResource(R.string.share_state_active), stringResource(R.string.share_state_waiting),
                stringResource(R.string.share_state_done), stringResource(R.string.share_f_unfinished),
            ),
            filter, { filter = it },
        )
        LazyColumn(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(ProxyTokens.gap),
            contentPadding = PaddingValues(bottom = ProxyTokens.gap + LocalBottomBarInset.current),
        ) {
            if (shown.isEmpty()) item { StateNote(stringResource(R.string.share_empty)) }
            // the list is grouped by day (the rows are already newest first): a small heading before the first row of each day
            days.forEach { (day, dayRows) ->
                item(key = "day:$day") {
                    Text(dayLabel(dayCtx, day), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = Spoj.colors.text2, modifier = Modifier.padding(top = ProxyTokens.gap).semantics { heading() })
                }
                items(dayRows, key = { it.key }) { row ->
                    Box(Modifier.animateItem()) {
                        val label = stringResource(stateLabel(row.state))
                        if (row.item != null) HistoryRow(row.item, actions = true, stateLabel = label)
                        else TransferRow(row.transfer!!, row.state, label)
                    }
                }
            }
        }
    }
}

// the heading of a day: today, yesterday, or the date with the weekday
private fun dayLabel(ctx: android.content.Context, day: java.time.LocalDate): String {
    val today = java.time.LocalDate.now()
    return when (day) {
        today -> ctx.getString(R.string.share_day_today)
        today.minusDays(1) -> ctx.getString(R.string.share_day_yesterday)
        else -> DateUtils.formatDateTime(
            ctx, day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL,
        )
    }
}

private fun stateLabel(s: ShareState) = when (s) {
    ShareState.ACTIVE -> R.string.share_state_active
    ShareState.WAITING -> R.string.share_state_waiting
    ShareState.DONE -> R.string.share_state_done
    ShareState.CANCELLED -> R.string.share_state_cancelled
    ShareState.DENIED -> R.string.share_state_denied
    ShareState.TIMEOUT -> R.string.share_state_timeout
    ShareState.FAILED -> R.string.share_state_failed
}

// a transfer that is not finished: the name, the other side and the time, the state on the right, a thin bar while it runs
@Composable
private fun TransferRow(t: Transfer, state: ShareState, label: String) {
    val ctx = LocalContext.current
    val s = Spoj.colors
    val shape = RoundedCornerShape(12.dp)
    val ink = when (state) {
        ShareState.ACTIVE -> s.accentText
        ShareState.WAITING -> s.warning
        ShareState.FAILED, ShareState.DENIED, ShareState.TIMEOUT -> s.error
        else -> s.text2
    }
    val who = t.who.ifBlank { Link.pcName }
    Card(
        shape = shape, colors = CardDefaults.cardColors(containerColor = s.card), border = BorderStroke(0.5.dp, s.outline),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconPlate(Icons.Rounded.Description, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = s.text)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (t.outgoing) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = stringResource(if (t.outgoing) R.string.share_dir_out else R.string.share_dir_in),
                            modifier = Modifier.size(14.dp), tint = s.text2,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "$who · " + DateUtils.formatDateTime(ctx, t.ts, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL) +
                                if (t.size > 0) " · ${fmtSize(t.size)}" else "",
                            style = MaterialTheme.typography.bodySmall, color = s.text2, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = ink, maxLines = 2)
            }
            if (state == ShareState.ACTIVE && t.size > 0) {
                Spacer(Modifier.height(ProxyTokens.gap))
                LinearProgressIndicator(
                    progress = { (t.bytes.toFloat() / t.size).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp), color = AccentStore.mark(s, s.accent, DotState.CONNECTED), trackColor = s.raisedHigh,
                )
            }
        }
    }
}
