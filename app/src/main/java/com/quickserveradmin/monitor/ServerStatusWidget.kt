package com.quickserveradmin.monitor

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.quickserveradmin.MainActivity
import com.quickserveradmin.QsaApplication
import com.quickserveradmin.R

class ServerStatusWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = (context.applicationContext as QsaApplication).monitorStore
        store.reload()
        val checks = store.state.value.checks.values.sortedBy { it.serverName.lowercase() }
        provideContent { GlanceTheme { WidgetContent(checks) } }
    }

    @Composable
    private fun WidgetContent(checks: List<ServerCheck>) {
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp).padding(14.dp),
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Sunucular",
                    style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GlanceTheme.colors.onSurface),
                    modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
                )
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh),
                    contentDescription = "Şimdi kontrol et",
                    modifier = GlanceModifier.size(22.dp).clickable(actionRunCallback<RefreshAction>()),
                )
            }
            Spacer(GlanceModifier.size(8.dp))
            if (checks.isEmpty()) {
                Text(
                    "İzlenen sunucu yok. Sunucu ayarlarından izlemeyi aç.",
                    style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant),
                )
            } else {
                LazyColumn {
                    items(checks, itemId = { it.serverId.hashCode().toLong() }) { check -> CheckRow(check) }
                }
            }
        }
    }

    @Composable
    private fun CheckRow(check: ServerCheck) {
        val (color, status) = describe(check)
        Row(
            GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(GlanceModifier.size(10.dp).cornerRadius(5.dp).background(ColorProvider(color, color))) {}
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(check.serverName, style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, color = GlanceTheme.colors.onSurface), maxLines = 1)
                Text(status, style = TextStyle(fontSize = 11.sp, color = GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
            }
            Text(
                DateUtils.getRelativeTimeSpanString(check.checkedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                style = TextStyle(fontSize = 10.sp, color = GlanceTheme.colors.onSurfaceVariant),
            )
        }
    }

    companion object {
        fun describe(check: ServerCheck): Pair<Color, String> {
            val stopped = check.containers.orEmpty().count { it.state == "exited" || it.state == "dead" || it.state == "restarting" }
            val failedBuilds = check.jenkins.orEmpty().count { it.result == "FAILURE" }
            return when {
                !check.reachable -> Color(0xFFDC2626) to "Erişilemiyor"
                (check.diskPercent ?: 0) >= 90 -> Color(0xFFF59E0B) to "Disk %${check.diskPercent}"
                stopped > 0 -> Color(0xFFF59E0B) to "$stopped konteyner sorunlu"
                failedBuilds > 0 -> Color(0xFFF59E0B) to "$failedBuilds başarısız build"
                else -> Color(0xFF10B981) to buildString {
                    append("Çevrimiçi")
                    check.latencyMillis?.let { append(" · $it ms") }
                    check.diskPercent?.let { append(" · disk %$it") }
                }
            }
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MonitorWorker.runNow(context)
    }
}

class ServerStatusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ServerStatusWidget()
}
