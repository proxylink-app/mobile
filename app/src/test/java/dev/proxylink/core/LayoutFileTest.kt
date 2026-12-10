package dev.proxylink.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// tests of the import and export of the dashboard layout: the file is checked whole before anything changes
class LayoutFileTest {
    private fun fail(json: String): LayoutError {
        val r = LayoutFile.validate(json)
        if (r is LayoutCheck.Fail) return r.error
        fail("the file should have been refused: $json")
        throw IllegalStateException()
    }

    private fun ok(json: String): DashboardLayout.Layout {
        val r = LayoutFile.validate(json)
        if (r is LayoutCheck.Ok) return r.layout
        fail("the file should have been accepted: $json (${(r as LayoutCheck.Fail).error.key} ${r.error.args})")
        throw IllegalStateException()
    }

    private fun state() = Triple(DashboardLayout.tiles.toList(), DashboardLayout.gapDp, DashboardLayout.labels)

    private val custom = DashboardLayout.Layout(
        listOf(
            TileSpec(TileAction.IMAGE, visible = false, width = 0.37f, height = 120.5f),
            TileSpec(TileAction.FILE, visible = true, width = 1f),
            TileSpec(TileAction.NEARBY_RECEIVE, visible = true, height = 56f),
            TileSpec(TileAction.CLIPBOARD, visible = false, width = 0.05f, height = 400f),
        ),
        gapDp = 12f, labels = false,
    )

    // ---- export and import again ----

    @Test fun exportThenImport_keepsTheMeaningOfTheLayout() {
        DashboardLayout.apply(custom)
        val before = state()
        val text = LayoutFile.export()
        DashboardLayout.apply(DashboardLayout.Layout(TileAction.entries.map { TileSpec(it) }))     // something else is in use
        val layout = ok(text)
        DashboardLayout.apply(layout)
        assertEquals(before, state())
    }

    @Test fun exportOfTheDefaultLayout_isAcceptedAndIsTheDefault() {
        DashboardLayout.apply(DashboardLayout.Layout(TileAction.entries.map { TileSpec(it) }))
        val before = state()
        DashboardLayout.apply(ok(LayoutFile.export()))
        assertEquals(before, state())
    }

    @Test fun export_isTheExistingFormat() {
        DashboardLayout.apply(custom)
        val o = org.json.JSONObject(LayoutFile.export())
        assertEquals(1, o.getInt("v")); assertEquals(4, o.getJSONArray("tiles").length())
        assertEquals(setOf("v", "tiles", "gap", "labels"), o.keys().asSequence().toSet())
    }

    @Test fun aFileThatTheStoredFormatWrote_isAccepted() {
        DashboardLayout.apply(custom)
        ok(DashboardLayout.toJson().toString())
    }

    // ---- what is accepted ----

    @Test fun aMinimalFile_isAccepted_andTheMissingActionsAreAddedAtTheEnd() {
        val l = ok("""{"tiles":[{"action":"image"}]}""")
        assertEquals(TileAction.entries.size, l.tiles.size)
        assertEquals(TileAction.IMAGE, l.tiles[0].action)
        assertEquals(TileAction.entries.toSet(), l.tiles.map { it.action }.toSet())
        assertEquals(8f, l.gapDp, 0f); assertTrue(l.labels)
    }

    @Test fun edgesOfTheLimits_areAccepted() {
        ok("""{"v":1,"tiles":[{"action":"file","width":0.05,"height":56}],"gap":4}""")
        ok("""{"v":1,"tiles":[{"action":"file","width":1,"height":400}],"gap":16}""")
    }

    @Test fun aByteOrderMark_isTolerated() {
        ok("\uFEFF" + """{"v":1,"tiles":[{"action":"file"}]}""")
    }

    // ---- what is refused, whole, naming the field ----

    @Test fun unknownAndRepeatedActions_areRefused() {
        val a = fail("""{"v":1,"tiles":[{"action":"file"},{"action":"teleport"}]}""")
        assertEquals("action", a.key); assertEquals("tiles[1].action", a.args[0])
        val d = fail("""{"v":1,"tiles":[{"action":"file"},{"action":"file"}]}""")
        assertEquals("duplicate", d.key); assertEquals("tiles[1].action", d.args[0])
    }

    @Test fun sizesOutsideTheLimits_areRefusedNotClamped() {
        for ((frag, field) in listOf(
            """"width":0.04""" to "tiles[0].width", """"width":1.01""" to "tiles[0].width", """"width":0""" to "tiles[0].width",
            """"width":-0.5""" to "tiles[0].width", """"height":55""" to "tiles[0].height", """"height":401""" to "tiles[0].height",
            """"height":-1""" to "tiles[0].height",
        )) {
            val e = fail("""{"v":1,"tiles":[{"action":"file",$frag}]}""")
            assertEquals(frag, "range", e.key); assertEquals(frag, field, e.args[0])
        }
        assertEquals("gap", fail("""{"v":1,"tiles":[{"action":"file"}],"gap":3}""").args[0])
        assertEquals("gap", fail("""{"v":1,"tiles":[{"action":"file"}],"gap":17}""").args[0])
    }

