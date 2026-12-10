package dev.proxylink.ui.screens

import android.app.Activity
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.proxylink.R
import dev.proxylink.core.Link
import dev.proxylink.core.LinkState
import dev.proxylink.core.MediaControl
import dev.proxylink.core.NowPlaying
import dev.proxylink.core.PcAudio
import dev.proxylink.core.ScreenShare
import dev.proxylink.ui.components.*
import dev.proxylink.ui.theme.Spoj

// Settings > Music on the pc: only the switch and the state. the music itself is controlled in the system media player (lock screen, notification
// panel), which appears while something plays on the pc; there are no player buttons in the app
@Composable
fun MusicSection(onBack: () -> Unit) {
    var on by remember { mutableStateOf(Link.prefs.musicControl) }
    SubScreen(stringResource(R.string.title_music), onBack) {
        Panel {
            SwitchRow(stringResource(R.string.music_switch), on) { on = it; Link.prefs.musicControl = it; NowPlaying.sync() }
        }
        // the explicit permission to play the sound of the pc in this phone; without it the Sound tile cannot start anything
        var audio by remember { mutableStateOf(Link.prefs.audioStream) }
        Panel {
            SwitchRow(stringResource(R.string.audio_switch), audio) {
                audio = it; Link.prefs.audioStream = it
                if (!it) PcAudio.stop()
            }
        }
        if (on) {
            val why = MediaControl.unavailable
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StatusIcon(StatusKind.INFO, size = 20.dp); Spacer(Modifier.width(8.dp))
                Text(stringResource(why ?: R.string.music_hint_system), style = MaterialTheme.typography.bodyMedium, color = Spoj.colors.text2)
            }
        }
    }
}

// Settings > Image on the pc: the frame rate of a shared screen (15 or 30). the sharing itself is started on the Sharing tab
@Composable
fun ScreenSection(onBack: () -> Unit) {
    var fps by remember { mutableStateOf(Link.prefs.screenFps) }
    SubScreen(stringResource(R.string.title_screen), onBack) {
        Panel {
            DropdownRow(
                stringResource(R.string.screen_fps), listOf("15", "30").map { stringResource(R.string.screen_fps_value, it) }, if (fps == 15) 0 else 1,
                { fps = if (it == 0) 15 else 30; Link.prefs.screenFps = fps },
                info = stringResource(R.string.screen_fps_info),
            )
        }
        Text(stringResource(R.string.screen_hint), style = MaterialTheme.typography.bodyMedium, color = Spoj.colors.text2)
    }
}
