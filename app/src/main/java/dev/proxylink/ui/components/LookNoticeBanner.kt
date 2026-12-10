package dev.proxylink.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.Link
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj

// the one short notice after the update to 3.0.0 (no guide): shown once to a user who had the app before, closed with a text button. it takes no space
// when there is nothing to show
@Composable
fun LookNoticeBanner() {
    var pending by remember { mutableStateOf(Link.prefs.lookNoticePending) }
    if (!pending) return
    val s = Spoj.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.statusBarsPadding().padding(start = ProxyTokens.screenMargin, end = ProxyTokens.screenMargin, top = ProxyTokens.gap)
            .fillMaxWidth().clip(shape).background(s.card, shape).border(0.5.dp, s.outline, shape).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.look_notice), style = MaterialTheme.typography.bodyMedium, color = s.text, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        AppTextButton(
            onClick = { Link.prefs.lookNoticePending = false; pending = false },
            modifier = Modifier.height(ProxyTokens.buttonSmall), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        ) {
            Text(stringResource(R.string.look_notice_close))
        }
    }
}
