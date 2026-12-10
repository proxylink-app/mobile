package dev.proxylink.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj

// the text button of v3.0.0: 40 dp high, a pill, text 14 sp weight 500, no icon. primary = the accent fill, otherwise a 0.5 dp outline
@Composable
fun ProxyPillButton(text: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s = Spoj.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier.height(ProxyTokens.buttonSmall).clip(shape)
            .then(if (primary) Modifier.background(s.accent, shape) else Modifier.border(0.5.dp, s.outlineStrong, shape))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = if (primary) s.onAccent else s.text, maxLines = 1)
    }
}
