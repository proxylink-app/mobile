package dev.proxylink.core

import org.json.JSONException
import org.json.JSONObject

// import and export of the dashboard layout as a .json file. the format is the one DashboardLayout already stores ({"v":1,"tiles":[...],
// "gap":..,"labels":..}), nothing new. a file is taken whole or refused whole: validate() reads and checks all of it WITHOUT changing
// anything, and only a result the user confirmed is applied by the caller. what DashboardLayout.parse() would fix quietly when it reads
// the stored layout (an unknown or repeated action, a size outside the limits, a value of the wrong type) is a refusal here, naming the
// field. a missing action is not an error: it is added at the end, as when the app grows a new action

class LayoutError(val key: String, val args: List<String> = emptyList())

sealed interface LayoutCheck {
    class Ok(val layout: DashboardLayout.Layout) : LayoutCheck
    class Fail(val error: LayoutError) : LayoutCheck
}

object LayoutFile {
    const val MAX_BYTES = 16 * 1024

    private val TOP = setOf("v", "tiles", "gap", "labels")
    private val TILE = setOf("action", "visible", "width", "height")

    private class Refuse(val error: LayoutError) : Exception()
    private fun refuse(key: String, vararg args: String): Nothing = throw Refuse(LayoutError(key, args.toList()))

    fun export(): String = DashboardLayout.toJson().toString(2)

    private fun shown(d: Double) = if (d == Math.floor(d) && Math.abs(d) < 1e9) d.toLong().toString() else d.toString()
    private fun shown(f: Float) = shown(f.toDouble())

    private fun number(o: JSONObject, path: String, k: String, min: Float, max: Float): Float? {
        if (!o.has(k)) return null
        val v = o.opt(k) as? Number ?: refuse("type", "$path$k", "number")
        val d = v.toDouble()
        val f = d.toFloat()
        if (!d.isFinite() || f < min || f > max) refuse("range", "$path$k", shown(d), shown(min), shown(max))
        return f
    }

    private fun flag(o: JSONObject, path: String, k: String) {
        if (o.has(k) && o.opt(k) !is Boolean) refuse("type", "$path$k", "true / false")
    }

    fun validate(text: String): LayoutCheck = try {
        if (text.length > MAX_BYTES) refuse("big", (MAX_BYTES / 1024).toString())
        val clean = text.trimStart('\uFEFF')
        val root = try { JSONObject(clean) } catch (e: JSONException) { refuse("json") }
        root.keys().forEach { if (it !in TOP) refuse("key", it) }
        if (root.has("v")) { val v = root.opt("v"); if (!((v is Int && v == 1) || (v is Long && v == 1L))) refuse("version") }
        val arr = root.optJSONArray("tiles") ?: refuse("type", "tiles", "list")
        if (arr.length() == 0) refuse("empty")
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val p = "tiles[$i]."
            val t = arr.opt(i) as? JSONObject ?: refuse("type", "tiles[$i]", "object")
            t.keys().forEach { if (it !in TILE) refuse("key", "$p$it") }
            val id = t.opt("action") as? String ?: refuse("type", "${p}action", "text")
            if (TileAction.from(id) == null) refuse("action", "${p}action", id.take(40))
            if (!seen.add(id)) refuse("duplicate", "${p}action", id)
            flag(t, p, "visible")
            number(t, p, "width", DashboardLayout.MIN_WIDTH_FRACTION, 1f)
            number(t, p, "height", DashboardLayout.MIN_HEIGHT_DP, DashboardLayout.MAX_HEIGHT_DP)
        }
        number(root, "", "gap", DashboardLayout.MIN_GAP_DP, DashboardLayout.MAX_GAP_DP)
        flag(root, "", "labels")
        // everything that parse() could change is excluded above, so what it returns is the file as it is
        val layout = DashboardLayout.parse(clean) ?: refuse("json")
        LayoutCheck.Ok(layout)
    } catch (r: Refuse) {
        LayoutCheck.Fail(r.error)
    }
}
