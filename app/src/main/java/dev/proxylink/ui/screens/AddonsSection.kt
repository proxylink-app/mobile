package dev.proxylink.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.Widgets
import dev.proxylink.core.LauncherIcon
import dev.proxylink.core.Link
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// themes imported from a .json file on the phone (a block of settings > appearance and dashboard). the file comes from the system file picker, nothing is downloaded
// and nothing is sent. the file is read only up to a size limit, checked as a whole, and refused with the first reason if anything is wrong
@Composable
fun AddonsBlock() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<ThemeError?>(null) }
    var imported by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<CustomTheme?>(null) }

    fun import(uri: android.net.Uri) {
        error = null; imported = null; working = true
        scope.launch {
            // read at most the limit plus one byte, so a huge file is refused without being loaded
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { s ->
                        val buf = ByteArray(CustomThemes.MAX_BYTES + 1)
                        var n = 0
                        while (n < buf.size) { val r = s.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                        buf.copyOf(n)
                    }
                }.getOrNull()
            }
            working = false
            when {
                bytes == null -> error = ThemeError(R.string.theme_err_read)
                bytes.size > CustomThemes.MAX_BYTES -> error = ThemeError(R.string.theme_err_big, listOf((CustomThemes.MAX_BYTES / 1024).toString()))
                else -> when (val r = CustomThemes.parse(bytes.toString(Charsets.UTF_8), CustomThemes.items.map { it.name } + Palettes.all.map { it.label })) {
                    is ThemeResult.Fail -> error = r.error
                    is ThemeResult.Ok -> { CustomThemes.add(Link.prefs, r.theme); imported = r.theme.name; open = r.theme.id }
                }
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) import(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(UiStore.density.gap.dp)) {
        SectionTitle(stringResource(R.string.addons_themes))
        Panel {
            Text(stringResource(R.string.addons_themes_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            AppButton(onClick = { pick.launch(arrayOf("*/*")) }, enabled = !working) { Text(stringResource(R.string.addons_import)) }
            if (working) StateNote(stringResource(R.string.addons_reading), NoteKind.LOADING)
            error?.let { e -> StateNote(stringResource(e.res, *e.args.toTypedArray()), NoteKind.ERROR) }
            imported?.let { StateNote(stringResource(R.string.addons_imported, it)) }
            Text(stringResource(R.string.addons_format), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }

        if (CustomThemes.items.isEmpty()) StateNote(stringResource(R.string.addons_none))
        CustomThemes.items.toList().forEach { t ->
            val p = remember(t.id) { t.toPalette() }
            val expanded = open == t.id
            val dark = PaletteStore.mode.isDark(androidx.compose.foundation.isSystemInDarkTheme())
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.name, style = MaterialTheme.typography.titleMedium)
                        if (PaletteStore.current.name == p.name) Text(stringResource(R.string.theme_applied), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    val v = p.variant(dark)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(v.scheme.background, v.scheme.surface, v.scheme.primary).forEach { c ->
                            Box(Modifier.size(width = 18.dp, height = 16.dp).background(c, MaterialTheme.shapes.extraSmall).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTextButton(onClick = { open = if (expanded) null else t.id }) { Text(stringResource(if (expanded) R.string.addons_hide_preview else R.string.addons_preview)) }
                    AppTextButton(onClick = { deleting = t }) { Text(stringResource(R.string.delete)) }
                }
                // both variants are shown, whatever mode is in use; the theme itself is chosen in appearance
                AnimatedVisibility(expanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.mode_dark), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ThemePreview(p, true)
                        Text(stringResource(R.string.mode_light), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ThemePreview(p, false)
                        Text(stringResource(R.string.addons_use_in_appearance), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    deleting?.let { t ->
        AppDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.addons_delete_title, t.name)) },
            text = { Text(stringResource(R.string.addons_delete_text)) },
            confirmButton = {
                AppTextButton(onClick = {
                    // the theme in use is replaced by brand first, so the app never points at a theme that is gone
                    if (PaletteStore.current.name == t.paletteName) {
                        PaletteStore.select(Palettes.brand); Link.prefs.palette = Palettes.brand.name
                        Widgets.updateAll(ctx); LauncherIcon.apply(ctx, Link.prefs.paletteIcon, Link.prefs.palette)
                    }
                    CustomThemes.remove(Link.prefs, t.id)
                    if (open == t.id) open = null
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { AppTextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
