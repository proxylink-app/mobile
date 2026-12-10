package dev.proxylink.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.proxylink.core.Prefs

// the looks that go beyond colors: animations, glass, the size of the slider and switch, the background gradient. a theme (built-in or
// imported from json) carries one set of them; every value has a limit (see CustomThemes), so a theme cannot make the app unusable

enum class MotionEasing(val key: String, val curve: Easing) {
    STANDARD("standard", FastOutSlowInEasing), DECELERATE("decelerate", LinearOutSlowInEasing), LINEAR("linear", LinearEasing);

    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } }
}

data class MotionSpec(
    val enabled: Boolean = true,
    val durationMs: Int = 180,        // 60..400
    val pressGrow: Float = 1f,        // 0..1 of the largest press growth (that is itself limited by the gaps)
    val bounce: Float = 0f,           // 0..0.3, softness of the return after a press (0 = no overshoot)
    val easing: MotionEasing = MotionEasing.STANDARD,
)

data class GlassSpec(
    val blurDp: Float = 16f,          // 0..40
    val opacity: Float = 0.5f,        // 0.2..0.95, how much of the surface color covers the blurred background
    val tint: Float = 0.10f,          // 0..0.5, a touch of the accent color
    val border: Float = 1f,           // 0..1 strength of the light edge
    val highlight: Float = 1f,        // 0..1 strength of the sheen
    val quality: GlassQuality = GlassQuality.AUTO,   // the theme can only lower the quality the user chose, never raise it
)

data class ControlsSpec(
    val sliderHeightDp: Float = 32f,  // 24..44
    val sliderTicks: Boolean = true,
    val switchHeightDp: Float = 32f,  // 24..36
)

// a theme may bring colors for the background gradient; null = derived from the accent colors of the theme
data class GradientSpec(
    val angle: Float = 160f,          // 0..360
    val intensity: Float? = null,     // 0.02..0.4; null = the user's setting
    val dark: List<Color>? = null,    // 2 or 3 colors
    val light: List<Color>? = null,
)

data class ThemeEffects(
    val motion: MotionSpec = MotionSpec(),
    val glass: GlassSpec = GlassSpec(),
    val controls: ControlsSpec = ControlsSpec(),
    val gradient: GradientSpec = GradientSpec(),
    // glass_button of schema 2: the glass of the INTERACTIVE level; without its own section it is the same as [glass] (so nothing differs
    // for built-in themes and schema 1 files)
    val glassButton: GlassSpec = glass,
)

object MotionStore {
    var spec by mutableStateOf(MotionSpec()); private set

    // the theme asks for animations, the system setting "remove animations" can always switch them off
    val active: Boolean get() = spec.enabled && UiStore.animations
    val bounce: Float get() = spec.bounce

    fun apply(s: MotionSpec) { spec = s }

    fun <T> tween(): FiniteAnimationSpec<T> = if (active) tween(spec.durationMs, easing = spec.easing.curve) else snap()
}

enum class GlassQuality(val key: String) {
    AUTO("auto"), SIMPLE("simple"), OFF("off");

    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: AUTO }
}

// what is really drawn: REAL = the background behind the surface is blurred; SIMPLE = a translucent surface without any blur (a stand-in,
// and it is called that in the settings); SOLID = a plain surface
enum class GlassMode { REAL, SIMPLE, SOLID }

object GlassStore {
    var quality by mutableStateOf(GlassQuality.AUTO); private set      // the user's choice
    var spec by mutableStateOf(GlassSpec()); private set               // from the theme: glass_frame (the SURFACE and FLOATING levels)
    var buttonSpec by mutableStateOf(GlassSpec()); private set         // from the theme: glass_button (the INTERACTIVE level)
    // blur needs android 12 or newer (always true here), a device that is not low on memory and no battery saver
    var supported by mutableStateOf(true); private set
    // whether the system blurs what is behind a window (dialogs, the share sheet): a setting of the system and of the device
    var windowBlur by mutableStateOf(false); private set

    val mode: GlassMode get() {
        val q = listOf(quality, spec.quality).maxBy { it.ordinal }     // the lower of the two (AUTO < SIMPLE < OFF in "how little")
        return when (q) {
            GlassQuality.OFF -> GlassMode.SOLID
            GlassQuality.SIMPLE -> GlassMode.SIMPLE
            GlassQuality.AUTO -> if (supported) GlassMode.REAL else GlassMode.SIMPLE
        }
    }

    fun selectQuality(q: GlassQuality) { quality = q }
    fun apply(s: GlassSpec, button: GlassSpec = s) { spec = s; buttonSpec = button }

    fun refresh(ctx: Context) {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val pm = ctx.getSystemService(PowerManager::class.java)
        supported = Build.VERSION.SDK_INT >= 31 && !am.isLowRamDevice && !pm.isPowerSaveMode
        windowBlur = Build.VERSION.SDK_INT >= 31 && runCatching { ctx.getSystemService(android.view.WindowManager::class.java).isCrossWindowBlurEnabled }.getOrDefault(false)
    }
}

object ControlsStore {
    var spec by mutableStateOf(ControlsSpec()); private set
    fun apply(s: ControlsSpec) { spec = s }
}

enum class BackgroundType(val key: String) {
    SOLID("solid"), GRADIENT("gradient");

    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: GRADIENT }
}

// which colors of the theme the gradient takes
enum class BackgroundColors(val key: String) {
    THEME("theme"), PRIMARY("primary"), SECONDARY("secondary");

    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: THEME }
}

// the background of the app: one color or a very soft gradient of two or three colors of the theme, with an optional drift that is
// slow and tiny. the user's choices; the theme only brings the colors and the angle
object BackgroundStore {
    // how much of the accent color the gradient may add to the background color. calculated for the two built-in variants (LAB_UI_PODKLADY 4):
    // with the largest value (0.15) the worst stop of the gradient keeps text above 12:1 (dark) / 15:1 (light), the muted text above 8:1 / 5.9:1 and
    // the accent colored text above 9.5:1 / 5.5:1, so there is room left (accent text holds 4.5:1 up to about 0.26 in the light variant)
    val intensities = listOf(0.03f, 0.06f, 0.10f, 0.15f)

    var type by mutableStateOf(BackgroundType.GRADIENT); private set
    var colors by mutableStateOf(BackgroundColors.THEME); private set
    var intensity by mutableIntStateOf(1); private set
    var animate by mutableStateOf(false); private set
    var gradient by mutableStateOf(GradientSpec()); private set       // from the theme

    fun selectType(t: BackgroundType) { type = t }
    fun selectColors(c: BackgroundColors) { colors = c }
    fun selectIntensity(i: Int) { intensity = i.coerceIn(0, intensities.lastIndex) }
    fun selectAnimate(a: Boolean) { animate = a }
    fun apply(g: GradientSpec) { gradient = g }

    fun load(p: Prefs) {
        type = BackgroundType.from(p.bgType); colors = BackgroundColors.from(p.bgColors)
        intensity = p.bgIntensity.coerceIn(0, intensities.lastIndex); animate = p.bgAnimate
        GlassStore.selectQuality(GlassQuality.from(p.glassQuality))
    }
}
