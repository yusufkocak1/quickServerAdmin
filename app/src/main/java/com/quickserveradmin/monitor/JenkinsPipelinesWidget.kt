package com.quickserveradmin.monitor

import android.content.Context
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
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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

data class PipelineRow(val server: String, val build: JenkinsSnapshot)

class JenkinsPipelinesWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(ServerStatusWidget.SMALL, ServerStatusWidget.MEDIUM, ServerStatusWidget.LARGE, ServerStatusWidget.TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as QsaApplication
        app.monitorStore.reload()
        val state = app.monitorStore.state.value
        val style = app.preferences.style.value
        provideContent { PipelinesContent(state, System.currentTimeMillis(), WidgetPalette.forStyle(style)) }
    }

    companion object {
        fun rows(state: MonitorState): List<PipelineRow> {
            val rows = state.checks.values.flatMap { check -> check.jenkins.orEmpty().map { PipelineRow(check.serverName, it) } }
            return rows.sortedWith(compareByDescending<PipelineRow> { it.build.building }.thenByDescending { it.build.timestamp })
        }
    }
}

private val RUNNING = Color(0xFF60A5FA)

private fun statusOf(build: JenkinsSnapshot): Pair<Color, String> = when {
    build.building -> RUNNING to "ÇALIŞIYOR"
    build.result == "SUCCESS" -> Color(WidgetGraphics.GOOD) to "BAŞARILI"
    build.result == "FAILURE" -> Color(WidgetGraphics.BAD) to "HATA"
    build.result == "UNSTABLE" -> Color(WidgetGraphics.WARN) to "KARARSIZ"
    build.result == "ABORTED" -> Color(0xFF9CA3AF) to "İPTAL"
    else -> Color(0xFF9CA3AF) to "—"
}

@Composable
fun PipelinesContent(state: MonitorState, now: Long, palette: WidgetPalette = WidgetPalette.VIVID) {
    androidx.compose.runtime.CompositionLocalProvider(LocalWidgetPalette provides palette) { PipelinesBody(state, now) }
}

@Composable
private fun PipelinesBody(state: MonitorState, now: Long) {
    val palette = LocalWidgetPalette.current
    val size = LocalSize.current
    val rows = JenkinsPipelinesWidget.rows(state)
    val multipleServers = rows.map { it.server }.distinct().size > 1
    val limit = when {
        size.height >= ServerStatusWidget.MEDIUM.height -> ((size.height.value - 60f) / 62f).toInt().coerceIn(2, 6)
        else -> 1
    }
    Column(
        GlanceModifier.fillMaxSize().background(ImageProvider(palette.background)).cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                Text("Pipeline'lar", style = TextStyle(fontFamily = fontFamily, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold))
                if (rows.isNotEmpty()) {
                    val failed = rows.count { !it.build.building && it.build.result == "FAILURE" }
                    val running = rows.count { it.build.building }
                    Text(
                        listOfNotNull(
                            "${rows.size} iş",
                            failed.takeIf { it > 0 }?.let { "$it başarısız" },
                            running.takeIf { it > 0 }?.let { "$it çalışıyor" },
                        ).joinToString(" · "),
                        style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 11.sp),
                        maxLines = 1,
                    )
                }
            }
            Box(
                GlanceModifier.size(32.dp).background(ImageProvider(palette.card)).cornerRadius(16.dp)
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
        Spacer(GlanceModifier.height(8.dp))
        if (rows.isEmpty()) {
            Text(
                "Jenkins verisi yok. Jenkins kısayolu olan bir sunucuda \"Bu sunucuyu izle\" ve \"Jenkins\" seçeneklerini aç.",
                style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 12.sp),
            )
            return@Column
        }
        rows.take(limit).forEachIndexed { index, row ->
            if (index > 0) Spacer(GlanceModifier.height(6.dp))
            PipelineCard(row, now, showServer = multipleServers)
        }
    }
}

@Composable
private fun PipelineCard(row: PipelineRow, now: Long, showServer: Boolean) {
    val palette = LocalWidgetPalette.current
    val (color, label) = statusOf(row.build)
    val detail = buildList {
        add("#${row.build.number}")
        if (row.build.timestamp > 0) add(relative(row.build.timestamp, now))
        if (!row.build.building && row.build.durationMillis > 0) add(duration(row.build.durationMillis))
        if (showServer) add(row.server)
    }.joinToString(" · ")
    Row(
        GlanceModifier.fillMaxWidth().background(ImageProvider(palette.card)).cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp).clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color)
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(row.build.job, style = TextStyle(fontFamily = fontFamily, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(detail, style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 11.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.width(6.dp))
        Text(label, style = TextStyle(fontFamily = fontFamily, color = ColorProvider(color), fontSize = 10.sp, fontWeight = FontWeight.Bold))
    }
}

private fun duration(millis: Long): String {
    val seconds = millis / 1000
    return when {
        seconds < 60 -> "$seconds sn"
        seconds < 3600 -> "${seconds / 60} dk ${seconds % 60} sn"
        else -> "${seconds / 3600} sa ${seconds / 60 % 60} dk"
    }
}

class JenkinsPipelinesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = JenkinsPipelinesWidget()
}