    @Test fun wrongTypes_areRefused() {
        assertEquals("tiles[0].width", fail("""{"tiles":[{"action":"file","width":"0.5"}]}""").args[0])
        assertEquals("tiles[0].height", fail("""{"tiles":[{"action":"file","height":true}]}""").args[0])
        assertEquals("tiles[0].visible", fail("""{"tiles":[{"action":"file","visible":"true"}]}""").args[0])
        assertEquals("tiles[0].visible", fail("""{"tiles":[{"action":"file","visible":1}]}""").args[0])
        assertEquals("tiles[0].action", fail("""{"tiles":[{"action":5}]}""").args[0])
        assertEquals("tiles[0].action", fail("""{"tiles":[{"visible":true}]}""").args[0])
        assertEquals("labels", fail("""{"tiles":[{"action":"file"}],"labels":"yes"}""").args[0])
        assertEquals("gap", fail("""{"tiles":[{"action":"file"}],"gap":"8"}""").args[0])
        assertEquals("tiles", fail("""{"tiles":"file"}""").args[0])
        assertEquals("tiles", fail("""{"gap":8}""").args[0])
        assertEquals("tiles[0]", fail("""{"tiles":["file"]}""").args[0])
    }

    @Test fun unknownKeys_areRefused() {
        assertEquals("extra", fail("""{"tiles":[{"action":"file"}],"extra":1}""").args[0])
        assertEquals("tiles[0].color", fail("""{"tiles":[{"action":"file","color":"#fff"}]}""").args[0])
    }

    @Test fun aWrongVersionAnEmptyListAndBrokenJson_areRefused() {
        assertEquals("version", fail("""{"v":2,"tiles":[{"action":"file"}]}""").key)
        assertEquals("version", fail("""{"v":"1","tiles":[{"action":"file"}]}""").key)
        assertEquals("version", fail("""{"v":1.0,"tiles":[{"action":"file"}]}""").key)
        assertEquals("empty", fail("""{"v":1,"tiles":[]}""").key)
        for (bad in listOf("", "   ", "{nope", "[1,2]", "null", "\"text\"")) assertEquals(bad, "json", fail(bad).key)
    }

    @Test fun aFileOverTheLimit_isRefused() {
        val pad = "x".repeat(LayoutFile.MAX_BYTES)
        val e = fail("""{"v":1,"tiles":[{"action":"file"}],"pad":"$pad"}""")
        assertEquals("big", e.key); assertEquals("16", e.args[0])
        // exactly at the limit the size is not the problem
        val atLimit = """{"v":1,"tiles":[{"action":"file"}]}""".let { it + " ".repeat(LayoutFile.MAX_BYTES - it.length) }
        ok(atLimit)
    }

    // ---- nothing changes unless the user confirms ----

    @Test fun aRefusedFile_changesNothing() {
        DashboardLayout.apply(custom)
        val before = state()
        for (bad in listOf("""{"tiles":[{"action":"file"},{"action":"x"}]}""", "{nope", """{"tiles":[{"action":"file","width":5}]}""")) {
            LayoutFile.validate(bad)
            assertEquals(before, state())
        }
    }

    @Test fun anAcceptedFile_isNotAppliedByTheCheckItself() {
        DashboardLayout.apply(custom)
        val before = state()
        val l = ok("""{"v":1,"tiles":[{"action":"file","visible":false}],"gap":5,"labels":true}""")
        assertEquals(before, state())                       // only apply() after the confirmation changes the layout
        DashboardLayout.apply(l)
        assertEquals(5f, DashboardLayout.gapDp, 0f); assertTrue(DashboardLayout.labels)
        assertEquals(false, DashboardLayout.tiles[0].visible)
    }

    // ---- the stored layout keeps its own, lenient reading ----

    @Test fun parse_stillFixesQuietlyWhatItAlwaysFixed() {
        val l = DashboardLayout.parse("""{"v":1,"tiles":[{"action":"file","width":5,"height":9999},{"action":"zzz"}],"gap":99}""")
        assertNotNull(l)
        assertEquals(1f, l!!.tiles[0].width!!, 0f); assertEquals(DashboardLayout.MAX_HEIGHT_DP, l.tiles[0].height!!, 0f)
        assertEquals(DashboardLayout.MAX_GAP_DP, l.gapDp, 0f)
    }
}
