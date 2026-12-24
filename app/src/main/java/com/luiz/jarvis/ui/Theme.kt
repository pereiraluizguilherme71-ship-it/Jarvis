package com.luiz.jarvis.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Identidade própria do Jarvis: escuro, ciano de "reator", leve pro A14. */
object JarvisColors {
    val Background = Color(0xFF0B0F14)
    val Surface = Color(0xFF131A22)
    val SurfaceAlt = Color(0xFF1A242F)
    val Accent = Color(0xFF38E1FF)
    val AccentDim = Color(0xFF1E7FA8)
    val Text = Color(0xFFE8F1F5)
    val Muted = Color(0xFF8FA3B0)
    val Error = Color(0xFFFF6B6B)
    val Ok = Color(0xFF4ADE80)
    val UserBubble = Color(0xFF14425C)
    val JarvisBubble = Color(0xFF18222C)
}

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = JarvisColors.Accent,
            onPrimary = Color(0xFF04222E),
            background = JarvisColors.Background,
            onBackground = JarvisColors.Text,
            surface = JarvisColors.Surface,
            onSurface = JarvisColors.Text,
            surfaceVariant = JarvisColors.SurfaceAlt,
            onSurfaceVariant = JarvisColors.Muted,
            error = JarvisColors.Error
        ),
        content = content
    )
}
