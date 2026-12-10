package dev.proxylink.ui.components

import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.proxylink.R

class SendActions(val file: () -> Unit, val image: () -> Unit, val clipboard: () -> Unit)

// what the user picked in the app, waiting for the sharing step (target, confirmation, progress). it lives only in memory: after the
// process was killed the sharing screen finds nothing here and closes by itself
object PendingShare {
    var uris by mutableStateOf<List<Uri>>(emptyList()); private set
    var text by mutableStateOf<String?>(null); private set

    fun set(uris: List<Uri>, text: String?) { this.uris = uris; this.text = text }
    fun clear() { uris = emptyList(); text = null }
    val hasContent get() = uris.isNotEmpty() || !text.isNullOrBlank()
}

// opens the sharing step of the app (set by the navigation); outside of it nothing happens
val LocalShareFlow = compositionLocalOf<() -> Unit> { {} }

// the first step of sharing: choose the content. the file picker and the photo picker (no storage permission) and the clipboard text
// only pick; nothing is sent here. the sending, the target and the verification (when switched on) belong to the confirm step
@Composable
fun rememberSendActions(): SendActions {
    val ctx = LocalContext.current
    val haptic = rememberHaptic()
    val openFlow = LocalShareFlow.current
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { u -> runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            PendingShare.set(uris, null); openFlow()
        }
    }
    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) { PendingShare.set(uris, null); openFlow() }
    }
    return SendActions(
        file = { haptic(); fileLauncher.launch(arrayOf("*/*")) },
        image = { haptic(); imageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        clipboard = {
            haptic()
            // read while the app is in front (android allows that); the text is shown in the sharing step before anything is sent
            val clip = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }
            val t = clip?.getItemAt(0)?.coerceToText(ctx)?.toString()
            if (t.isNullOrBlank()) Toast.makeText(ctx, R.string.toast_clip_empty, Toast.LENGTH_SHORT).show()
            else { PendingShare.set(emptyList(), t); openFlow() }
        },
    )
}
