package dev.proxylink.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

// the actions a dashboard tile can start. each one is a real function of the app; screen sharing is not here because the pc side does
// not support it (a tile would only pretend). new actions are added at the end of an existing layout when they appear in a later version
enum class TileAction(val id: String) {
    FILE("file"), IMAGE("image"), CLIPBOARD("clipboard"), NEARBY_RECEIVE("nearby_receive"), SCREEN("screen"), AUDIO("audio");

    companion object { fun from(id: String?) = entries.firstOrNull { it.id == id } }
}

// one tile: the action, whether it is shown, and its own size. [width] is a share of the available width (any value from the smallest
// readable width to the full width, not a preset), [height] is in dp (any value in the allowed range). null means automatic: the
// automatic layout decides (from the length of the label, filling the row). a size the user set is never replaced by an automatic one
data class TileSpec(val action: TileAction, val visible: Boolean = true, val width: Float? = null, val height: Float? = null)

// the order, sizes and visibility of the dashboard tiles. kept in Prefs as json (the same form is used for the json import / export of
// layouts, so no second format exists). a broken or unknown value gives the default layout, never a half applied one
object DashboardLayout {
    const val MIN_WIDTH_DP = 112f     // the smallest width that keeps a label and an icon readable and clear of the show / hide button (48 dp, top right)
    const val MIN_HEIGHT_DP = 56f
    const val MAX_HEIGHT_DP = 400f
    const val MIN_WIDTH_FRACTION = 0.05f

    const val MIN_GAP_DP = 4f
    const val MAX_GAP_DP = 16f

    val tiles = mutableStateListOf<TileSpec>()
    var gapDp by mutableFloatStateOf(8f); private set      // the same gap between tiles everywhere, and the room a pressed tile may grow into
    var labels by mutableStateOf(true); private set        // false: the tiles show only the icon (the label stays for screen readers)

    fun setGap(v: Float) { gapDp = v.coerceIn(MIN_GAP_DP, MAX_GAP_DP) }
    @JvmName("updateLabels")   // the property "labels" already has a generated setter with this name
    fun setLabels(v: Boolean) { labels = v }

    // a whole layout, as it is stored and as a layout file brings it
    class Layout(val tiles: List<TileSpec>, val gapDp: Float = 8f, val labels: Boolean = true)

    fun apply(l: Layout) { tiles.clear(); tiles.addAll(l.tiles); setGap(l.gapDp); setLabels(l.labels) }

    private fun default() = TileAction.entries.map { TileSpec(it) }

    fun load(prefs: Prefs) {
        apply(parse(prefs.dashboardLayout) ?: Layout(default()))
    }

    // called when a change is finished (the end of a drag, a slider released), not on every step of it
    fun commit() { Link.prefs.dashboardLayout = toJson().toString() }

    fun reset() { apply(Layout(default())); Link.prefs.dashboardLayout = "" }

    fun move(from: Int, to: Int) {
        if (from == to || from !in tiles.indices || to !in tiles.indices) return
        tiles.add(to, tiles.removeAt(from))
    }

    fun toJson(): JSONObject {
        val arr = JSONArray()
        tiles.forEach { t ->
            val o = JSONObject().put("action", t.action.id).put("visible", t.visible)
            t.width?.let { o.put("width", it.toDouble()) }
            t.height?.let { o.put("height", it.toDouble()) }
            arr.put(o)
        }
        return JSONObject().put("v", 1).put("tiles", arr).put("gap", gapDp.toDouble()).put("labels", labels)
    }

    // null for an empty or unreadable text. unknown actions and repeated ones are skipped, missing ones are added at the end,
    // sizes are brought into the allowed range
    fun parse(raw: String): Layout? {
        if (raw.isBlank()) return null
        return try {
            val root = JSONObject(raw)
            val arr = root.getJSONArray("tiles")
            val out = ArrayList<TileSpec>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val a = TileAction.from(o.optString("action")) ?: continue
                if (out.any { it.action == a }) continue
                out.add(
                    TileSpec(
                        a, o.optBoolean("visible", true),
                        if (o.has("width")) o.optDouble("width").toFloat().takeIf { it.isFinite() }?.coerceIn(MIN_WIDTH_FRACTION, 1f) else null,
                        if (o.has("height")) o.optDouble("height").toFloat().takeIf { it.isFinite() }?.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP) else null,
                    ),
                )
            }
            TileAction.entries.filter { a -> out.none { it.action == a } }.forEach { out.add(TileSpec(it)) }
            Layout(out, root.optDouble("gap", 8.0).toFloat().takeIf { it.isFinite() }?.coerceIn(MIN_GAP_DP, MAX_GAP_DP) ?: 8f, root.optBoolean("labels", true))
        } catch (e: Exception) { null }
    }
}
