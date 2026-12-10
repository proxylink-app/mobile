package dev.proxylink.ui.components

import dev.proxylink.ui.theme.accentQuiet
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.ui.theme.ProxyRadius
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.rememberPressScale
import dev.proxylink.ui.theme.rememberPressShape

// an icon of the v3 set (res/drawable, one color: the tint comes from the theme)
@Composable
fun proxyIcon(@androidx.annotation.DrawableRes id: Int): ImageVector = ImageVector.vectorResource(id)

enum class ProxyActionVariant { NORMAL, WIDE, DISABLED, LOADING }

// one logic of heights: medium 56 dp (the usual), small 40 dp (e.g. disconnect), extra small 32 dp. the visible button is that high, the touch area is
// at least 48 dp
enum class ProxyButtonSize(val height: Dp) {
    MEDIUM(ProxyTokens.buttonMedium),
    SMALL(ProxyTokens.buttonSmall),
    XS(ProxyTokens.buttonXs),
}

// the action button of v3: a pill, one button. MEDIUM has on the left a rounded square one shade lighter with the icon (40 dp, icon 24 dp), on the
// right the text; SMALL and XS have the icon without the square. pressed: the radius shrinks and the button flattens (the same for every button).
// NORMAL is as wide as its content, WIDE fills the width, DISABLED is dim and does nothing, LOADING shows a progress ring and does nothing. role Button
@Composable
fun ProxyActionButton(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ProxyActionVariant = ProxyActionVariant.NORMAL,
    size: ProxyButtonSize = ProxyButtonSize.MEDIUM,
) {
    val s = Spoj.colors
    val enabled = variant == ProxyActionVariant.NORMAL || variant == ProxyActionVariant.WIDE
    val loading = variant == ProxyActionVariant.LOADING
    val dim = variant == ProxyActionVariant.DISABLED
    val wide = variant == ProxyActionVariant.WIDE
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val focused by src.collectIsFocusedAsState()
    val shape = rememberPressShape(pressed && enabled, size.height)
    val scaleY = rememberPressScale(pressed && enabled)
    val fill = if (dim) s.disabledFill else if (pressed && enabled) s.raisedHigh else s.raised
    val iconFill = if (dim) s.raised else s.raisedHigh
    val textColor = if (dim) s.disabledText else s.text
    val iconTint = if (dim) s.disabledText else s.accentQuiet
    val loadingText = stringResource(R.string.action_loading)
    val framed = size == ProxyButtonSize.MEDIUM

    Box(
        modifier.then(if (wide) Modifier.fillMaxWidth() else Modifier).heightIn(min = ProxyTokens.minTouch)
            .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (loading) stateDescription = loadingText },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.then(if (wide) Modifier.fillMaxWidth() else Modifier).height(size.height)
                .graphicsLayer { this.scaleY = scaleY }
                .focusRing(focused && enabled, shape, s.focusRing)
                .clip(shape).background(fill, shape).border(1.dp, if (dim) s.outline else s.outlineStrong, shape)
                .padding(start = if (framed) 8.dp else 12.dp, end = if (size == ProxyButtonSize.XS) 12.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (framed) 12.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val glyph: @Composable () -> Unit = {
                if (loading) CircularProgressIndicator(Modifier.size(ProxyTokens.iconSize), color = s.accentText, strokeWidth = 2.dp)
                else Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(ProxyTokens.iconSize))
            }
            if (framed) {
                val box = RoundedCornerShape(ProxyRadius.m)
                Box(Modifier.size(ProxyTokens.actionIconBox).clip(box).background(iconFill, box), contentAlignment = Alignment.Center) { glyph() }
            } else glyph()
            Text(
                text, color = textColor, maxLines = if (framed) 2 else 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            )
        }
    }
}
