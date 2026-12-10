package dev.proxylink.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.proxylink.core.Prefs

// the accent of the black-and-white theme. it shows only in three small places: the status dot, the progress of a transfer and the active item of the
// navigation; buttons stay black and white. red is never offered (it belongs to errors). other themes do not use any of this
enum class AccentMode(val key: String) {
    NONE("none"),    // the dot is the plain text color (white on dark, black on light)
    STATE("state"),  // green when connected, orange when waiting, grey when nothing is going on
    COLOR("color");  // one color chosen from four

    companion object { fun from(key: String) = entries.firstOrNull { it.key == key } ?: NONE }
}

enum class AccentColor(val key: String, val color: Color) {
    GREEN("green", Color(0xFF22C55E)), ORANGE("orange", Color(0xFFF59E0B)), BLUE("blue", Color(0xFF3B82F6)), PURPLE("purple", Color(0xFFA855F7));

    companion object { fun from(key: String) = entries.firstOrNull { it.key == key } ?: GREEN }
}

// what the link is doing, for the colors that depend on it
enum class DotState { IDLE, WAITING, CONNECTED }

object AccentStore {
    var mode by mutableStateOf(AccentMode.NONE)
        private set
    var color by mutableStateOf(AccentColor.GREEN)
        private set

    private val IdleGrey = Color(0xFF6B7280)
    private val StateGreen = Color(0xFF22C55E)
    private val StateOrange = Color(0xFFF59E0B)

    fun load(prefs: Prefs) { mode = AccentMode.from(prefs.accentMode); color = AccentColor.from(prefs.accentColor) }
    fun select(m: AccentMode, prefs: Prefs) { mode = m; prefs.accentMode = m.key }
    fun select(c: AccentColor, prefs: Prefs) { color = c; prefs.accentColor = c.key }

    private val mono get() = PaletteStore.current.name == "mono"

    // the status dot. brand: grey / amber / green by the state (the brand colors are passed in). mono: by the chosen mode
    fun dot(s: SpojColors, state: DotState, brandWaiting: Color, brandConnected: Color): Color {
        if (!mono) return when (state) { DotState.IDLE -> IdleGrey; DotState.WAITING -> brandWaiting; DotState.CONNECTED -> brandConnected }
        return when (mode) {
            AccentMode.NONE -> s.text
            AccentMode.STATE -> when (state) { DotState.IDLE -> IdleGrey; DotState.WAITING -> StateOrange; DotState.CONNECTED -> StateGreen }
            AccentMode.COLOR -> color.color
        }
    }

    // the progress of a transfer and the active item of the navigation: the color of the theme, or in mono the chosen accent (by state: the given state)
    fun mark(s: SpojColors, base: Color, state: DotState): Color {
        if (!mono) return base
        return when (mode) {
            AccentMode.NONE -> base
            // idle: the plain text color, not the dot grey (#6B7280 is below 4.5:1 as text on the dark surfaces of the theme)
            AccentMode.STATE -> when (state) { DotState.IDLE -> s.text; DotState.WAITING -> StateOrange; DotState.CONNECTED -> StateGreen }
            AccentMode.COLOR -> color.color
        }
    }
}
