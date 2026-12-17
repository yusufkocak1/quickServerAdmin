package com.quickserveradmin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.quickserveradmin.ui.theme.LocalStatusColors
import com.quickserveradmin.ui.theme.AppStyle
import com.quickserveradmin.ui.theme.LocalAppStyle
import com.quickserveradmin.ui.theme.MatrixGreen
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

enum class Tone { SUCCESS, WARNING, DANGER, NEUTRAL, INFO }

@Composable
fun toneColor(tone: Tone): Color {
    val status = LocalStatusColors.current
    return when (tone) {
        Tone.SUCCESS -> status.success
        Tone.WARNING -> status.warning
        Tone.DANGER -> status.danger
        Tone.NEUTRAL -> status.neutral
        Tone.INFO -> status.info
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalAppStyle.current
    val colors = CardDefaults.cardColors(
        containerColor = when (style) {
            AppStyle.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surfaceContainerLowest
        },
    )
    val border = when {
        style == AppStyle.MATRIX -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
        style == AppStyle.MIDNIGHT -> null
        style.outlinedCards -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        else -> null
    }
    val elevation = CardDefaults.cardElevation(defaultElevation = if (style == AppStyle.VIVID) 1.dp else 0.dp)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, colors = colors, border = border, elevation = elevation, shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Card(modifier = modifier, colors = colors, border = border, elevation = elevation, shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val style = LocalAppStyle.current
    val scheme = MaterialTheme.colorScheme
    val background = when (style) {
        AppStyle.VIVID -> Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF7C3AED), Color(0xFFDB2777)))
        AppStyle.MIDNIGHT -> Brush.linearGradient(listOf(com.quickserveradmin.ui.theme.GraphiteCard, com.quickserveradmin.ui.theme.GraphiteCard))
        AppStyle.MATRIX -> Brush.verticalGradient(listOf(Color(0xFF001A08), Color.Black))
        AppStyle.MATERIAL_YOU -> Brush.linearGradient(listOf(scheme.primaryContainer, scheme.secondaryContainer))
        AppStyle.CORPORATE -> Brush.linearGradient(listOf(scheme.surfaceContainerLowest, scheme.surfaceContainerLowest))
    }
    val contentColor = when (style) {
        AppStyle.VIVID -> Color.White
        AppStyle.MIDNIGHT -> scheme.onSurface
        AppStyle.MATRIX -> MatrixGreen
        AppStyle.MATERIAL_YOU -> scheme.onPrimaryContainer
        AppStyle.CORPORATE -> scheme.onSurface
    }
    Box(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(background)
            .then(
                when (style) {
                    AppStyle.CORPORATE -> Modifier.border(1.dp, scheme.outlineVariant, MaterialTheme.shapes.large)
                    AppStyle.MATRIX -> Modifier.border(1.dp, MatrixGreen.copy(alpha = 0.6f), MaterialTheme.shapes.large)
                    else -> Modifier
                },
            ),
    ) {
        if (style == AppStyle.MATRIX) MatrixRain(Modifier.matchParentSize())
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Column(Modifier.padding(20.dp), content = content)
        }
    }
}

@Composable
fun RingGauge(
    fraction: Float,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    size: Dp = 84.dp,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = Stroke(width = this.size.minDimension * 0.11f, cap = StrokeCap.Round)
                val inset = stroke.width / 2
                val arcSize = Size(this.size.width - stroke.width, this.size.height - stroke.width)
                drawArc(trackColor, startAngle = 135f, sweepAngle = 270f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = stroke)
                drawArc(color, startAngle = 135f, sweepAngle = 270f * clamped, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = stroke)
            }
            Text("${(clamped * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.labelSmall, color = LocalContentColor.current.copy(alpha = 0.7f))
    }
}

@Composable
fun StatusDot(tone: Tone, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(toneColor(tone)))
}

