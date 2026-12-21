package com.sujalx7.rustyrelay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SOFT("Soft Gray"),
}

val RrAccentDark = Color(0xFFEA7128)
val RrAccentLight = Color(0xFFC2410C)
val RrAccentSoft = Color(0xFFF08036)
val RrLive = Color(0xFF22C55E)
val RrDanger = Color(0xFFEF4444)

private val DarkPalette = darkColorScheme(
    primary = RrAccentDark,
    onPrimary = Color(0xFF121214),
    background = Color(0xFF121214),
    onBackground = Color(0xFFECEBE8),
    surface = Color(0xFF1A1B1E),
    onSurface = Color(0xFFECEBE8),
    surfaceVariant = Color(0xFF232428),
    onSurfaceVariant = Color(0xFF9E9EA3),
    outline = Color(0xFF2C2E33),
    error = RrDanger,
)

private val SoftPalette = darkColorScheme(
    primary = RrAccentSoft,
    onPrimary = Color(0xFF121214),
    background = Color(0xFF1B1B1D),
    onBackground = Color(0xFFEAE9E6),
    surface = Color(0xFF252628),
    onSurface = Color(0xFFEAE9E6),
    surfaceVariant = Color(0xFF2F3034),
    onSurfaceVariant = Color(0xFFA4A4A8),
    outline = Color(0xFF3A3B40),
    error = RrDanger,
)

private val LightPalette = lightColorScheme(
    primary = RrAccentLight,
    onPrimary = Color.White,
    background = Color(0xFFF5F5F4),
    onBackground = Color(0xFF18181A),
    surface = Color(0xFFFBFBFA),
    onSurface = Color(0xFF18181A),
    surfaceVariant = Color(0xFFECECEB),
    onSurfaceVariant = Color(0xFF59595E),
    outline = Color(0xFFDFDEDC),
    error = Color(0xFFB91C1C),
)

@Composable
fun RustyRelayTheme(mode: AppThemeMode = AppThemeMode.DARK, content: @Composable () -> Unit) {
    val scheme = when (mode) {
        AppThemeMode.DARK -> DarkPalette
        AppThemeMode.SOFT -> SoftPalette
        AppThemeMode.LIGHT -> LightPalette
    }
    MaterialTheme(
        colorScheme = scheme,
        content = content,
    )
}
