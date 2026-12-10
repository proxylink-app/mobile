package dev.proxylink.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.rememberSegmentShape

// segments (v3): a connected group of buttons with a 2 dp gap. the outer corners are round, the inner ones squarer; a pressed segment takes the
// pressed shape and the chosen one becomes a rounded square filled with the accent. every segment is 56 dp high (medium button)
@Composable
fun ProxySegments(labels: List<String>, index: Int, onIndex: (Int) -> Unit, modifier: Modifier = Modifier) {
    val s = Spoj.colors
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == index
            val src = remember { MutableInteractionSource() }
            val pressed by src.collectIsPressedAsState()
            val shape = rememberSegmentShape(i, labels.size, on, pressed, ProxyTokens.buttonMedium)
            Box(
                Modifier.weight(1f).height(ProxyTokens.buttonMedium)
                    .clip(shape).background(if (on) s.accent else s.raised, shape).border(1.dp, if (on) s.accent else s.outline, shape)
                    .selectable(selected = on, interactionSource = src, indication = null, role = Role.Tab, onClick = { onIndex(i) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelLarge, color = if (on) s.onAccent else s.text2,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

// segments that wrap onto the next line instead of sharing one row evenly (the filters of the share page): 40 dp pills, a 0.5 dp outline,
// the selected one filled with the accent
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProxyWrapSegments(labels: List<String>, index: Int, onIndex: (Int) -> Unit, modifier: Modifier = Modifier) {
    val s = Spoj.colors
    val shape = RoundedCornerShape(50)
    FlowRow(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap), verticalArrangement = Arrangement.spacedBy(ProxyTokens.gap),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == index
            Box(
                Modifier.height(ProxyTokens.buttonSmall).clip(shape)
                    .background(if (on) s.accentContainer else Color.Transparent, shape).border(0.5.dp, s.outlineStrong, shape)
                    .selectable(selected = on, role = Role.Tab, onClick = { onIndex(i) }).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = if (on) s.text else s.text2, maxLines = 1)
            }
        }
    }
}

// the filters of the share page on ONE row: the same 40 dp pills as ProxyWrapSegments, the row scrolls sideways when the labels do not fit
@Composable
fun ProxyRowSegments(labels: List<String>, index: Int, onIndex: (Int) -> Unit, modifier: Modifier = Modifier) {
    val s = Spoj.colors
    val shape = RoundedCornerShape(50)
    Row(
        modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ProxyTokens.gap),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == index
            Box(
                Modifier.height(ProxyTokens.buttonSmall).clip(shape)
                    .background(if (on) s.accentContainer else Color.Transparent, shape).border(0.5.dp, s.outlineStrong, shape)
                    .selectable(selected = on, role = Role.Tab, onClick = { onIndex(i) }).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = if (on) s.text else s.text2, maxLines = 1)
            }
        }
    }
}
