package ru.ptplay.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF0B0B0F)
val Panel = Color(0xFF16161D)
val PanelSoft = Color(0xFF1E1E28)
val Gold = Color(0xFFE8B86D)
val Cream = Color(0xFFF4F1EA)
val Mute = Color(0xFF9A958C)
val Line = Color(0xFF2A2A36)

private val Colors = darkColorScheme(
    primary = Gold,
    onPrimary = Ink,
    background = Ink,
    onBackground = Cream,
    surface = Panel,
    onSurface = Cream,
    surfaceVariant = PanelSoft,
    onSurfaceVariant = Mute,
    outline = Line,
)

@Composable
fun PtPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        content = content,
    )
}
