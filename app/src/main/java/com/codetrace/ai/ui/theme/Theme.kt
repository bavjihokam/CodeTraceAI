package com.codetrace.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object TraceColors {
    val Background = Color(0xFF0B1020)
    val Surface = Color(0xFF131A2E)
    val SurfaceElevated = Color(0xFF1B2541)
    val Border = Color(0xFF2B3A63)
    val CyanPrimary = Color(0xFF38BDF8)
    val PurpleAi = Color(0xFFA855F7)
    val GreenSuccess = Color(0xFF22C55E)
    val AmberHighlight = Color(0xFFF59E0B)
    val RedError = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val CodeBg = Color(0xFF090D1A)
    val ActiveLineBg = Color(0x33F59E0B)
    val ExecutedLineBg = Color(0x1838BDF8)
}

private val DarkColorScheme = darkColorScheme(
    primary = TraceColors.CyanPrimary,
    onPrimary = Color(0xFF041424),
    secondary = TraceColors.PurpleAi,
    onSecondary = Color(0xFFFFFFFF),
    tertiary = TraceColors.GreenSuccess,
    background = TraceColors.Background,
    onBackground = TraceColors.TextPrimary,
    surface = TraceColors.Surface,
    onSurface = TraceColors.TextPrimary,
    surfaceVariant = TraceColors.SurfaceElevated,
    onSurfaceVariant = TraceColors.TextSecondary,
    outline = TraceColors.Border,
    error = TraceColors.RedError,
    onError = Color.White
)

@Composable
fun CodeTraceTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
