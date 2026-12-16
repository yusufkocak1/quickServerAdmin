package com.quickserveradmin.monitor

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.quickserveradmin.MainActivity
import com.quickserveradmin.QsaApplication
import com.quickserveradmin.R

class ServerStatusWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = (context.applicationContext as QsaApplication).monitorStore
        store.reload()
        val state = store.state.value
        provideContent { WidgetContent(state, System.currentTimeMillis()) }
    }

    companion object {
        val SMALL = DpSize(160.dp, 110.dp)
        val MEDIUM = DpSize(260.dp, 180.dp)
        val LARGE = DpSize(300.dp, 320.dp)

        fun describe(check: ServerCheck): Pair<Color, String> {
            val stopped = check.containers.orEmpty().count { it.state == "exited" || it.state == "dead" || it.state == "restarting" }
            val failedBuilds = check.jenkins.orEmpty().count { it.result == "FAILURE" }
            return when {
                !check.reachable -> Color(WidgetGraphics.BAD) to "Erişilemiyor"
                (check.diskPercent ?: 0) >= 90 -> Color(WidgetGraphics.WARN) to "Disk %${check.diskPercent}"
                stopped > 0 -> Color(WidgetGraphics.WARN) to "$stopped konteyner sorunlu"
                failedBuilds > 0 -> Color(WidgetGraphics.WARN) to "$failedBuilds başarısız build"
                else -> Color(WidgetGraphics.GOOD) to buildString {
                    append("Çevrimiçi")
                    check.latencyMillis?.let { append(" · $it ms") }
                }
            }
        }

        fun severity(check: ServerCheck): Int {
            val color = describe(check).first
            return when (color) {
                Color(WidgetGraphics.BAD) -> 0
                Color(WidgetGraphics.WARN) -> 1
                else -> 2
            }
        }
    }
}

private val White = ColorProvider(Color.White)
private val WhiteSoft = ColorProvider(Color.White.copy(alpha = 0.75f))

@Composable
fun WidgetContent(state: MonitorState, now: Long) {
    val size = LocalSize.current
    val checks = state.checks.values.sortedWith(compareBy({ ServerStatusWidget.severity(it) }, { it.serverName.lowercase() }))
    Column(
        GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_background))
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Header(
            checks,
            now,
            compact = size.width < ServerStatusWidget.MEDIUM.width,
            legend = checks.isNotEmpty() && size.width >= ServerStatusWidget.MEDIUM.width && size.height < ServerStatusWidget.LARGE.height,
        )
        Spacer(GlanceModifier.height(8.dp))
        when {
            checks.isEmpty() -> Text(
                "İzlenen sunucu yok. Sunucu ayarlarından \"Bu sunucuyu izle\"yi aç.",
                style = TextStyle(color = WhiteSoft, fontSize = 12.sp),
            )
            size.width < ServerStatusWidget.MEDIUM.width || size.height < ServerStatusWidget.MEDIUM.height ->
                CompactServer(checks.first())
            size.height < ServerStatusWidget.LARGE.height -> {
                checks.take(2).forEachIndexed { index, check ->
                    if (index > 0) Spacer(GlanceModifier.height(6.dp))
                    CompactRow(check)
                }
            }
            else -> {
                val featured = checks.firstOrNull { it.reachable && state.history[it.serverId].orEmpty().size >= 2 } ?: checks.first()
                ServerCard(featured, state.history[featured.serverId].orEmpty(), showChart = true, widthDp = size.width.value - 28f)
                checks.filter { it != featured }.take(2).forEach { check ->
                    Spacer(GlanceModifier.height(6.dp))
                    CompactRow(check)
                }
            }
        }
    }
}

