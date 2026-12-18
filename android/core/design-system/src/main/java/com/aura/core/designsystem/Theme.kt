package com.aura.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class AuraExtraColors(
    val isDark: Boolean,
    val mint: Color,
    val violet: Color,
    val blue: Color,
    val pink: Color,
    val amber: Color,
    val lime: Color,
    val coral: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val glassBorder: Color,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val glowA: Color,
    val glowB: Color,
    val muted: Color,
    val track: Color,
    val positive: Color,
    val danger: Color,
)

private val DarkExtras = AuraExtraColors(
    isDark = true,
    mint = Color(0xFF6EE7C8),
    violet = Color(0xFFA78BFA),
    blue = Color(0xFF6EA8FF),
    pink = Color(0xFFF0A6D8),
    amber = Color(0xFFF5C46B),
    lime = Color(0xFFB7E06B),
    coral = Color(0xFFFF9B8A),
    glassTop = Color(0x2BFFFFFF),
    glassBottom = Color(0x0DFFFFFF),
    glassBorder = Color(0x1FFFFFFF),
    backgroundTop = Color(0xFF0B0A1D),
    backgroundBottom = Color(0xFF161130),
    glowA = Color(0x4D3F8F7D),
    glowB = Color(0x4D5B3CA8),
    muted = Color(0xFFA7A3C4),
    track = Color(0x1FFFFFFF),
    positive = Color(0xFF6EE7C8),
    danger = Color(0xFFFF8FA3),
)

private val LightExtras = AuraExtraColors(
    isDark = false,
    mint = Color(0xFF0E9F80),
    violet = Color(0xFF6B4CE6),
    blue = Color(0xFF3C7BFF),
    pink = Color(0xFFD65AA8),
    amber = Color(0xFFD18B16),
    lime = Color(0xFF7BA51C),
    coral = Color(0xFFDD5E4B),
    glassTop = Color(0xF2FFFFFF),
    glassBottom = Color(0xD9FFFFFF),
    glassBorder = Color(0xFFE4DFF4),
    backgroundTop = Color(0xFFF7F5FD),
    backgroundBottom = Color(0xFFECE8F9),
    glowA = Color(0x332AB39A),
    glowB = Color(0x2E8B6EF2),
    muted = Color(0xFF676282),
    track = Color(0x1A15132E),
    positive = Color(0xFF0E8F73),
    danger = Color(0xFFC63A51),
)

val LocalAuraExtras = staticCompositionLocalOf { DarkExtras }

object AuraTheme {
    val extras: AuraExtraColors
        @Composable get() = LocalAuraExtras.current
}

private val AuraTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.3.sp),
)

private val AuraShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
)

@Composable
fun AuraTheme(themeMode: String = "dark", content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode.lowercase()) {
        "light" -> false
        "system" -> systemDark
        else -> true
    }
    val extras = if (isDark) DarkExtras else LightExtras
    val colors = if (isDark) {
        darkColorScheme(
            primary = extras.mint, onPrimary = Color(0xFF062018), primaryContainer = Color(0xFF1D4A42), onPrimaryContainer = Color(0xFFC9FFEF),
            secondary = extras.violet, onSecondary = Color(0xFF1B103A), secondaryContainer = Color(0xFF33265E), onSecondaryContainer = Color(0xFFE9DFFF),
            tertiary = extras.blue, onTertiary = Color(0xFF071A3A), tertiaryContainer = Color(0xFF1A325C), onTertiaryContainer = Color(0xFFD7E5FF),
            background = Color(0xFF0B0A1D), onBackground = Color(0xFFF4F1FF), surface = Color(0xFF16142F), onSurface = Color(0xFFF4F1FF),
            surfaceVariant = Color(0xFF221F42), onSurfaceVariant = Color(0xFFB8B3D8), outline = Color(0xFF47436E),
            outlineVariant = Color(0xFF2D2A50), error = extras.danger, onError = Color(0xFF3D0713),
            surfaceContainer = Color(0xFF1B1938), surfaceContainerHigh = Color(0xFF211E42), surfaceContainerLow = Color(0xFF14122B),
        )
    } else {
        lightColorScheme(
            primary = extras.mint, onPrimary = Color.White, primaryContainer = Color(0xFFD3F7EE), onPrimaryContainer = Color(0xFF05382E),
            secondary = extras.violet, onSecondary = Color.White, secondaryContainer = Color(0xFFE9E1FF), onSecondaryContainer = Color(0xFF26145F),
            tertiary = extras.blue, onTertiary = Color.White, tertiaryContainer = Color(0xFFDCE8FF), onTertiaryContainer = Color(0xFF0A2A5C),
            background = Color(0xFFF7F5FD), onBackground = Color(0xFF18162E), surface = Color(0xFFFFFFFF), onSurface = Color(0xFF18162E),
            surfaceVariant = Color(0xFFECE8F7), onSurfaceVariant = Color(0xFF5D5878), outline = Color(0xFFC9C3E0),
            outlineVariant = Color(0xFFE3DEF2), error = extras.danger, onError = Color.White,
            surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF3F0FB),
        )
    }
    CompositionLocalProvider(LocalAuraExtras provides extras) {
        MaterialTheme(colorScheme = colors, typography = AuraTypography, shapes = AuraShapes, content = content)
    }
}
