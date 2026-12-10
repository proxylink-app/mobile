package dev.proxylink

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import dev.proxylink.core.Link
import dev.proxylink.ui.components.IncomingRequestHost
import dev.proxylink.ui.components.ProxyPanelHost
import dev.proxylink.ui.theme.FontStore
import dev.proxylink.ui.theme.PaletteStore
import dev.proxylink.ui.theme.ProxylinkTheme
import dev.proxylink.ui.theme.ShapeStore
import dev.proxylink.ui.theme.Spoj
import dev.proxylink.ui.theme.UiStore

// the full-screen request of an incoming file (v3.0.0). it is opened from the notification (a tap, or by the system on a locked phone) and shows the
// request panel. the screen is turned on only for this window (the manifest) and kept on only while the panel is open, at most 70 s (ProxyPanelHost).
// when the request is gone (answered, expired, or the process was restarted and holds nothing) the activity closes by itself
class RequestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Link.init(this)
        PaletteStore.load(Link.prefs)
        FontStore.load(Link.prefs.font)
        ShapeStore.load(Link.prefs.shape)
        UiStore.load(Link.prefs, this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        setContent {
            ProxylinkTheme {
                val waiting = Link.requests.isNotEmpty()
                LaunchedEffect(waiting) { if (!waiting) finish() }
                Box(Modifier.fillMaxSize().background(Spoj.colors.bg)) {
                    // a sender that is not the paired pc is accepted in the app, where the verification can be shown
                    IncomingRequestHost { _ ->
                        startActivity(Intent(this@RequestActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
                        finish()
                    }
                    ProxyPanelHost()
                }
            }
        }
    }
}
