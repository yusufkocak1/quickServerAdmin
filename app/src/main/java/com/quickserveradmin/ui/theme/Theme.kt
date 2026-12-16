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
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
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

enum class AppStyle(val label: String, val description: String) {
    VIVID("Canlı", "Renkli kartlar, gradyan başlıklar ve halka göstergeler"),
    MIDNIGHT("Gece", "Simsiyah zemin üzerinde canlı renkler (AMOLED dostu)"),
    MATRIX("Matrix", "Siyah zemin, yeşil fosfor, terminal havası"),
    MATERIAL_YOU("Material You", "Duvar kağıdına uyumlu renkler, yumuşak dolgulu kartlar"),
    CORPORATE("Kurumsal", "Sade lacivert, çerçeveli kartlar");

    val alwaysDark: Boolean get() = this == MIDNIGHT || this == MATRIX
    val gradientHero: Boolean get() = this == VIVID
    val coloredAccents: Boolean get() = this == VIVID || this == MIDNIGHT
    val outlinedCards: Boolean get() = this == CORPORATE || this == MATRIX
    val hasHero: Boolean get() = this != CORPORATE
}

val MatrixGreen = Color(0xFF00FF41)

val LocalAppStyle = staticCompositionLocalOf { AppStyle.VIVID }

private val VividLight = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E5FD),
    onPrimaryContainer = Color(0xFF1E1A6B),
    secondary = Color(0xFF7C3AED),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFE7FD),
    onSecondaryContainer = Color(0xFF2E1065),
    tertiary = Color(0xFF0EA5E9),
    background = Color(0xFFF4F5FA),
    onBackground = Color(0xFF111427),
    surface = Color(0xFFF4F5FA),
    onSurface = Color(0xFF111427),
    surfaceVariant = Color(0xFFE7E8F2),
    onSurfaceVariant = Color(0xFF5B5F78),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFBFE),
    surfaceContainer = Color(0xFFEEEFF7),
    surfaceContainerHigh = Color(0xFFE8E9F3),
    surfaceContainerHighest = Color(0xFFE1E3EF),
    outline = Color(0xFF8B8FA8),
    outlineVariant = Color(0xFFDCDEEA),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFDE4E4),
    onErrorContainer = Color(0xFF5F1010),
)

private val VividDark = darkColorScheme(
    primary = Color(0xFF9B97FF),
    onPrimary = Color(0xFF15124D),
    primaryContainer = Color(0xFF2D2A7A),
    onPrimaryContainer = Color(0xFFE6E5FD),
    secondary = Color(0xFFC4A5FF),
    onSecondary = Color(0xFF2E1065),
    secondaryContainer = Color(0xFF3B2470),
    onSecondaryContainer = Color(0xFFEFE7FD),
    tertiary = Color(0xFF67CFF7),
    background = Color(0xFF0B0D17),
    onBackground = Color(0xFFE7E8F5),
    surface = Color(0xFF0B0D17),
    onSurface = Color(0xFFE7E8F5),
    surfaceVariant = Color(0xFF22263A),
    onSurfaceVariant = Color(0xFFA5A9C4),
    surfaceContainerLowest = Color(0xFF151827),
    surfaceContainerLow = Color(0xFF171A2A),
    surfaceContainer = Color(0xFF1B1F31),
    surfaceContainerHigh = Color(0xFF22263A),
    surfaceContainerHighest = Color(0xFF2A2F45),
    outline = Color(0xFF6E7391),
    outlineVariant = Color(0xFF2A2E44),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF5A1D1D),
    onErrorContainer = Color(0xFFFDE4E4),
)

val MidnightLavender = Color(0xFFA5A3FF)

val MidnightBackdrop = Brush.verticalGradient(
    0f to Color(0xFF1E1B4B),
    0.38f to Color(0xFF0A0A12),
    1f to Color.Black,
)

private val MidnightColors = darkColorScheme(
    primary = Color(0xFFA5A3FF),
    onPrimary = Color(0xFF14104A),
    primaryContainer = Color(0xFF2A2670),
    onPrimaryContainer = Color(0xFFE6E5FD),
    secondary = Color(0xFFD0A8FF),
    onSecondary = Color(0xFF2E1065),
    secondaryContainer = Color(0xFF2E1C55),
    onSecondaryContainer = Color(0xFFEFE7FD),
    tertiary = Color(0xFFF472B6),
    background = Color.Transparent,
    onBackground = Color(0xFFECECF4),
    surface = Color.Transparent,
    onSurface = Color(0xFFECECF4),
    surfaceVariant = Color(0x26FFFFFF),
    onSurfaceVariant = Color(0xFF9EA0B8),
    surfaceContainerLowest = Color(0x14FFFFFF),
    surfaceContainerLow = Color(0xFF15151F),
    surfaceContainer = Color(0xFF17171F),
    surfaceContainerHigh = Color(0xFF1C1C27),
    surfaceContainerHighest = Color(0xFF23232F),
    outline = Color(0xFF5E6078),
    outlineVariant = Color(0x1FFFFFFF),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF4A1515),
    onErrorContainer = Color(0xFFFDE4E4),
)

