package dev.proxylink

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import dev.proxylink.core.Link
import dev.proxylink.core.NearbyShare
import dev.proxylink.core.Notifier

// the reception from devices nearby (docs/nearby.md, point 3): runs only while the person switched it on, always with the notification
// "receiving nearby is on" and a button to turn it off. the phone only advertises a random id that changes every 15 minutes; nothing is shown or
// received without the person accepting a request
class NearbyService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Link.init(this)
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CH, getString(R.string.ch_nearby), NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Link.prefs.nearbyReceive = false
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(ID, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        // bluetooth off or advertising impossible: the service ends and the person is not told it is receiving
        if (!NearbyShare.startReceiving(this)) { stopSelf(); return START_NOT_STICKY }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        NearbyShare.stopReceiving()
        running = false
        super.onDestroy()
    }

    private fun build(): Notification {
        running = true
        val stop = PendingIntent.getService(this, 0, Intent(this, NearbyService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.nearby_recv_on))
            .setOngoing(true)
            .setContentIntent(Notifier.openApp(this))
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), getString(R.string.nearby_recv_off), stop).build())
            .build()
    }

    companion object {
        @Volatile var running = false
            private set
        private const val CH = "nearby"
        private const val ID = 4
        private const val ACTION_STOP = "dev.proxylink.NEARBY_STOP"

        // only from a screen the person is looking at (a foreground service may not start from the background)
        fun start(ctx: Context) { ctx.startForegroundService(Intent(ctx, NearbyService::class.java)) }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, NearbyService::class.java)) }
    }
}
