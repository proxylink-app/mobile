package dev.proxylink

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.proxylink.core.MediaControl
import dev.proxylink.core.PcMedia

// the buttons of the music notification: they send the same commands as the buttons of the system media player
class PcMediaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PcMedia.ACTION_PREV -> MediaControl.send(MediaControl.Cmd.PREV)
            PcMedia.ACTION_TOGGLE -> MediaControl.send(MediaControl.Cmd.PLAYPAUSE)
            PcMedia.ACTION_NEXT -> MediaControl.send(MediaControl.Cmd.NEXT)
        }
    }
}
