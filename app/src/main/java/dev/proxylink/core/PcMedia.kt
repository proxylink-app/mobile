package dev.proxylink.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import dev.proxylink.PcMediaReceiver
import dev.proxylink.R
import dev.proxylink.ui.theme.SpojBuiltIn
import androidx.compose.ui.graphics.toArgb

// the system media player (lock screen, notification panel) for the music that plays on the pc: a MediaSession with the title, the artist, the cover
// and the buttons previous, play / pause, next. the buttons press the media keys on the pc (MediaControl); the state shown is only what the pc
// reported (media.now), a press does not change it by itself. the player exists only while something plays on the pc and the control is on
object PcMedia {
    private const val CH = "pcmusic"
    private const val ID = 8
    const val ACTION_PREV = "dev.proxylink.MEDIA_PREV"
    const val ACTION_TOGGLE = "dev.proxylink.MEDIA_TOGGLE"
    const val ACTION_NEXT = "dev.proxylink.MEDIA_NEXT"

    private var session: MediaSession? = null
    private var playing = false
    private var fallback: Bitmap? = null

    private fun open(ctx: Context): MediaSession {
        session?.let { return it }
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CH, ctx.getString(R.string.ch_music), NotificationManager.IMPORTANCE_LOW))
        val s = MediaSession(ctx, "ProxyLinkPc")
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { if (!playing) MediaControl.send(MediaControl.Cmd.PLAYPAUSE) }
            override fun onPause() { if (playing) MediaControl.send(MediaControl.Cmd.PLAYPAUSE) }
            override fun onSkipToNext() { MediaControl.send(MediaControl.Cmd.NEXT) }
            override fun onSkipToPrevious() { MediaControl.send(MediaControl.Cmd.PREV) }
        })
        session = s
        return s
    }

    fun show(ctx: Context, info: NowPlaying.Info, art: Bitmap?) {
        val s = open(ctx)
        playing = info.playing
        val cover = art ?: fallbackCover(ctx)
        s.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, info.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, info.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, info.album)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover)
                .build(),
        )
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS,
                )
                .setState(if (info.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (info.playing) 1f else 0f)
                .build(),
        )
        s.isActive = true
        val b = Notification.Builder(ctx, CH)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(info.title)
            .setContentText(info.artist.ifBlank { info.album })
            .setLargeIcon(cover)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setOngoing(info.playing)
            .setContentIntent(Notifier.openApp(ctx))
            .addAction(action(ctx, android.R.drawable.ic_media_previous, R.string.music_cmd_prev, ACTION_PREV))
            .addAction(
                if (info.playing) action(ctx, android.R.drawable.ic_media_pause, R.string.music_cmd_playpause, ACTION_TOGGLE)
                else action(ctx, android.R.drawable.ic_media_play, R.string.music_cmd_playpause, ACTION_TOGGLE),
            )
            .addAction(action(ctx, android.R.drawable.ic_media_next, R.string.music_cmd_next, ACTION_NEXT))
            .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(0, 1, 2))
        Notifier.secure(ctx, b, CH, ctx.getString(R.string.music_generic))
        ctx.getSystemService(NotificationManager::class.java).notify(ID, b.build())
    }

    fun clear(ctx: Context) {
        val s = session ?: return
        session = null
        playing = false
        try { s.isActive = false; s.release() } catch (_: Exception) {}
        ctx.getSystemService(NotificationManager::class.java).cancel(ID)
    }

    private fun action(ctx: Context, icon: Int, label: Int, action: String): Notification.Action =
        Notification.Action.Builder(
            Icon.createWithResource(ctx, icon), ctx.getString(label),
            PendingIntent.getBroadcast(ctx, action.hashCode(), Intent(ctx, PcMediaReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        ).build()

    // no cover from the pc (or a bad one): a calm plate with a note in the colors of the app, never a broken picture
    private fun fallbackCover(ctx: Context): Bitmap {
        fallback?.let { return it }
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = SpojBuiltIn.dark.plate.toArgb()
        c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 96f, 96f, p)
        ctx.getDrawable(R.drawable.ic_cover_note)?.mutate()?.let { d ->
            d.setTint(SpojBuiltIn.dark.onPlate.toArgb())
            val inset = (size * 0.22f).toInt()
            d.setBounds(inset, inset, size - inset, size - inset)
            d.draw(c)
        }
        fallback = bmp
        return bmp
    }
}
