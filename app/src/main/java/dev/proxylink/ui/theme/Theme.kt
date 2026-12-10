package dev.proxylink.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// the logo has two colors of the brackets (line) and the bar between them (bar, the same as the line unless the theme gives it its own accent)
data class LogoColors(val tile: Color, val line: Color, val bar: Color = line)

// the color of the "connected" state (the accent color unless the theme sets another)
val LocalSuccessColor = staticCompositionLocalOf { Color.Unspecified }

// true inside the screen "about": it keeps the look it had before PROXYglass "Spoj" (type scale, corners, panels, buttons), so that a change
// of the global theme never changes it. read by the shared components that were redesigned (Panel, buttons, SubScreen, glass edges)
val LocalLegacyLook = staticCompositionLocalOf { false }

// draws [content] with the old type scale and corners and tells the shared components to use their old look
@Composable
fun LegacyLook(content: @Composable () -> Unit) {
    val pair = FontStore.current.legacyPair()
    val style = ShapeStore.current
    CompositionLocalProvider(LocalLegacyLook provides true) {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            typography = remember(pair) { legacyTypography(pair.heading, pair.body) },
            shapes = remember(style) { legacyShapes(style) },
            content = content,
        )
    }
}

val LocalLogoColors = staticCompositionLocalOf { LogoColors(Palettes.brand.dark.logoTile, Palettes.brand.dark.logoLine, Palettes.brand.dark.logoBar) }

private fun Context.activity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxylinkTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    // the theme (brand or navy orange) and dark / light / system are two separate settings
    val dark = PaletteStore.mode.isDark(isSystemInDarkTheme())
    val variant = PaletteStore.current.variant(dark)
    val scheme = variant.scheme
    val logo = LogoColors(variant.logoTile, variant.logoLine, variant.logoBar)
    // the named tokens of the final visual spec: fixed for the built-in brand, derived (3.3) for every other theme
    val spoj = variant.spoj ?: remember(scheme, dark) { deriveSpojColors(scheme, dark) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            ctx.activity()?.window?.let { w ->
                // the window behind the app has the color of the theme, so a transition or a dialog never flashes the default one
                // (not for a translucent window like the share sheet: it must keep showing the app behind it)
                val translucent = android.util.TypedValue().let { tv -> view.context.theme.resolveAttribute(android.R.attr.windowIsTranslucent, tv, true) && tv.data != 0 }
                if (!translucent) {
                    w.setBackgroundDrawable(ColorDrawable(scheme.background.toArgb()))
                    // no system scrim behind the navigation bar (it would look like a light strip in the dark theme)
                    w.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }

    // element size scales dp; the font scale is divided by it, so text stays exactly as large as the text size setting says
    val base = LocalDensity.current
    val e = UiStore.size.scale
    val density = remember(base, e, UiStore.textScale) {
        androidx.compose.ui.unit.Density(base.density * e, base.fontScale * (UiStore.textScale / 100f) / e)
    }
    // one ripple for the whole app: the accent color, soft; a button, a tile and a row react the same way
    val ripple = remember(scheme.primary) {
        RippleConfiguration(color = scheme.primary, rippleAlpha = RippleAlpha(draggedAlpha = 0.10f, focusedAlpha = 0.10f, hoveredAlpha = 0.06f, pressedAlpha = 0.12f))
    }
    CompositionLocalProvider(
        LocalLogoColors provides logo, LocalDensity provides density,
        LocalSuccessColor provides variant.success, LocalRippleConfiguration provides ripple, LocalSpoj provides spoj,
    ) {
        val font = FontStore.current
        val typography = remember(font) { font.pair().let { proxyTypography(it.heading, it.body) } }
        val shapes = remember(ShapeStore.current) { proxyShapes(ShapeStore.current) }
        // 8.17: the cursor and the selection handles are accent-ui, the highlighted text accent-ui at 32 %
        val selection = remember(spoj) { androidx.compose.foundation.text.selection.TextSelectionColors(spoj.accentUi, spoj.accentUi.copy(alpha = 0.32f)) }
        CompositionLocalProvider(androidx.compose.foundation.text.selection.LocalTextSelectionColors provides selection) {
            MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes) {
                // text without its own color used the default content color, which is BLACK outside a surface: invisible on the dark theme.
                // every text now starts from the text color of the theme
                CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides spoj.text, content = content)
            }
        }
    }
}
