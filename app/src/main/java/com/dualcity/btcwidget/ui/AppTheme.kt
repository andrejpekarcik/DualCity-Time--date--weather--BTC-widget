package com.dualcity.btcwidget.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DualCityDarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1120),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFFF59E0B),
    onSecondary = Color(0xFF0B1120),
    secondaryContainer = Color(0xFF451A03),
    onSecondaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0F172A),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF090E1A),
    surfaceContainerLow = Color(0xFF0F172A),
    surfaceContainer = Color(0xFF141E33),
    surfaceContainerHigh = Color(0xFF1E293B),
    surfaceContainerHighest = Color(0xFF283548),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF273449),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

@Composable
fun DualCityBtcTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DualCityDarkColorScheme,
        content = content
    )
}
