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
    pageBg = Color(0xFFF6F6F3),
    cardBg = Color(0xFFFFFFFF),
    subtleBg = Color(0xFFF1EFE9),
    border = Color(0xFFE4DFD3),
    textPrimary = Color(0xFF1A1D24),
    textSecondary = Color(0xFF5C6370),
    textMuted = Color(0xFF8A919E),
    accent = Color(0xFFB86E14),
    accentSoft = Color(0xFFFDF3E4),
    up = Color(0xFFD9383A),
    upSoft = Color(0x1CD9383A),
    down = Color(0xFF169C5E),
    downSoft = Color(0x1C169C5E),
    gridLine = Color(0xFFEBE8E0),
    ma30 = Color(0xFFE03E3E),
    ma60 = Color(0xFF18A058),
    ma250 = Color(0xFF2B303B),
    isDark = false
)

val DarkRadarColors = RadarColors(
    pageBg = Color(0xFF111317),
    cardBg = Color(0xFF191C22),
    subtleBg = Color(0xFF21252E),
    border = Color(0xFF2C313D),
    textPrimary = Color(0xFFEDF0F5),
    textSecondary = Color(0xFFA1A9B8),
    textMuted = Color(0xFF707887),
    accent = Color(0xFFE89B3C),
    accentSoft = Color(0x24E89B3C),
    up = Color(0xFFEF4D4F),
    upSoft = Color(0x28EF4D4F),
    down = Color(0xFF24B472),
    downSoft = Color(0x2824B472),
    gridLine = Color(0xFF242934),
    ma30 = Color(0xFFFF5C5C),
    ma60 = Color(0xFF2BD47D),
    ma250 = Color(0xFFD1D5DB),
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
