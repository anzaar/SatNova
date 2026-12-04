package com.satnova.alpha

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.altaplay.receiver.LauncherActivity

/** Holds the authenticated receiver session while the TV is displaying HDMI. */
class AltaPlayConnectionService : Service() {
    private val notificationId = 40315
    private val channelId = "altaplay_receiver_connection"
    private val main = Handler(Looper.getMainLooper())
    private var attached = false
    @Volatile private var status = "البحث عن Zen 4…"
    private var lastStatus = ""
    private val update = Runnable {
        if (status != lastStatus) {
            lastStatus = status
            try { getSystemService(NotificationManager::class.java).notify(notificationId, notification()) }
            catch (_: Exception) { }
        }
    }
    private val observer = object : Zen4Client.Listener {
        override fun state(connected: Boolean, message: String) {
            status = if (connected) "Zen 4 متصل" else "إعادة البحث عن Zen 4…"
            main.removeCallbacks(update)
            main.postDelayed(update, 500L)
        }
        override fun catalogue(channels: List<ZenChannel>) {}
        override fun playing(channelId: String) {}
        override fun tuneConfirmed(channel: ZenChannel) {}
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channelId, "AltaPlay Receiver", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "الاتصال التلقائي بجهاز Zen 4" })
        val notification = notification()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(notificationId, notification)
        Zen4SessionHub.attach(applicationContext, this, observer)
        attached = true
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, LauncherActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("AltaPlay Receiver").setContentText(status)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        main.removeCallbacks(update)
        if (attached) Zen4SessionHub.detach(this)
        attached = false
        super.onDestroy()
    }
}