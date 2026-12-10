package dev.proxylink.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.DashboardLayout
import dev.proxylink.core.LayoutCheck
import dev.proxylink.core.LayoutError
import dev.proxylink.core.LayoutFile
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.Spoj
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// the dashboard layout itself is edited on the dashboard (hold a tile). what stays in settings is what cannot be done there: restore the default
// layout and the .json export / import of the whole layout (the same format it is stored in). a file is read and checked whole first; only after the
// user confirms does it replace the layout, and a refusal or a cancel changes nothing
@Composable
fun DashboardLayoutFiles() {
    var confirmReset by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<DashboardLayout.Layout?>(null) }
    var fileNote by remember { mutableStateOf<String?>(null) }
    var fileNoteError by remember { mutableStateOf(false) }
    fun note(text: String, error: Boolean) { fileNote = text; fileNoteError = error }
    val exportPick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val done = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(LayoutFile.export().toByteArray(Charsets.UTF_8)) } != null }.getOrDefault(false)
            }
            if (done) note(ctx.getString(R.string.layout_exported), false) else note(ctx.getString(R.string.layout_export_failed), true)
        }
    }
    val importPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            // read at most the limit plus one byte, so a huge file is refused without being loaded
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { s ->
                        val buf = ByteArray(LayoutFile.MAX_BYTES + 1)
                        var n = 0
                        while (n < buf.size) { val r = s.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                        buf.copyOf(n)
                    }
                }.getOrNull()
            }
            pending = null
            when {
                bytes == null -> note(ctx.getString(R.string.layout_err_read), true)
                bytes.size > LayoutFile.MAX_BYTES -> note(ctx.getString(R.string.layout_err_big, (LayoutFile.MAX_BYTES / 1024).toString()), true)
                else -> when (val r = LayoutFile.validate(bytes.toString(Charsets.UTF_8))) {
                    is LayoutCheck.Fail -> note(layoutErrorText(ctx, r.error), true)
                    is LayoutCheck.Ok -> { fileNote = null; pending = r.layout }
                }
            }
        }
    }

    Panel(title = stringResource(R.string.layout_group)) {
        Text(stringResource(R.string.layout_hint_direct), style = MaterialTheme.typography.bodyMedium, color = Spoj.colors.text2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppOutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.layout_reset)) }
            AppOutlinedButton(onClick = { exportPick.launch("proxylink-layout.json") }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.layout_export)) }
            AppOutlinedButton(onClick = { importPick.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.layout_import)) }
        }
        fileNote?.let { StateNote(it, if (fileNoteError) NoteKind.ERROR else NoteKind.EMPTY) }
    }

    pending?.let { p ->
        AppDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.layout_import_title)) },
            text = { Text(stringResource(R.string.layout_import_text)) },
            confirmButton = {
                AppTextButton(onClick = {
                    DashboardLayout.apply(p); DashboardLayout.commit(); pending = null
                    note(ctx.getString(R.string.layout_imported), false)
                }) { Text(stringResource(R.string.layout_import_confirm)) }
            },
            dismissButton = { AppTextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (confirmReset) {
        AppDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.layout_reset)) },
            text = { Text(stringResource(R.string.layout_reset_text)) },
            confirmButton = { AppTextButton(onClick = { DashboardLayout.reset(); confirmReset = false }) { Text(stringResource(R.string.layout_reset_confirm)) } },
            dismissButton = { AppTextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// the message of a refused layout file (the key names the problem, see LayoutFile)
private fun layoutErrorText(ctx: android.content.Context, e: LayoutError): String {
    val a = e.args.toTypedArray()
    return when (e.key) {
        "big" -> ctx.getString(R.string.layout_err_big, *a)
        "key" -> ctx.getString(R.string.layout_err_key, *a)
        "type" -> ctx.getString(R.string.layout_err_type, *a)
        "range" -> ctx.getString(R.string.layout_err_range, *a)
        "action" -> ctx.getString(R.string.layout_err_action, *a)
        "duplicate" -> ctx.getString(R.string.layout_err_dup, *a)
        "empty" -> ctx.getString(R.string.layout_err_empty)
        "version" -> ctx.getString(R.string.layout_err_version)
        else -> ctx.getString(R.string.layout_err_json)
    }
}