private val MatrixColors = darkColorScheme(
    primary = MatrixGreen,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF003B12),
    onPrimaryContainer = Color(0xFFB8FFC8),
    secondary = Color(0xFF00C832),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF00280C),
    onSecondaryContainer = Color(0xFF9DFFB5),
    tertiary = Color(0xFF39FF14),
    background = Color.Black,
    onBackground = Color(0xFFB8FFC8),
    surface = Color.Black,
    onSurface = Color(0xFFB8FFC8),
    surfaceVariant = Color(0xFF06200D),
    onSurfaceVariant = Color(0xFF4FCB6E),
    surfaceContainerLowest = Color(0xFF020B05),
    surfaceContainerLow = Color(0xFF031007),
    surfaceContainer = Color(0xFF041409),
    surfaceContainerHigh = Color(0xFF06190B),
    surfaceContainerHighest = Color(0xFF08200F),
    outline = Color(0xFF1F7A3A),
    outlineVariant = Color(0xFF0D3A1B),
    error = Color(0xFFFF4D4D),
    onError = Color.Black,
    errorContainer = Color(0xFF3A0A0A),
    onErrorContainer = Color(0xFFFFB4B4),
    inverseSurface = MatrixGreen,
    inverseOnSurface = Color.Black,
)

private val MatrixStatus = StatusColors(
    success = MatrixGreen,
    warning = Color(0xFFFFD400),
    danger = Color(0xFFFF4D4D),
    neutral = Color(0xFF2E8B57),
    info = Color(0xFF7CFFB2),
)

private val YouLight = lightColorScheme(
    primary = Color(0xFF00687A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFACEDFF),
    onPrimaryContainer = Color(0xFF001F26),
    secondary = Color(0xFF4B6268),
    secondaryContainer = Color(0xFFCEE7EE),
    onSecondaryContainer = Color(0xFF061F24),
    tertiary = Color(0xFF565D7E),
    background = Color(0xFFF5FAFC),
    surface = Color(0xFFF5FAFC),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEFF4F6),
    surfaceContainer = Color(0xFFE9EFF0),
    surfaceContainerHigh = Color(0xFFE3E9EB),
    surfaceContainerHighest = Color(0xFFDEE3E5),
    outlineVariant = Color(0xFFBFC8CB),
)

private val YouDark = darkColorScheme(
    primary = Color(0xFF54D7F3),
    onPrimary = Color(0xFF003640),
    primaryContainer = Color(0xFF004E5C),
    onPrimaryContainer = Color(0xFFACEDFF),
    secondary = Color(0xFFB2CBD2),
    secondaryContainer = Color(0xFF344A50),
    onSecondaryContainer = Color(0xFFCEE7EE),
    background = Color(0xFF0E1416),
    surface = Color(0xFF0E1416),
    surfaceContainerLowest = Color(0xFF090F11),
    surfaceContainerLow = Color(0xFF171D1E),
    surfaceContainer = Color(0xFF1B2122),
    surfaceContainerHigh = Color(0xFF252B2D),
    surfaceContainerHighest = Color(0xFF303638),
    outlineVariant = Color(0xFF3F484B),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val RoundedShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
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

private val MatrixTypography = AppTypography.run {
    val mono = androidx.compose.ui.text.font.FontFamily.Monospace
    copy(
        displayLarge = displayLarge.copy(fontFamily = mono), displayMedium = displayMedium.copy(fontFamily = mono),
        displaySmall = displaySmall.copy(fontFamily = mono), headlineLarge = headlineLarge.copy(fontFamily = mono),
        headlineMedium = headlineMedium.copy(fontFamily = mono), headlineSmall = headlineSmall.copy(fontFamily = mono),
        titleLarge = titleLarge.copy(fontFamily = mono), titleMedium = titleMedium.copy(fontFamily = mono),
        titleSmall = titleSmall.copy(fontFamily = mono), bodyLarge = bodyLarge.copy(fontFamily = mono),
        bodyMedium = bodyMedium.copy(fontFamily = mono), bodySmall = bodySmall.copy(fontFamily = mono),
        labelLarge = labelLarge.copy(fontFamily = mono), labelMedium = labelMedium.copy(fontFamily = mono),
        labelSmall = labelSmall.copy(fontFamily = mono),
    )
}

@Composable
fun QsaTheme(
    style: AppStyle = AppStyle.VIVID,
    darkOverride: Boolean? = null,
    useDynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val dark = style.alwaysDark || (darkOverride ?: isSystemInDarkTheme())
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = when (style) {
        AppStyle.MIDNIGHT -> MidnightColors
        AppStyle.MATRIX -> MatrixColors
        AppStyle.CORPORATE -> if (dark) DarkColors else LightColors
        AppStyle.VIVID -> if (dark) VividDark else VividLight
        AppStyle.MATERIAL_YOU -> when {
            useDynamicColor && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
                if (dark) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context)
            dark -> YouDark
            else -> YouLight
        }
    }
    val shapes = if (style == AppStyle.CORPORATE) AppShapes else RoundedShapes
    androidx.compose.runtime.CompositionLocalProvider(
        LocalStatusColors provides when {
            style == AppStyle.MATRIX -> MatrixStatus
            dark -> DarkStatus
            else -> LightStatus
        },
        LocalAppStyle provides style,
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = if (style == AppStyle.MATRIX) MatrixTypography else AppTypography,
            shapes = shapes,
        ) {
            if (style == AppStyle.MIDNIGHT) {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize().background(Color.Black).background(MidnightBackdrop),
                ) { content() }
            } else {
                content()
            }
        }
    }
}

@androidx.compose.runtime.Composable
fun androidx.compose.ui.Modifier.opaqueAppBackground(): androidx.compose.ui.Modifier {
    val style = LocalAppStyle.current
    val background = MaterialTheme.colorScheme.background
    return when {
        style == AppStyle.MIDNIGHT -> this.background(Color.Black).background(MidnightBackdrop)
        background.alpha < 1f -> this.background(Color.Black)
        else -> this.background(background)
    }
}
