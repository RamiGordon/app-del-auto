package com.ramirogordon.appdelauto.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Yellow = Color(0xFFFFC400)
val Ink = Color(0xFF16191D)
val Slate = Color(0xFF1C2025)
val Bg = Color(0xFFEEF0F2)
val Muted = Color(0xFF56606B)
val Late = Color(0xFFB93F00)
val Amber = Color(0xFFD99A00)
val Line = Color(0xFF868F99)
val Track = Color(0xFFE2E6EA)
val Graphite = Color(0xFF3C444D)
val OnDark = Color(0xFFB4BCC5)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink,
            onPrimary = Color.White,
            secondary = Yellow,
            onSecondary = Ink,
            background = Bg,
            onBackground = Ink,
            surface = Color.White,
            onSurface = Ink,
            surfaceVariant = Track,
            onSurfaceVariant = Muted,
            outline = Line,
        ),
        content = content,
    )
}
