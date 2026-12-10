package dev.proxylink.ui.components

import dev.proxylink.ui.theme.accentQuiet
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.ui.theme.ProxyTokens
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.SpojShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// what is read about a picked item. the name, size and type come from the system (the content resolver); the thumbnail only for an image
private class ItemMeta(val name: String, val size: Long, val mime: String, val thumb: ImageBitmap?)

private fun readMeta(ctx: Context, uri: Uri, wantThumb: Boolean): ItemMeta {
    var name = uri.lastPathSegment.orEmpty()
    var size = 0L
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val z = c.getColumnIndex(OpenableColumns.SIZE)
                if (n >= 0 && !c.isNull(n)) name = c.getString(n)
                if (z >= 0 && !c.isNull(z)) size = c.getLong(z)
            }
        }
    }
    val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull().orEmpty()
    val thumb = if (wantThumb && mime.startsWith("image/")) {
        runCatching { ctx.contentResolver.loadThumbnail(uri, Size(192, 192), null).asImageBitmap() }.getOrNull()
    } else null
    return ItemMeta(name, size, mime, thumb)
}

// a short readable type: the extension of the name, otherwise the part after the slash of the mime type
private fun typeLabel(m: ItemMeta): String {
    val ext = m.name.substringAfterLast('.', "")
    return if (ext.isNotBlank() && ext.length <= 6) ext.lowercase() else m.mime.substringAfter('/', m.mime)
}

@Composable
private fun PreviewTile(meta: ItemMeta?, box: Int, modifier: Modifier = Modifier) {
    val s = Spoj.colors
    Box(modifier.size(box.dp).clip(SpojShapes.md).background(s.raised, SpojShapes.md), contentAlignment = Alignment.Center) {
        val b = meta?.thumb
        if (b != null) Image(b, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(painterResource(R.drawable.ic_file), contentDescription = null, tint = s.accentQuiet, modifier = Modifier.size(ProxyTokens.iconSize))
    }
}

// the preview before sending (v3): one image = its thumbnail, a file = an icon, the name, the size and the type, a text or a link = the first lines,
// several items = their count and a stacked thumbnail. nothing is opened or run; the system only reads the names, sizes and thumbnails
@Composable
fun SharePreview(uris: List<Uri>, text: String?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val s = Spoj.colors
    val metas by produceState(emptyList<ItemMeta>(), uris) {
        value = withContext(Dispatchers.IO) { uris.mapIndexed { i, u -> readMeta(ctx, u, wantThumb = i < 3) } }
    }
    Panel(modifier) {
        when {
            uris.isEmpty() -> {
                val t = text.orEmpty().trim()
                val isLink = (t.startsWith("http://") || t.startsWith("https://")) && t.none { it.isWhitespace() }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(56.dp).clip(SpojShapes.md).background(s.raised, SpojShapes.md), contentAlignment = Alignment.Center) {
                        Icon(painterResource(if (isLink) R.drawable.ic_link else R.drawable.ic_text), contentDescription = null, tint = s.accentText, modifier = Modifier.size(ProxyTokens.iconSize))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(if (isLink) R.string.preview_link else R.string.preview_text), style = MaterialTheme.typography.labelLarge, color = s.text2)
                        Text(t, style = MaterialTheme.typography.bodyMedium, color = s.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            uris.size == 1 -> {
                val m = metas.firstOrNull()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PreviewTile(m, 72)
                    Column(Modifier.weight(1f)) {
                        Text(m?.name ?: "…", style = MaterialTheme.typography.bodyMedium, color = s.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (m != null) {
                            val size = if (m.size > 0) fmtSize(m.size) + " · " else ""
                            Text(size + typeLabel(m), style = MaterialTheme.typography.bodySmall, color = s.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            else -> {
                val total = metas.sumOf { it.size }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // up to three thumbnails stacked with a small shift, the first one on top
                    Box(Modifier.size(width = 72.dp + 16.dp, height = 72.dp)) {
                        for (i in minOf(3, uris.size) - 1 downTo 0) PreviewTile(metas.getOrNull(i), 56, Modifier.offset(x = (i * 8).dp, y = (i * 4).dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.share_files_count, uris.size), style = MaterialTheme.typography.bodyMedium, color = s.text)
                        if (total > 0) Text(fmtSize(total), style = MaterialTheme.typography.bodySmall, color = s.text2)
                    }
                }
            }
        }
    }
}