@Composable
fun StatusPill(text: String, tone: Tone, modifier: Modifier = Modifier) {
    val color = toneColor(tone)
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.12f),
        contentColor = color,
        shape = CircleShape,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall.let {
                if (LocalAppStyle.current == AppStyle.MIDNIGHT) it.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.4f, androidx.compose.ui.unit.TextUnitType.Sp)) else it
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary, size: Dp = 40.dp) {
    val style = LocalAppStyle.current
    val background = when (style) {
        AppStyle.VIVID -> Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.75f)))
        AppStyle.MIDNIGHT -> Brush.linearGradient(listOf(com.quickserveradmin.ui.theme.GraphiteTile, com.quickserveradmin.ui.theme.GraphiteTile))
        AppStyle.MATRIX -> Brush.linearGradient(listOf(Color(0xFF00280C), Color(0xFF00280C)))
        AppStyle.MATERIAL_YOU -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondaryContainer))
        AppStyle.CORPORATE -> Brush.linearGradient(listOf(tint.copy(alpha = 0.10f), tint.copy(alpha = 0.10f)))
    }
    val iconTint = when (style) {
        AppStyle.VIVID -> Color.White
        AppStyle.MIDNIGHT -> com.quickserveradmin.ui.theme.GraphiteText
        AppStyle.MATRIX -> MatrixGreen
        AppStyle.MATERIAL_YOU -> MaterialTheme.colorScheme.onSecondaryContainer
        AppStyle.CORPORATE -> tint
    }
    Box(
        modifier.size(size).clip(if (style.outlinedCards) MaterialTheme.shapes.medium else MaterialTheme.shapes.small).background(background)
            .then(if (style == AppStyle.MATRIX) Modifier.border(1.dp, MatrixGreen.copy(alpha = 0.5f), MaterialTheme.shapes.medium) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun InitialsBadge(text: String, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val initials = text.split(' ', '-', '_', '.').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
        .ifEmpty { "?" }
    val style = LocalAppStyle.current
    val palette = listOf(Color(0xFF4F46E5), Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFDB2777), Color(0xFF7C3AED))
    val accent = palette[Math.floorMod(text.hashCode(), palette.size)]
    val background = when {
        style.coloredAccents -> Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.7f)))
        else -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primaryContainer))
    }
    Box(
        modifier.size(size).clip(if (style.outlinedCards) MaterialTheme.shapes.medium else CircleShape).background(background)
            .then(if (style == AppStyle.MATRIX) Modifier.border(1.dp, MatrixGreen.copy(alpha = 0.5f), MaterialTheme.shapes.medium) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials,
            style = MaterialTheme.typography.titleMedium,
            color = when {
                style.coloredAccents -> Color.White
                style == AppStyle.MATRIX -> MatrixGreen
                else -> MaterialTheme.colorScheme.onPrimaryContainer
            },
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(icon, size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

@Composable
fun KeyValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun MatrixRain(modifier: Modifier = Modifier, seed: Int = 7) {
    val glyphs = "ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾄ0123456789ABCDEF".toCharArray()
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
    Canvas(modifier) {
        val random = java.util.Random(seed.toLong())
        val column = 14.dp.toPx()
        val row = 14.dp.toPx()
        var x = 4.dp.toPx()
        while (x < size.width) {
            val head = random.nextInt((size.height / row).toInt() + 6)
            val length = 4 + random.nextInt(9)
            for (i in 0 until length) {
                val y = (head - i) * row
                if (y < -row || y > size.height) continue
                val alpha = if (i == 0) 0.26f else 0.13f * (1f - i.toFloat() / length)
                drawText(
                    measurer,
                    glyphs[random.nextInt(glyphs.size)].toString(),
                    topLeft = Offset(x, y),
                    style = style.copy(color = (if (i == 0) Color(0xFFCCFFD8) else MatrixGreen).copy(alpha = alpha)),
                )
            }
            x += column
        }
    }
}
