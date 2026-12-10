package dev.proxylink.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// the optional features of v3 that can be switched off. a switched-off feature disappears from the navigation and the dashboard, switching it on again
// stays available in settings > functions. the value is kept in Prefs; this object only makes it observable by the UI
object Features {
    var shareEnabled by mutableStateOf(true)
        private set

    // v3.0.0: Sharing is one of the three main tabs and is always shown; an old "switched off" value in Prefs is ignored (it has no switch any more)
    fun load() { shareEnabled = true }

    fun setShare(on: Boolean) {
        Link.prefs.shareEnabled = on
        shareEnabled = on
    }
}