@Composable
private fun Header(checks: List<ServerCheck>, now: Long, compact: Boolean, legend: Boolean) {
    val online = checks.count { it.reachable }
    val newest = checks.maxOfOrNull { it.checkedAt }
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
            Text("Sunucular", style = TextStyle(color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold))
            if (checks.isNotEmpty()) {
                Text(
                    buildString {
                        append("$online/${checks.size} çevrimiçi")
                        if (!compact && newest != null && !legend) append(" · ").append(relative(newest, now))
                    },
                    style = TextStyle(color = WhiteSoft, fontSize = 11.sp),
                    maxLines = 1,
                )
            }
        }
        if (legend) {
            Text("CPU · RAM · Disk", style = TextStyle(color = WhiteSoft, fontSize = 10.sp))
            Spacer(GlanceModifier.width(8.dp))
        }
        Box(
            GlanceModifier.size(32.dp).background(ImageProvider(R.drawable.widget_card)).cornerRadius(16.dp)
                .clickable(actionRunCallback<RefreshAction>()),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = "Şimdi kontrol et",
                colorFilter = ColorFilter.tint(White),
                modifier = GlanceModifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun StatusDot(color: Color) {
    Image(
        provider = ImageProvider(R.drawable.widget_dot),
        contentDescription = null,
        colorFilter = ColorFilter.tint(ColorProvider(color)),
        modifier = GlanceModifier.size(9.dp),
    )
}

@Composable
private fun CompactRow(check: ServerCheck) {
    val context = LocalContext.current
    val (color, status) = ServerStatusWidget.describe(check)
    Row(
        GlanceModifier
            .fillMaxWidth()
            .background(ImageProvider(R.drawable.widget_card))
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color)
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(check.serverName, style = TextStyle(color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(status, style = TextStyle(color = WhiteSoft, fontSize = 11.sp), maxLines = 1)
        }
        if (check.reachable) {
            Image(
                provider = ImageProvider(WidgetGraphics.rings(context, gauges(check), ringDp = 30f, gapDp = 5f, showLabels = false)),
                contentDescription = "CPU, bellek ve disk kullanımı",
            )
        }
    }
}

@Composable
private fun CompactServer(check: ServerCheck) {
    val context = LocalContext.current
    val (color, status) = ServerStatusWidget.describe(check)
    Column(GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(color)
            Spacer(GlanceModifier.width(6.dp))
            Text(check.serverName, style = TextStyle(color = White, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        }
        Spacer(GlanceModifier.height(6.dp))
        if (check.reachable) {
            Image(
                provider = ImageProvider(WidgetGraphics.rings(context, gauges(check), ringDp = 38f, gapDp = 8f)),
                contentDescription = status,
            )
        } else {
            Text(status, style = TextStyle(color = ColorProvider(color), fontSize = 13.sp, fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun ServerCard(check: ServerCheck, history: List<HistoryPoint>, showChart: Boolean, widthDp: Float) {
    val context = LocalContext.current
    val (color, status) = ServerStatusWidget.describe(check)
    Column(
        GlanceModifier
            .fillMaxWidth()
            .background(ImageProvider(R.drawable.widget_card))
            .cornerRadius(16.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(color)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(check.serverName, style = TextStyle(color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                }
                Spacer(GlanceModifier.height(2.dp))
                Text(status, style = TextStyle(color = WhiteSoft, fontSize = 11.sp), maxLines = 1)
            }
            if (check.reachable) {
                Image(
                    provider = ImageProvider(WidgetGraphics.rings(context, gauges(check), ringDp = 34f, gapDp = 6f)),
                    contentDescription = "CPU, bellek ve disk kullanımı",
                )
            }
        }
        if (showChart) {
            val series = history.map { if (it.reachable) it.cpuPercent ?: it.memoryPercent else 0 }
            if (series.count { it != null } >= 2) {
                Spacer(GlanceModifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("CPU · son ${history.size} kontrol", style = TextStyle(color = WhiteSoft, fontSize = 10.sp))
                }
                Image(
                    provider = ImageProvider(WidgetGraphics.sparkline(context, series, widthDp = widthDp - 24f, heightDp = 30f)),
                    contentDescription = "CPU geçmişi",
                )
            }
        }
    }
}

private fun gauges(check: ServerCheck) = listOf(
    WidgetGraphics.Gauge("CPU", check.cpuPercent),
    WidgetGraphics.Gauge("RAM", check.memoryPercent),
    WidgetGraphics.Gauge("Disk", check.diskPercent),
)

private fun relative(time: Long, now: Long): String =
    DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MonitorWorker.runNow(context)
    }
}

class ServerStatusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ServerStatusWidget()
}
