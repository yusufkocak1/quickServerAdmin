package com.quickserveradmin.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.quickserveradmin.monitor.ContainerSnapshot
import com.quickserveradmin.monitor.HistoryPoint
import com.quickserveradmin.monitor.MonitorState
import com.quickserveradmin.monitor.ServerCheck
import com.quickserveradmin.monitor.ServerStatusWidget
import com.quickserveradmin.monitor.WidgetContent
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class WidgetRenderTest {

    private val now = 1_800_000_000_000L

    private fun history(base: Int, phase: Double) = (0 until 32).map { i ->
        HistoryPoint(now - (32 - i) * 900_000L, true, 30, (base + 18 * sin(i / 3.0 + phase)).toInt().coerceIn(2, 98), 60, 70)
    }

    private val state = MonitorState(
        checks = mapOf(
            "1" to ServerCheck("1", "Prod VDS", now - 120_000, true, 38, diskPercent = 82, memoryPercent = 67, cpuPercent = 21),
            "2" to ServerCheck("2", "Staging", now - 120_000, true, 54, diskPercent = 93, memoryPercent = 41, cpuPercent = 64),
            "3" to ServerCheck("3", "Yedek sunucu", now - 120_000, false),
            "4" to ServerCheck("4", "CI runner", now - 120_000, true, 22, diskPercent = 40, memoryPercent = 35, cpuPercent = 12,
                containers = listOf(ContainerSnapshot("web", "running"))),
        ),
        history = mapOf("1" to history(30, 0.0), "2" to history(60, 1.5), "4" to history(15, 3.0)),
    )

    private val pipelines = MonitorState(
        checks = mapOf(
            "1" to ServerCheck(
                "1", "Prod VDS", now, true,
                jenkins = listOf(
                    com.quickserveradmin.monitor.JenkinsSnapshot("team / api / main", 31, null, timestamp = now - 90_000, building = true),
                    com.quickserveradmin.monitor.JenkinsSnapshot("team / api / feature/login", 4, "FAILURE", timestamp = now - 600_000, durationMillis = 154_000),
                    com.quickserveradmin.monitor.JenkinsSnapshot("deploy-web", 128, "SUCCESS", timestamp = now - 3_600_000, durationMillis = 62_000),
                    com.quickserveradmin.monitor.JenkinsSnapshot("nightly-backup", 77, "SUCCESS", timestamp = now - 30_000_000, durationMillis = 420_000),
                    com.quickserveradmin.monitor.JenkinsSnapshot("e2e-tests", 19, "UNSTABLE", timestamp = now - 7_200_000, durationMillis = 900_000),
                    com.quickserveradmin.monitor.JenkinsSnapshot("cleanup", 3, "ABORTED", timestamp = now - 90_000_000, durationMillis = 5_000),
                ),
            ),
        ),
    )

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun renderPipelines(name: String, size: DpSize, data: MonitorState, palette: com.quickserveradmin.monitor.WidgetPalette): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = GlanceRemoteViews().compose(context, size) { com.quickserveradmin.monitor.PipelinesContent(data, now, palette) }
        save(context, result.remoteViews, size, "pipelines_$name")
    }

    @Test
    fun pipelinesMedium() = renderPipelines("medium", ServerStatusWidget.MEDIUM, pipelines, com.quickserveradmin.monitor.WidgetPalette.VIVID)

    @Test
    fun pipelinesLarge() = renderPipelines("large", ServerStatusWidget.LARGE, pipelines, com.quickserveradmin.monitor.WidgetPalette.VIVID)

    @Test
    fun pipelinesMidnight() = renderPipelines("midnight_large", ServerStatusWidget.LARGE, pipelines, com.quickserveradmin.monitor.WidgetPalette.MIDNIGHT)

    @Test
    fun pipelinesMatrix() = renderPipelines("matrix_large", ServerStatusWidget.LARGE, pipelines, com.quickserveradmin.monitor.WidgetPalette.MATRIX)

    @Test
    fun pipelinesEmpty() = renderPipelines("empty", ServerStatusWidget.MEDIUM, MonitorState(), com.quickserveradmin.monitor.WidgetPalette.VIVID)

    private fun save(context: Context, remoteViews: android.widget.RemoteViews, size: DpSize, name: String) {
        val view = remoteViews.apply(context, FrameLayout(context))
        val density = context.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { drawColor(0xFF2A2D36.toInt()) }.also { view.draw(it) }
        val dir = File(System.getProperty("roborazzi.output.dir") ?: "build/widget").apply { mkdirs() }
        File(dir, "widget_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun render(
        name: String,
        size: DpSize,
        data: MonitorState = state,
        palette: com.quickserveradmin.monitor.WidgetPalette = com.quickserveradmin.monitor.WidgetPalette.VIVID,
    ): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = GlanceRemoteViews().compose(context, size) { WidgetContent(data, now, palette) }
        val view = result.remoteViews.apply(context, FrameLayout(context))
        val density = context.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { drawColor(0xFF2A2D36.toInt()) }.also { view.draw(it) }
        val dir = File(System.getProperty("roborazzi.output.dir") ?: "build/widget").apply { mkdirs() }
        File(dir, "widget_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Unit
    }

    @Test
    fun small() = render("small", ServerStatusWidget.SMALL)

    @Test
    fun medium() = render("medium", ServerStatusWidget.MEDIUM)

    @Test
    fun large() = render("large", ServerStatusWidget.LARGE)

    @Test
    fun midnight() = render("midnight_large", ServerStatusWidget.LARGE, palette = com.quickserveradmin.monitor.WidgetPalette.MIDNIGHT)

    @Test
    fun matrix() = render("matrix_large", ServerStatusWidget.LARGE, palette = com.quickserveradmin.monitor.WidgetPalette.MATRIX)

    @Test
    fun phone4x2() = render("phone_4x2", DpSize(androidx.compose.ui.unit.Dp(300f), androidx.compose.ui.unit.Dp(170f)))

    @Test
    fun phone4x3() = render("phone_4x3", DpSize(androidx.compose.ui.unit.Dp(300f), androidx.compose.ui.unit.Dp(260f)))

    @Test
    fun phone4x4() = render("phone_4x4", DpSize(androidx.compose.ui.unit.Dp(300f), androidx.compose.ui.unit.Dp(350f)))

    @Test
    fun collectingHistory() = render(
        "collecting",
        DpSize(androidx.compose.ui.unit.Dp(300f), androidx.compose.ui.unit.Dp(260f)),
        MonitorState(
            checks = mapOf("1" to ServerCheck("1", "Prod VDS", now, true, 38, diskPercent = 60, memoryPercent = 40, cpuPercent = 12)),
            history = mapOf("1" to listOf(HistoryPoint(now, true, 38, 12, 40, 60))),
        ),
    )

    @Test
    fun pipelinesPhone4x3() = renderPipelines("phone_4x3", DpSize(androidx.compose.ui.unit.Dp(300f), androidx.compose.ui.unit.Dp(260f)), pipelines, com.quickserveradmin.monitor.WidgetPalette.VIVID)

    private fun dp(w: Float, h: Float) = DpSize(androidx.compose.ui.unit.Dp(w), androidx.compose.ui.unit.Dp(h))

    private val single = MonitorState(
        checks = mapOf("1" to ServerCheck("1", "Kocak.net.tr", now, true, 23, diskPercent = 79, memoryPercent = 61, cpuPercent = 16)),
        history = mapOf("1" to history(20, 0.5).takeLast(12)),
    )

    @Test fun grid5x2Single() = render("g5x2_single", dp(360f, 140f), single)
    @Test fun grid5x3Single() = render("g5x3_single", dp(360f, 215f), single)
    @Test fun grid5x4Single() = render("g5x4_single", dp(360f, 290f), single)
    @Test fun grid5x5Single() = render("g5x5_single", dp(360f, 365f), single)
    @Test fun grid3x2() = render("g3x2", dp(215f, 140f))
    @Test fun grid2x2() = render("g2x2", dp(140f, 140f))
    @Test fun grid5x2() = render("g5x2", dp(360f, 140f))
    @Test fun grid5x3() = render("g5x3", dp(360f, 215f))
    @Test fun grid5x4() = render("g5x4", dp(360f, 290f))
    @Test fun pipelines5x2() = renderPipelines("g5x2", dp(360f, 140f), pipelines, com.quickserveradmin.monitor.WidgetPalette.VIVID)
    @Test fun pipelines5x4() = renderPipelines("g5x4", dp(360f, 290f), pipelines, com.quickserveradmin.monitor.WidgetPalette.VIVID)

    @Test
    fun empty() = render("empty", ServerStatusWidget.MEDIUM, MonitorState())

    private fun themed(style: com.quickserveradmin.ui.theme.AppStyle) =
        com.quickserveradmin.monitor.WidgetPalette.forStyle(style, ApplicationProvider.getApplicationContext())

    @Test
    fun corporateLight() = render("corporate_light", dp(360f, 290f), palette = themed(com.quickserveradmin.ui.theme.AppStyle.CORPORATE))

    @Test
    @Config(qualifiers = "+night")
    fun corporateDark() = render("corporate_dark", dp(360f, 290f), palette = themed(com.quickserveradmin.ui.theme.AppStyle.CORPORATE))

    @Test
    fun materialYouLight() = render("you_light", dp(360f, 290f), palette = themed(com.quickserveradmin.ui.theme.AppStyle.MATERIAL_YOU))

    @Test
    @Config(qualifiers = "+night")
    fun materialYouDark() = render("you_dark", dp(360f, 290f), palette = themed(com.quickserveradmin.ui.theme.AppStyle.MATERIAL_YOU))

    @Test
    fun pipelinesCorporateLight() = renderPipelines("corporate_light", dp(360f, 290f), pipelines, themed(com.quickserveradmin.ui.theme.AppStyle.CORPORATE))

    @Test
    @Config(qualifiers = "+night")
    fun pipelinesMaterialYouDark() = renderPipelines("you_dark", dp(360f, 290f), pipelines, themed(com.quickserveradmin.ui.theme.AppStyle.MATERIAL_YOU))

    @Test
    fun pipelinesMaterialYouLight() = renderPipelines("you_light", dp(360f, 290f), pipelines, themed(com.quickserveradmin.ui.theme.AppStyle.MATERIAL_YOU))
}
