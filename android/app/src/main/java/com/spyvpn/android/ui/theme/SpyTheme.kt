package com.spyvpn.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SpyColors {
    val ObsidianBg = Color(0xFF0A0E17)
    val SlateSurface = Color(0xFF121826)
    val CardElevated = Color(0xFF182234)
    val BorderSubtle = Color(0xFF26334D)
    val CyberCyan = Color(0xFF00E5FF)
    val CyberBlue = Color(0xFF2979FF)
    val ShieldEmerald = Color(0xFF00E676)
    val AlertAmber = Color(0xFFFFB300)
    val DangerRed = Color(0xFFFF5252)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextMuted = Color(0xFF94A3B8)
}

private val SpyDarkColorScheme = darkColorScheme(
    primary = SpyColors.CyberCyan,
    onPrimary = SpyColors.ObsidianBg,
    secondary = SpyColors.ShieldEmerald,
    onSecondary = SpyColors.ObsidianBg,
    tertiary = SpyColors.CyberBlue,
    background = SpyColors.ObsidianBg,
    onBackground = SpyColors.TextPrimary,
    surface = SpyColors.SlateSurface,
    onSurface = SpyColors.TextPrimary,
    surfaceVariant = SpyColors.CardElevated,
    onSurfaceVariant = SpyColors.TextMuted,
    error = SpyColors.DangerRed,
    outline = SpyColors.BorderSubtle
)

@Composable
fun SpyVpnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SpyDarkColorScheme,
        content = content
    )
}
