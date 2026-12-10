package dev.proxylink.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONObject

// what plays on the pc (media.now / media.art) and its hand over to the system media player (PcMedia). the pc is asked for it (media.watch) only
// while the music control is switched on here, the connection is up and the pc announced that it can tell what plays
object NowPlaying {
    class Info(val title: String, val artist: String, val album: String, val playing: Boolean, val artId: String)

    @Volatile internal var appCtx: Context? = null
    private var watching = false
    private var info: Info? = null
    private var art: Bitmap? = null
    private var artFor = ""          // the id of the cover that `art` belongs to

    fun attach(ctx: Context) {
        appCtx = ctx.applicationContext
        Link.addListener { sync() }
    }

    private fun wanted() = Link.prefs.musicControl && Link.state == LinkState.CONNECTED && !Link.guest &&
        Capabilities.supports(Feature.NOWPLAYING) && Capabilities.supports(Feature.MEDIA)

    // brings the watching in line with the settings and the link; also removes the system player when there is nothing to show
    fun sync() {
        val w = wanted()
        if (w != watching) {
            watching = w
            if (Link.state == LinkState.CONNECTED) Link.tx(mapOf("t" to "media.watch", "on" to w))
        }
        if (!w) clear()
    }

    private fun clear() {
        info = null; art = null; artFor = ""
        appCtx?.let { PcMedia.clear(it) }
    }

    internal fun onNow(m: JSONObject) {
        if (!watching) return
        val ctx = appCtx ?: return
        val title = m.optString("title"); val artist = m.optString("artist")
        // nothing plays: no system player
        if (title.isBlank() && artist.isBlank()) { clear(); return }
        val artId = m.optString("art")
        // another cover (or none): the old picture is dropped at once, the new one follows in media.art
        if (artId != artFor) { art = null; artFor = artId }
        info = Info(title, artist, m.optString("album"), m.optString("status") == "playing", artId)
        PcMedia.show(ctx, info!!, art)
    }

    internal fun onArt(m: JSONObject) {
        val ctx = appCtx ?: return
        val cur = info ?: return
        val id = m.optString("id")
        if (id != cur.artId) return
        art = decode(m.optString("data"))
        artFor = id
        PcMedia.show(ctx, cur, art)
    }

    // a cover from the pc: small, a real picture, nothing else; a bad one gives null (the fallback cover is shown)
    private fun decode(b64: String): Bitmap? = try {
        if (b64.length > 300_000) null else {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            if (o.outWidth !in 1..1024 || o.outHeight !in 1..1024) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    } catch (_: Exception) { null }
}
