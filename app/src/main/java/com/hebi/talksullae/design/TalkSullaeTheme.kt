package com.hebi.talksullae.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val DarkPalette = darkColorScheme(
    primary = Color(0xFF83A6FF),
    onPrimary = Color(0xFF081638),
    primaryContainer = Color(0xFF20396D),
    onPrimaryContainer = Color(0xFFE4EBFF),
    inversePrimary = Color(0xFF2F63EB),
    secondary = Color(0xFFBECCE9),
    onSecondary = Color(0xFF101B30),
    secondaryContainer = Color(0xFF25324B),
    onSecondaryContainer = Color(0xFFE0E9FF),
    tertiary = Color(0xFFF5B942),
    onTertiary = Color(0xFF251904),
    tertiaryContainer = Color(0xFF493514),
    onTertiaryContainer = Color(0xFFFFE6AF),
    background = Color(0xFF0D0F14),
    onBackground = Color(0xFFF6F8FF),
    surface = Color(0xFF161A22),
    surfaceTint = Color(0xFF83A6FF),
    surfaceDim = Color(0xFF0D0F14),
    surfaceBright = Color(0xFF2B3242),
    surfaceContainerLowest = Color(0xFF0D0F14),
    surfaceContainerLow = Color(0xFF11151C),
    surfaceContainer = Color(0xFF161A22),
    surfaceContainerHigh = Color(0xFF1F2532),
    surfaceContainerHighest = Color(0xFF2B3242),
    onSurface = Color(0xFFF6F8FF),
    surfaceVariant = Color(0xFF1F2532),
    onSurfaceVariant = Color(0xFFA9B5CA),
    outline = Color(0xFF6B7892),
    outlineVariant = Color(0xFF2B3242),
    error = Color(0xFFFF7381),
    onError = Color(0xFF33070E)
)

private val LightPalette = lightColorScheme(
    primary = Color(0xFF2B5CD2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFE8FF),
    onPrimaryContainer = Color(0xFF152F6B),
    inversePrimary = Color(0xFFB1C6FF),
    secondary = Color(0xFF495B78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDEE6F9),
    onSecondaryContainer = Color(0xFF142748),
    tertiary = Color(0xFF815300),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFEBB9),
    onTertiaryContainer = Color(0xFF412A00),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF141B29),
    surface = Color(0xFFFFFFFF),
    surfaceTint = Color(0xFF2F63EB),
    surfaceDim = Color(0xFFDFE4EE),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F7FA),
    surfaceContainer = Color(0xFFEBEEF4),
    surfaceContainerHigh = Color(0xFFE5EAF4),
    surfaceContainerHighest = Color(0xFFD8DEE9),
    onSurface = Color(0xFF141B29),
    surfaceVariant = Color(0xFFEBEEF4),
    onSurfaceVariant = Color(0xFF536079),
    outline = Color(0xFF778299),
    outlineVariant = Color(0xFFD8DEE9),
    error = Color(0xFFBD2036),
    onError = Color(0xFFFFFFFF)
)

// Full-saturation accents are for icons and indicators. Buttons need white text at 4.5:1.
internal val ColorScheme.spotlightBlue: Color
    get() = if (background == DarkPalette.background) Color(0xFF4C7DFF) else Color(0xFF2F63EB)
internal val ColorScheme.actionBlue: Color
    get() = if (background == DarkPalette.background) Color(0xFF3969E5) else Color(0xFF2F63EB)
internal val ColorScheme.signalRed: Color
    get() = if (background == DarkPalette.background) Color(0xFFFF4757) else Color(0xFFE03142)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp, lineBreak = LineBreak.Heading),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp, lineBreak = LineBreak.Heading),
    headlineMedium = TextStyle(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(lineBreak = LineBreak.Paragraph, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(lineBreak = LineBreak.Paragraph, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(lineBreak = LineBreak.Paragraph, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun TalkSullaeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkPalette else LightPalette,
        typography = AppTypography,
        content = content
    )
}
