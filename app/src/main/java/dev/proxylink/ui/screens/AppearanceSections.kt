package dev.proxylink.ui.screens

import dev.proxylink.ui.theme.Spoj
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.selectableGroup
import dev.proxylink.ui.theme.AccentStore
import dev.proxylink.ui.theme.AccentMode
import dev.proxylink.ui.theme.AccentColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.Widgets
import dev.proxylink.core.LauncherIcon
import dev.proxylink.core.Link
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.*

// settings > appearance: one page, no subpages. theme, dark / light / system, font, interface look and the app icon.
// everything here changes only the look; devices, history and security settings are never touched

private fun syncIcon(ctx: android.content.Context) = LauncherIcon.apply(ctx, Link.prefs.paletteIcon, Link.prefs.palette)

@Composable
fun AppearanceSection(onBack: () -> Unit) {
    val ctx = LocalContext.current
    SubScreen(stringResource(R.string.title_appearance), onBack) {
        // v3.0.0: two themes (brand, black and white) and the mode. nothing else: no fonts, corners, density, backgrounds or icon switching
        val themes = Palettes.all
        Panel {
            SegmentedChoice(
                stringResource(R.string.set_theme_title),
                listOf(stringResource(R.string.set_theme_brand), stringResource(R.string.set_theme_mono)),
                themes.indexOfFirst { it.name == PaletteStore.current.name }.coerceAtLeast(0),
            ) { i -> val p = themes[i]; PaletteStore.select(p); Link.prefs.palette = p.name; Widgets.updateAll(ctx) }
            val modes = listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM)
            SegmentedChoice(
                stringResource(R.string.set_mode_title),
                listOf(stringResource(R.string.set_mode_dark), stringResource(R.string.set_mode_light), stringResource(R.string.set_mode_system)),
                modes.indexOf(PaletteStore.mode).coerceAtLeast(0),
            ) { i -> val m = modes[i]; PaletteStore.selectMode(m); Link.prefs.themeMode = m.key; Widgets.updateAll(ctx) }
        }
        // the accent exists only in the black-and-white theme: none (default), by the state of the link, or one chosen color. red is not offered
        if (PaletteStore.current.name == "mono") {
            Panel {
                val accentModes = AccentMode.entries
                SegmentedChoice(
                    stringResource(R.string.set_accent_title),
                    listOf(stringResource(R.string.set_accent_none), stringResource(R.string.set_accent_state), stringResource(R.string.set_accent_color)),
                    accentModes.indexOf(AccentStore.mode).coerceAtLeast(0),
                ) { i -> AccentStore.select(accentModes[i], Link.prefs) }
                if (AccentStore.mode == AccentMode.COLOR) AccentColorRow()
            }
        }
    }
}

@Composable
fun ThemePreview(palette: Palette, dark: Boolean) {
    val v = palette.variant(dark)
    MaterialTheme(colorScheme = v.scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalLogoColors provides LogoColors(v.logoTile, v.logoLine, v.logoBar)) {
            Surface(color = MaterialTheme.colorScheme.background, shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) { MiniPreview() }
        }
    }
}

// logo, a panel with text, two button shapes and an error line, in the theme that is in use
@Composable
private fun MiniPreview() {
    val desc = stringResource(R.string.preview_desc)
    Column(
        Modifier.padding(12.dp).clearAndSetSemantics { contentDescription = desc },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProxyLogo(size = 28.dp)
            Column {
                Text("ProxyLink", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(stringResource(R.string.preview_status), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(UiStore.density.pad.dp)) {
                Text(stringResource(R.string.preview_panel), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("192.168.0.12  a1b2c3", style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(color = MaterialTheme.colorScheme.primary, shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.preview_send), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
            }
            Surface(color = androidx.compose.ui.graphics.Color.Transparent, shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Text(stringResource(R.string.cancel), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
            Text(stringResource(R.string.preview_error), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}


// the four colors of the accent as round swatches; the chosen one has a ring. the name of each is its description for the screen reader
@Composable
private fun AccentColorRow() {
    val names = mapOf(
        AccentColor.GREEN to stringResource(R.string.set_color_green), AccentColor.ORANGE to stringResource(R.string.set_color_orange),
        AccentColor.BLUE to stringResource(R.string.set_color_blue), AccentColor.PURPLE to stringResource(R.string.set_color_purple),
    )
    val s = Spoj.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AccentColor.entries.forEach { c ->
            val on = AccentStore.color == c
            // the touch target is 48 dp, the swatch inside it 40 dp
            Box(
                Modifier.size(48.dp)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { AccentStore.select(c, Link.prefs) })
                    .semantics { contentDescription = names.getValue(c) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(c.color, CircleShape)
                        .border(if (on) 2.dp else 0.5.dp, if (on) s.text else s.outlineStrong, CircleShape),
                )
            }
        }
    }
}
