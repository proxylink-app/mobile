package dev.proxylink.ui.components

import dev.proxylink.ui.theme.accentQuiet
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.SpojShapes

// a settings category (v3): the four categories are the same card: a square with the icon, the title, one line of summary, an arrow. same height,
// same margins, one touch target
@Composable
fun CategoryCard(@DrawableRes icon: Int, title: String, summary: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s = Spoj.colors
    Row(
        modifier.fillMaxWidth().defaultMinSize(minHeight = 72.dp)
            .clip(SpojShapes.lg).background(s.card, SpojShapes.lg).border(1.dp, s.outline, SpojShapes.lg)
            .spojClickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = ProxyTokens.section, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(ProxyTokens.actionIconBox).clip(SpojShapes.plate).background(s.raised, SpojShapes.plate), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = s.accentQuiet, modifier = Modifier.size(ProxyTokens.iconSize))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = s.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = s.text2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(painterResource(R.drawable.ic_arrow_up_right), contentDescription = null, tint = s.text2, modifier = Modifier.size(ProxyTokens.iconSize))
    }
}
