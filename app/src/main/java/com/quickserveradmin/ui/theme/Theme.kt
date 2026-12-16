package com.quickserveradmin.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F4E8C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6F5),
    onPrimaryContainer = Color(0xFF0D2A52),
    secondary = Color(0xFF4A5A70),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E8EF),
    onSecondaryContainer = Color(0xFF1B2533),
    tertiary = Color(0xFF00796B),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF17202B),
    surface = Color(0xFFF5F7FA),
    onSurface = Color(0xFF17202B),
    surfaceVariant = Color(0xFFE6EAF0),
    onSurfaceVariant = Color(0xFF55606E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEFF2F6),
    surfaceContainerHigh = Color(0xFFE9EDF2),
    surfaceContainerHighest = Color(0xFFE3E7ED),
    outline = Color(0xFF8A95A3),
    outlineVariant = Color(0xFFD5DBE3),
    error = Color(0xFFC62828),
    errorContainer = Color(0xFFFBE3E3),
    onErrorContainer = Color(0xFF5F1010),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DBEF0),
    onPrimary = Color(0xFF0B2547),
    primaryContainer = Color(0xFF1F3F6B),
    onPrimaryContainer = Color(0xFFDCE6F5),
    secondary = Color(0xFFB4C0D0),
    onSecondary = Color(0xFF1E2938),
    secondaryContainer = Color(0xFF2C3746),
    onSecondaryContainer = Color(0xFFDDE4EE),
    tertiary = Color(0xFF6CC5B8),
    background = Color(0xFF0F1318),
    onBackground = Color(0xFFE3E8EF),
    surface = Color(0xFF0F1318),
    onSurface = Color(0xFFE3E8EF),
    surfaceVariant = Color(0xFF232B36),
    onSurfaceVariant = Color(0xFFA9B4C2),
    surfaceContainerLowest = Color(0xFF161C24),
    surfaceContainerLow = Color(0xFF151A21),
    surfaceContainer = Color(0xFF19202A),
    surfaceContainerHigh = Color(0xFF1F2731),
    surfaceContainerHighest = Color(0xFF26303B),
    outline = Color(0xFF6E7986),
    outlineVariant = Color(0xFF2E3844),
    error = Color(0xFFF2A7A7),
    errorContainer = Color(0xFF5A1D1D),
    onErrorContainer = Color(0xFFFBE3E3),
)

@Immutable
data class StatusColors(val success: Color, val warning: Color, val danger: Color, val neutral: Color, val info: Color)

private val LightStatus = StatusColors(
    success = Color(0xFF2E7D32),
    warning = Color(0xFFB26A00),
    danger = Color(0xFFC62828),
    neutral = Color(0xFF8A95A3),
    info = Color(0xFF1F6FD1),
)

private val DarkStatus = StatusColors(
    success = Color(0xFF6CC27A),
    warning = Color(0xFFF0B454),
    danger = Color(0xFFF08A8A),
    neutral = Color(0xFF7F8A97),
    info = Color(0xFF7DB1F5),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val Base = Typography()

private val AppTypography = Typography(
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = Base.labelMedium.copy(fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

@Composable
fun QsaTheme(darkOverride: Boolean? = null, content: @Composable () -> Unit) {
    val dark = darkOverride ?: isSystemInDarkTheme()
    androidx.compose.runtime.CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
