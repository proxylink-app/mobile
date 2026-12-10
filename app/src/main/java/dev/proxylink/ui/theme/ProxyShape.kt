package dev.proxylink.ui.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// the one scale of corner radii (v3): 4, 8, 12, 16, 20, 28 dp and full (a pill, radius = half of the height). the shape and press behavior below are
// our own small implementation in the spirit of Material 3 Expressive: the compose material3 of this project (BOM 2024.09, material3 1.3.x) has no
// stable expressive API, so nothing of it is imported
object ProxyRadius {
    val xs: Dp = 4.dp
    val s: Dp = 8.dp
    val m: Dp = 12.dp
    val l: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 28.dp   // cards (extra large)
}

// the pressed shape is the same for every button: the radius shrinks to ProxyRadius.m and the button flattens a little
object ProxyPress {
    const val SCALE_Y = 0.94f
    val radius: Dp = ProxyRadius.m
    const val MS = 120
}

@Composable
fun rememberPressShape(pressed: Boolean, height: Dp): RoundedCornerShape {
    val r by animateDpAsState(if (pressed) ProxyPress.radius else height / 2, Spoj.anim(ProxyPress.MS), label = "pressRadius")
    return RoundedCornerShape(r)
}

@Composable
fun rememberPressScale(pressed: Boolean): Float {
    val v by animateFloatAsState(if (pressed) ProxyPress.SCALE_Y else 1f, Spoj.anim(ProxyPress.MS), label = "pressScale")
    return v
}

// a segment of a connected group (gap 2 dp): the outer corners of the group are round, the inner ones squarer (4 dp). a chosen segment turns into a
// rounded square (16 dp), a pressed one into the pressed shape (12 dp)
@Composable
fun rememberSegmentShape(index: Int, count: Int, selected: Boolean, pressed: Boolean, height: Dp): RoundedCornerShape {
    val flat: Dp? = if (pressed) ProxyPress.radius else if (selected) ProxyRadius.l else null
    fun target(isEnd: Boolean): Dp = flat ?: if (isEnd) height / 2 else ProxyRadius.xs
    val start = index == 0
    val end = index == count - 1
    val tl by animateDpAsState(target(start), Spoj.anim(ProxyPress.MS), label = "segTl")
    val bl by animateDpAsState(target(start), Spoj.anim(ProxyPress.MS), label = "segBl")
    val tr by animateDpAsState(target(end), Spoj.anim(ProxyPress.MS), label = "segTr")
    val br by animateDpAsState(target(end), Spoj.anim(ProxyPress.MS), label = "segBr")
    return RoundedCornerShape(topStart = tl, topEnd = tr, bottomEnd = br, bottomStart = bl)
}
