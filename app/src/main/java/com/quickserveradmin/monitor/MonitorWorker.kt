package com.quickserveradmin.monitor

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.quickserveradmin.MainActivity
import com.quickserveradmin.QsaApplication
import com.quickserveradmin.R
import com.quickserveradmin.data.Server
import java.util.concurrent.TimeUnit

class MonitorWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as QsaApplication
        app.serverRepository.awaitLoaded()
        val monitored = app.serverRepository.servers.value.filter { it.monitoring.enabled }
        val store = app.monitorStore
        for (server in monitored) {
            val current = MonitorCollector.check(server)
            val previous = store.state.value.checks[server.id]
            MonitorRules.evaluate(server.monitoring, previous, current).forEach { notify(applicationContext, it) }
            store.update { it.copy(checks = it.checks + (server.id to current)) }
        }
        val ids = monitored.map { it.id }.toSet()
        store.update { state -> state.copy(checks = state.checks.filterKeys { it in ids }) }
        runCatching { ServerStatusWidget().updateAll(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "server-monitor"
        private const val ONE_TIME = "server-monitor-now"
        const val CHANNEL_ID = "server_alerts"

        fun createChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL_ID, "Sunucu uyarıları", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Erişim, disk, konteyner ve build sorunları"
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        fun sync(context: Context, servers: List<Server>) {
            val workManager = WorkManager.getInstance(context)
            if (servers.none { it.monitoring.enabled }) {
                workManager.cancelUniqueWork(PERIODIC)
                return
            }
            val request = PeriodicWorkRequestBuilder<MonitorWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<MonitorWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.REPLACE, request)
        }

        private fun notify(context: Context, alert: MonitorAlert) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
            ) {
                return
            }
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(alert.title)
                .setContentText(alert.message)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(if (alert.level == AlertLevel.RECOVERED) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
                .build()
            NotificationManagerCompat.from(context).notify((alert.serverId + alert.key).hashCode(), notification)
        }
    }
}
