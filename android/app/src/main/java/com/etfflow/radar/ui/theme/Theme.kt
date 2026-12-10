package com.etfflow.radar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.etfflow.radar.data.local.ThemeMode

data class RadarColors(
    val pageBg: Color,
    val cardBg: Color,
    val subtleBg: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val up: Color,
    val upSoft: Color,
    val down: Color,
    val downSoft: Color,
    val gridLine: Color,
    val ma30: Color,
    val ma60: Color,
    val ma250: Color,
    val isDark: Boolean
)

val LightRadarColors = RadarColors(
    pageBg = Color(0xFFF6F8FB),
    cardBg = Color(0xFFFFFFFF),
    subtleBg = Color(0xFFF1F5FA),
    border = Color(0xFFE9EFF6),
    textPrimary = Color(0xFF141E2B),
    textSecondary = Color(0xFF526275),
    textMuted = Color(0xFF66768A),
    accent = Color(0xFF1B78D0),
    accentSoft = Color(0xFFEDF5FD),
    up = Color(0xFFDF4843),
    upSoft = Color(0xFFFEF1F0),
    down = Color(0xFF169A6B),
    downSoft = Color(0xFFECF9F3),
    gridLine = Color(0xFFEDF2F7),
    ma30 = Color(0xFFE58A2B),
    ma60 = Color(0xFF1B78D0),
    ma250 = Color(0xFF7C6FD6),
    isDark = false
)

val DarkRadarColors = RadarColors(
    pageBg = Color(0xFF0F141C),
    cardBg = Color(0xFF161D27),
    subtleBg = Color(0xFF1E2736),
    border = Color(0xFF253042),
    textPrimary = Color(0xFFEDF2F8),
    textSecondary = Color(0xFF9FB0C5),
    textMuted = Color(0xFF708299),
    accent = Color(0xFF4AA3F5),
    accentSoft = Color(0x244AA3F5),
    up = Color(0xFFF0605B),
    upSoft = Color(0x28F0605B),
    down = Color(0xFF24B982),
    downSoft = Color(0x2824B982),
    gridLine = Color(0xFF222C3C),
    ma30 = Color(0xFFF5A44D),
    ma60 = Color(0xFF4AA3F5),
    ma250 = Color(0xFF9D92EB),
    isDark = true
)

val LocalRadarColors = staticCompositionLocalOf { LightRadarColors }

@Composable
fun EtfRadarTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val radarColors = if (dark) DarkRadarColors else LightRadarColors
    val m3Scheme = if (dark) {
        darkColorScheme(
            primary = radarColors.accent,
            background = radarColors.pageBg,
            surface = radarColors.cardBg,
            surfaceVariant = radarColors.subtleBg,
            onBackground = radarColors.textPrimary,
            onSurface = radarColors.textPrimary
        )
    } else {
        lightColorScheme(
            primary = radarColors.accent,
            background = radarColors.pageBg,
            surface = radarColors.cardBg,
            surfaceVariant = radarColors.subtleBg,
            onBackground = radarColors.textPrimary,
            onSurface = radarColors.textPrimary
        )
    }

    CompositionLocalProvider(LocalRadarColors provides radarColors) {
        MaterialTheme(colorScheme = m3Scheme, content = content)
    }
}
