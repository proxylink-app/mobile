package dev.proxylink

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import dev.proxylink.core.AuthPurpose
import dev.proxylink.core.Biometrics
import dev.proxylink.core.Capabilities
import dev.proxylink.core.Feature
import dev.proxylink.core.Link
import dev.proxylink.core.LinkState

// opened by the file and photo actions of the widget. it only opens the system picker: what is sent is what the user picks,
// nothing is sent without that choice. without a connection the picker is not opened at all
class WidgetSendActivity : FragmentActivity() {
    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        // sendFile is false when a chosen file could not be opened; the message says only what really started
        val started = uris.count { u ->
            runCatching { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            Link.sendFile(u)
        }
        finishWith(uris, started)
    }
    private val pickPhotos = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        uris.forEach { Link.sendImage(it) }
        finishWith(uris, uris.size)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Link.init(this)
        val msg = when {
            Link.state != LinkState.CONNECTED -> R.string.toast_not_connected
            !Capabilities.supports(Feature.FILES) -> R.string.toast_files_unavailable
            else -> null
        }
        if (msg != null) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); finish(); return }
        // the process has to stay alive while the transfer runs after this window is gone
        runCatching { startForegroundService(Intent(this, LinkService::class.java)) }
        // verification before sending, when the user switched it on (nothing is picked or sent before it)
        Biometrics.guard(
            this, AuthPurpose.SEND,
            onUnavailable = { Toast.makeText(this, R.string.auth_unavailable_toast, Toast.LENGTH_LONG).show(); finish() },
            onDenied = { finish() },
        ) {
            if (intent.getStringExtra(KIND) == "image") {
                pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } else {
                pickFiles.launch(arrayOf("*/*"))
            }
        }
    }

    private fun finishWith(uris: List<Uri>, started: Int) {
        if (uris.isNotEmpty()) {
            val text = when {
                started == 0 -> getString(R.string.share_open_failed)
                started < uris.size -> getString(R.string.share_open_partial, uris.size - started, Link.pcName)
                else -> getString(R.string.toast_widget_sent)
            }
            Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        }
        finish()
    }

    companion object { const val KIND = "kind" }
}
