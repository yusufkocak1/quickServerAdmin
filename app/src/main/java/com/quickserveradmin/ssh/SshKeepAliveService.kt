package com.quickserveradmin.ssh

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.quickserveradmin.MainActivity
import com.quickserveradmin.QsaApplication
import com.quickserveradmin.R

class SshKeepAliveService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val registry = (application as QsaApplication).connections
        if (intent?.action == ACTION_DISCONNECT_ALL) {
            registry.disconnectAll()
            return START_NOT_STICKY
        }
        val names = registry.names()
        if (names.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = buildNotification(this, names)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (wakeLock == null) {
            wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "QuickServerAdmin:ssh")
                .apply { acquire() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "ssh_sessions"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_DISCONNECT_ALL = "com.quickserveradmin.DISCONNECT_ALL"

        fun createChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL_ID, "Açık SSH bağlantıları", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Uygulama arka plandayken SSH bağlantılarını açık tutar"
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        fun update(context: Context, names: List<String>, running: Boolean) {
            val intent = Intent(context, SshKeepAliveService::class.java)
            when {
                names.isEmpty() -> context.stopService(intent)
                running -> context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(context, names))
                else -> runCatching { ContextCompat.startForegroundService(context, intent) }
            }
        }

        private fun buildNotification(context: Context, names: List<String>): Notification {
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val disconnect = PendingIntent.getService(
                context, 1,
                Intent(context, SshKeepAliveService::class.java).setAction(ACTION_DISCONNECT_ALL),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val title = if (names.size == 1) "${names.single()} sunucusuna bağlı" else "${names.size} sunucuya bağlı"
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(names.joinToString(", "))
                .setContentIntent(open)
                .setOngoing(true)
                .setSilent(true)
                .addAction(0, "Bağlantıları kes", disconnect)
                .build()
        }
    }
}

class ConnectionRegistry(private val context: Context) {

    private class Entry(val name: String, val disconnect: () -> Unit)

    private val active = LinkedHashMap<String, Entry>()
    private var serviceRunning = false

    @Synchronized
    fun register(key: String, name: String, disconnect: () -> Unit) {
        active[key] = Entry(name, disconnect)
        refresh()
    }

    @Synchronized
    fun unregister(key: String) {
        if (active.remove(key) != null) refresh()
    }

    @Synchronized
    fun names(): List<String> = active.values.map { it.name }

    fun disconnectAll() {
        val entries = synchronized(this) { active.values.toList() }
        entries.forEach { it.disconnect() }
    }

    private fun refresh() {
        val names = active.values.map { it.name }
        SshKeepAliveService.update(context, names, serviceRunning)
        serviceRunning = names.isNotEmpty()
    }
}
