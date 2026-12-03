package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val HackerDarkColorScheme =
  darkColorScheme(
    primary = NeonGreen,
    onPrimary = Color(0xFF021A0B),
    primaryContainer = NeonGreenDim,
    onPrimaryContainer = NeonGreenSoft,
    secondary = CyberCyan,
    onSecondary = Color(0xFF001C22),
    secondaryContainer = Color(0xFF0A2A30),
    onSecondaryContainer = CyberCyan,
    tertiary = SignalAmber,
    onTertiary = Color(0xFF1F1400),
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    outline = NeonGreenBorder,
    outlineVariant = TerminalDivider,
    error = AlertCrimson,
    onError = Color.White,
  )

@Composable
fun RkAutoAcceptTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = HackerDarkColorScheme,
    typography = AppTypography,
    content = content,
  )
}
