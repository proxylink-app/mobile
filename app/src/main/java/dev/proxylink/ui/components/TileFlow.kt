package dev.proxylink.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.proxylink.core.DashboardLayout
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// one tile of the flow. [width] is a share of the available width and [height] is dp; null = automatic. [autoWidthDp] is the width the
// automatic layout starts from (from the length of the label)
class TileItem(
    val key: String,
    val width: Float?,
    val height: Float?,
    val autoWidthDp: Float,
    val modifier: Modifier = Modifier,
    val content: @Composable () -> Unit,
)

// places tiles left to right and wraps them into rows, with the same gap everywhere and the same side margins. there are no columns:
//  - a tile with a size set by the user keeps exactly that size (width as a share of the row, any value; height in dp), but never less
//    than the readable minimum and never more than the width / the content needs, so nothing is cut off or overlapped
//  - automatic tiles start from the width their label needs and share the free space of their row, so the row ends at the right margin
//  - free space beside tiles with a manual size is left empty: it is not given to them
// the height of an automatic tile is a default, or more if its content needs more (large fonts)
@Composable
fun TileFlow(
    items: List<TileItem>,
    modifier: Modifier = Modifier,
    gap: Dp = 8.dp,
    defaultHeight: Dp = 104.dp,
    onPlaced: ((String, Rect) -> Unit)? = null,
) {
    Layout(
        content = {
            items.forEach { item ->
                key(item.key) {
                    Box(
                        Modifier.layoutId(item.key).then(item.modifier).then(
                            if (onPlaced != null) Modifier.onGloballyPositioned { onPlaced(item.key, it.boundsInParent()) } else Modifier,
                        ),
                    ) { item.content() }
                }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val total = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val minW = min(DashboardLayout.MIN_WIDTH_DP.dp.roundToPx(), total)
        val minH = DashboardLayout.MIN_HEIGHT_DP.dp.roundToPx()
        val n = measurables.size
        val byKey = items.associateBy { it.key }
        val order = measurables.map { byKey.getValue(it.layoutId as String) }

        // the width each tile asks for
        val want = IntArray(n) { i ->
            val it = order[i]
            (if (it.width != null) it.width * total else it.autoWidthDp.dp.toPx()).roundToInt().coerceIn(minW, total)
        }
        // rows: the next tile goes into the row while it fits, with the gaps
        val rows = ArrayList<List<Int>>()
        var row = ArrayList<Int>()
        var used = 0
        for (i in 0 until n) {
            val next = if (row.isEmpty()) want[i] else used + gapPx + want[i]
            if (row.isNotEmpty() && next > total) { rows.add(row); row = arrayListOf(i); used = want[i] } else { row.add(i); used = next }
        }
        if (row.isNotEmpty()) rows.add(row)

        // the free space of a row goes only to its automatic tiles, in proportion to their own width
        val width = want.copyOf()
        rows.forEach { r ->
            val free = total - (r.sumOf { want[it] } + gapPx * (r.size - 1))
            val autos = r.filter { order[it].width == null }
            if (free > 0 && autos.isNotEmpty()) {
                val base = autos.sumOf { want[it] }
                var left = free
                autos.forEachIndexed { k, i ->
                    val add = if (k == autos.lastIndex) left else (free.toLong() * want[i] / base).toInt()
                    width[i] = want[i] + add
                    left -= add
                }
            }
        }

        val placeables = arrayOfNulls<androidx.compose.ui.layout.Placeable>(n)
        val rowHeights = ArrayList<Int>()
        rows.forEach { r ->
            var rowH = 0
            r.forEach { i ->
                val item = order[i]
                val needed = measurables[i].minIntrinsicHeight(width[i])
                val h = max(max(if (item.height != null) item.height.dp.roundToPx() else defaultHeight.roundToPx(), minH), needed)
                placeables[i] = measurables[i].measure(Constraints.fixed(width[i], h))
                rowH = max(rowH, h)
            }
            rowHeights.add(rowH)
        }
        val totalH = rowHeights.sum() + gapPx * max(0, rows.size - 1)
        layout(total, totalH) {
            var y = 0
            rows.forEachIndexed { ri, r ->
                var x = 0
                r.forEach { i ->
                    placeables[i]!!.placeRelative(x, y)
                    x += width[i] + gapPx
                }
                y += rowHeights[ri] + gapPx
            }
        }
    }
}
