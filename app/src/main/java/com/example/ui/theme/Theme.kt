package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class HdSemanticColors(
    val bullishGreen: Color = HdNeonGreen,
    val bullishGlow: Color = HdNeonGreen.copy(alpha = 0.35f),
    val bearishRed: Color = HdBearishRed,
    val bearishGlow: Color = HdBearishRed.copy(alpha = 0.35f),
    val waitAmber: Color = HdWaitAmber,
    val cyberMint: Color = HdCyberMint,
    val cardBg: Color = HdSurfaceCard,
    val cardElevated: Color = HdSurfaceElevated,
    val deepEmerald: Color = HdDeepEmerald,
    val borderSubtle: Color = HdBorderSubtle,
    val textMuted: Color = HdTextMuted
)

val LocalHdColors = staticCompositionLocalOf { HdSemanticColors() }

private val HdDarkColorScheme = darkColorScheme(
    primary = HdNeonGreen,
    onPrimary = HdObsidianBlack,
    primaryContainer = HdDeepEmerald,
    onPrimaryContainer = HdNeonGreen,
    secondary = HdCyberMint,
    onSecondary = HdObsidianBlack,
    secondaryContainer = HdSurfaceElevated,
    onSecondaryContainer = HdTextPrimary,
    tertiary = HdWaitAmber,
    onTertiary = HdObsidianBlack,
    error = HdBearishRed,
    onError = Color.White,
    background = HdObsidianBlack,
    onBackground = HdTextPrimary,
    surface = HdSurfaceCard,
    onSurface = HdTextPrimary,
    surfaceVariant = HdSurfaceElevated,
    onSurfaceVariant = HdTextSecondary,
    outline = HdBorderSubtle,
    outlineVariant = HdBorderSubtle.copy(alpha = 0.6f)
)

@Composable
fun HdTradingTheme(
    content: @Composable () -> Unit
) {
    val semanticColors = HdSemanticColors()
    CompositionLocalProvider(LocalHdColors provides semanticColors) {
        MaterialTheme(
            colorScheme = HdDarkColorScheme,
            typography = HdTypography,
            content = content
        )
    }
}
