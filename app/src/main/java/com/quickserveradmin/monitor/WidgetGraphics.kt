package com.quickserveradmin.monitor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

object WidgetGraphics {

    const val GOOD = 0xFF34D399.toInt()
    const val WARN = 0xFFFBBF24.toInt()
    const val BAD = 0xFFF87171.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    data class Gauge(val label: String, val percent: Int?)

    fun toneFor(percent: Int?): Int = when {
        percent == null -> WHITE
        percent >= 90 -> BAD
        percent >= 75 -> WARN
        else -> WHITE
    }

    fun rings(
        context: Context,
        gauges: List<Gauge>,
        ringDp: Float,
        gapDp: Float = 10f,
        showLabels: Boolean = true,
        accent: Int = WHITE,
        trackColor: Int = 0x40FFFFFF,
        labelColor: Int = 0xCCFFFFFF.toInt(),
        monospace: Boolean = false,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val ring = ringDp * density
        val gap = gapDp * density
        val labelHeight = if (showLabels) 14f * density else 0f
        val width = (gauges.size * ring + (gauges.size - 1) * gap).toInt().coerceAtLeast(1)
        val height = (ring + labelHeight).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val stroke = ring * 0.12f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = trackColor
        }
        val arc = Paint(track).apply { color = accent }
        val face = if (monospace) Typeface.MONOSPACE else Typeface.DEFAULT
        val value = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textAlign = Paint.Align.CENTER
            textSize = ring * (if (monospace) 0.24f else 0.27f)
            typeface = Typeface.create(face, Typeface.BOLD)
        }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor
            textAlign = Paint.Align.CENTER
            textSize = 10.5f * density
            typeface = Typeface.create(face, Typeface.BOLD)
        }
        gauges.forEachIndexed { index, gauge ->
            val left = index * (ring + gap)
            val rect = RectF(left + stroke, stroke, left + ring - stroke, ring - stroke)
            canvas.drawArc(rect, 135f, 270f, false, track)
            val percent = gauge.percent
            if (percent != null) {
                arc.color = toneFor(percent).takeIf { it != WHITE } ?: accent
                canvas.drawArc(rect, 135f, 270f * percent.coerceIn(0, 100) / 100f, false, arc)
            }
            val text = percent?.let { "$it%" } ?: "–"
            canvas.drawText(text, rect.centerX(), rect.centerY() - (value.descent() + value.ascent()) / 2, value)
            if (showLabels) canvas.drawText(gauge.label, rect.centerX(), ring + labelHeight - 2f * density, label)
        }
        return bitmap
    }

    fun scaleTop(values: List<Int?>): Int {
        val max = values.filterNotNull().maxOrNull() ?: 100
        return listOf(25, 50, 75, 100).first { it >= max * 1.15f || it == 100 }
    }

    fun sparkline(context: Context, values: List<Int?>, widthDp: Float, heightDp: Float, color: Int = WHITE, maxValue: Int = 100, baselineColor: Int = 0x26FFFFFF): Bitmap {
        val density = context.resources.displayMetrics.density
        val width = (widthDp * density).toInt().coerceAtLeast(1)
        val height = (heightDp * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val padding = 3f * density
        val baseline = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = baselineColor; strokeWidth = density }
        canvas.drawLine(0f, height - padding, width.toFloat(), height - padding, baseline)
        val points = values.withIndex().filter { it.value != null }
        if (points.size < 2) return bitmap
        val step = (width - 2 * padding) / (values.size - 1).coerceAtLeast(1)
        fun x(index: Int) = padding + index * step
        fun y(value: Int) = height - padding - (height - 2 * padding) * value.coerceIn(0, maxValue) / maxValue.toFloat()
        val line = Path()
        points.forEachIndexed { i, point ->
            if (i == 0) line.moveTo(x(point.index), y(point.value!!)) else line.lineTo(x(point.index), y(point.value!!))
        }
        val fill = Path(line).apply {
            lineTo(x(points.last().index), height - padding)
            lineTo(x(points.first().index), height - padding)
            close()
        }
        canvas.drawPath(fill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), (color and 0x00FFFFFF) or 0x66000000, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        })
        canvas.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            this.color = color
        })
        val last = points.last()
        canvas.drawCircle(x(last.index), y(last.value!!), 3f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        return bitmap
    }
}
