package com.quickserveradmin.monitor

import android.content.Context
import androidx.compose.ui.graphics.luminance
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

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = (context.applicationContext as QsaApplication).monitorStore
        store.reload()
        val state = store.state.value
        val style = (context.applicationContext as QsaApplication).preferences.style.value
        provideContent { WidgetContent(state, System.currentTimeMillis(), WidgetPalette.forStyle(style, context)) }
    }

    companion object {
        val SMALL = DpSize(160.dp, 110.dp)
        val MEDIUM = DpSize(250.dp, 160.dp)
        val LARGE = DpSize(250.dp, 240.dp)
        val TALL = DpSize(250.dp, 320.dp)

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

data class WidgetPalette(
    val background: Int,
    val card: Int,
    val text: Color,
    val soft: Color,
    val accent: Int,
    val track: Int,
    val label: Int,
    val monospace: Boolean = false,
) {
    companion object {
        val VIVID = WidgetPalette(R.drawable.widget_background, R.drawable.widget_card, Color.White, Color.White.copy(alpha = 0.75f), 0xFFFFFFFF.toInt(), 0x40FFFFFF, 0xCCFFFFFF.toInt())
        val MIDNIGHT = WidgetPalette(R.drawable.widget_background_midnight, R.drawable.widget_card_midnight, Color(0xFFF4F4F5), Color(0xFFA0A3A8), 0xFFF4F4F5.toInt(), 0xFF383B41.toInt(), 0xFFA0A3A8.toInt())
        val MATRIX = WidgetPalette(
            R.drawable.widget_background_matrix, R.drawable.widget_card_matrix, Color(0xFF00FF41), Color(0xFF4FCB6E),
            0xFF00FF41.toInt(), 0x3300FF41, 0xFF4FCB6E.toInt(), monospace = true,
        )

        fun corporate(context: Context) = fromResources(
            context, R.drawable.widget_background_corporate, R.drawable.widget_card_corporate,
            R.color.widget_corporate_text, R.color.widget_corporate_soft, R.color.widget_corporate_accent, R.color.widget_corporate_track,
        )

        fun materialYou(context: Context) = fromResources(
            context, R.drawable.widget_background_you, R.drawable.widget_card_you,
            R.color.widget_you_text, R.color.widget_you_soft, R.color.widget_you_accent, R.color.widget_you_track,
        )

        private fun fromResources(context: Context, background: Int, card: Int, text: Int, soft: Int, accent: Int, track: Int): WidgetPalette {
            val softColor = context.getColor(soft)
            return WidgetPalette(
                background, card, Color(context.getColor(text)), Color(softColor),
                context.getColor(accent), context.getColor(track), softColor,
            )
        }

        fun forStyle(style: com.quickserveradmin.ui.theme.AppStyle, context: Context) = when (style) {
            com.quickserveradmin.ui.theme.AppStyle.MIDNIGHT -> MIDNIGHT
            com.quickserveradmin.ui.theme.AppStyle.MATRIX -> MATRIX
            com.quickserveradmin.ui.theme.AppStyle.CORPORATE -> corporate(context)
            com.quickserveradmin.ui.theme.AppStyle.MATERIAL_YOU -> materialYou(context)
            com.quickserveradmin.ui.theme.AppStyle.VIVID -> VIVID
        }
    }
}

val LocalWidgetPalette = androidx.compose.runtime.staticCompositionLocalOf { WidgetPalette.VIVID }

internal fun WidgetPalette.readable(color: Color): Color {
    if (text.luminance() > 0.5f) return color
    return when (color) {
        Color(WidgetGraphics.GOOD) -> Color(0xFF047857)
        Color(WidgetGraphics.WARN) -> Color(0xFFB45309)
        Color(WidgetGraphics.BAD) -> Color(0xFFB91C1C)
        Color(0xFF60A5FA) -> Color(0xFF1D4ED8)
        Color(0xFF9CA3AF) -> Color(0xFF4B5563)
        else -> color
    }
}

internal val White: ColorProvider
    @Composable get() = ColorProvider(LocalWidgetPalette.current.text)

internal val WhiteSoft: ColorProvider
    @Composable get() = ColorProvider(LocalWidgetPalette.current.soft)

internal val fontFamily: androidx.glance.text.FontFamily?
    @Composable get() = if (LocalWidgetPalette.current.monospace) androidx.glance.text.FontFamily.Monospace else null

@Composable
fun WidgetContent(state: MonitorState, now: Long, palette: WidgetPalette = WidgetPalette.VIVID) {
    androidx.compose.runtime.CompositionLocalProvider(LocalWidgetPalette provides palette) { WidgetBody(state, now) }
}

@Composable
private fun WidgetBody(state: MonitorState, now: Long) {
    val palette = LocalWidgetPalette.current
    val size = LocalSize.current
    val checks = state.checks.values.sortedWith(compareBy({ ServerStatusWidget.severity(it) }, { it.serverName.lowercase() }))
    Column(
        GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(palette.background))
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        val width = size.width.value
        val inner = size.height.value - 24f - 44f - 8f
        val narrow = width < 200f
        val featuredMin = 112f
        val rowSlot = 50f
        val featuredMode = !narrow && inner >= featuredMin
        Header(checks, now, compact = narrow, legend = checks.isNotEmpty() && !featuredMode && width >= 260f && inner >= rowSlot)
        Spacer(GlanceModifier.height(8.dp))
        when {
            checks.isEmpty() -> Text(
                "İzlenen sunucu yok. Sunucu ayarlarından \"Bu sunucuyu izle\"yi aç.",
                style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 12.sp),
            )
            inner < 44f || (narrow && inner < 2 * rowSlot) -> CompactServer(checks.first())
            featuredMode -> {
                val featured = checks.firstOrNull { it.reachable && state.history[it.serverId].orEmpty().size >= 2 } ?: checks.first()
                val others = checks.filter { it != featured }
                val extraRows = minOf(others.size, ((inner - featuredMin) / rowSlot).toInt().coerceAtLeast(0))
                val chartHeight = (inner - extraRows * rowSlot - 86f).coerceIn(26f, 320f)
                ServerCard(featured, state.history[featured.serverId].orEmpty(), chartHeight, widthDp = width - 28f)
                others.take(extraRows).forEach { check ->
                    Spacer(GlanceModifier.height(6.dp))
                    CompactRow(check)
                }
            }
            else -> {
                val rows = (inner / rowSlot).toInt().coerceAtLeast(1)
                checks.take(rows).forEachIndexed { index, check ->
                    if (index > 0) Spacer(GlanceModifier.height(6.dp))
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
            Text("Sunucular", style = TextStyle(fontFamily = fontFamily, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            if (checks.isNotEmpty()) {
                Text(
                    buildString {
                        append("$online/${checks.size} çevrimiçi")
                        if (!compact && newest != null && !legend) append(" · ").append(relative(newest, now))
                    },
                    style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 11.sp),
                    maxLines = 1,
                )
            }
        }
        if (legend) {
            Text("CPU · RAM · Disk", style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 10.sp))
            Spacer(GlanceModifier.width(8.dp))
        }
        Box(
            GlanceModifier.size(32.dp).background(ImageProvider(LocalWidgetPalette.current.card)).cornerRadius(16.dp)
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
internal fun StatusDot(color: Color) {
    Image(
        provider = ImageProvider(R.drawable.widget_dot),
        contentDescription = null,
        colorFilter = ColorFilter.tint(
            ColorProvider(if (LocalWidgetPalette.current.monospace && color == Color(WidgetGraphics.GOOD)) Color(0xFF00FF41) else color),
        ),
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
            .background(ImageProvider(LocalWidgetPalette.current.card))
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color)
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(check.serverName, style = TextStyle(fontFamily = fontFamily, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(status, style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 11.sp), maxLines = 1)
        }
        if (check.reachable) {
            Image(
                provider = ImageProvider(themedRings(context, check, ringDp = 30f, gapDp = 5f, showLabels = false)),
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
            Text(check.serverName, style = TextStyle(fontFamily = fontFamily, color = White, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        }
        Spacer(GlanceModifier.height(6.dp))
        if (check.reachable) {
            Image(
                provider = ImageProvider(themedRings(context, check, ringDp = 38f, gapDp = 8f)),
                contentDescription = status,
            )
        } else {
            Text(status, style = TextStyle(fontFamily = fontFamily, color = ColorProvider(LocalWidgetPalette.current.readable(color)), fontSize = 13.sp, fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun ServerCard(check: ServerCheck, history: List<HistoryPoint>, chartHeightDp: Float, widthDp: Float) {
    val context = LocalContext.current
    val (color, status) = ServerStatusWidget.describe(check)
    Column(
        GlanceModifier
            .fillMaxWidth()
            .background(ImageProvider(LocalWidgetPalette.current.card))
            .cornerRadius(16.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(color)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(check.serverName, style = TextStyle(fontFamily = fontFamily, color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                }
                Spacer(GlanceModifier.height(2.dp))
                Text(status, style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 11.sp), maxLines = 1)
            }
            if (check.reachable) {
                Image(
                    provider = ImageProvider(themedRings(context, check, ringDp = if (widthDp > 300f) 38f else 34f, gapDp = 6f)),
                    contentDescription = "CPU, bellek ve disk kullanımı",
                )
            }
        }
        run {
            val series = history.map { if (it.reachable) it.cpuPercent ?: it.memoryPercent else 0 }
            val points = series.count { it != null }
            Spacer(GlanceModifier.height(6.dp))
            when {
                points >= 2 -> {
                    val top = WidgetGraphics.scaleTop(series)
                    Text(
                        "CPU · son ${history.size} kontrol · ölçek %0–$top",
                        style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 10.sp),
                        maxLines = 1,
                    )
                    Image(
                        provider = ImageProvider(
                            WidgetGraphics.sparkline(context, series, widthDp = widthDp - 24f, heightDp = chartHeightDp, color = LocalWidgetPalette.current.accent, maxValue = top, baselineColor = LocalWidgetPalette.current.track),
                        ),
                        contentDescription = "CPU geçmişi",
                    )
                }
                check.reachable && check.cpuPercent == null -> Text(
                    "CPU verisi yok: sunucu ayarlarında \"Disk ve bellek\" izlemesini aç.",
                    style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 10.sp),
                    maxLines = 2,
                )
                else -> Text(
                    "CPU grafiği için veri toplanıyor · $points/2 kontrol (15 dk'da bir)",
                    style = TextStyle(fontFamily = fontFamily, color = WhiteSoft, fontSize = 10.sp),
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun themedRings(context: Context, check: ServerCheck, ringDp: Float, gapDp: Float, showLabels: Boolean = true): android.graphics.Bitmap {
    val palette = LocalWidgetPalette.current
    return WidgetGraphics.rings(
        context, gauges(check), ringDp, gapDp, showLabels,
        accent = palette.accent, trackColor = palette.track, labelColor = palette.label, monospace = palette.monospace,
    )
}

private fun gauges(check: ServerCheck) = listOf(
    WidgetGraphics.Gauge("CPU", check.cpuPercent),
    WidgetGraphics.Gauge("RAM", check.memoryPercent),
    WidgetGraphics.Gauge("Disk", check.diskPercent),
)

internal fun relative(time: Long, now: Long): String =
    DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MonitorWorker.runNow(context)
    }
}

class ServerStatusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ServerStatusWidget()
}
