package com.khp.outline.manager.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography

/** KHP dark + lime theme — the only theme. Dark background, lime accent. */
object KhpColors {
    val Lime = Color(0xFFA3E635)
    val LimeDark = Color(0xFF84CC16)
    val Background = Color(0xFF121212)
    val Surface = Color(0xFF1E1E1E)
    val SurfaceHigh = Color(0xFF2A2A2A)
    val OnBackground = Color(0xFFF2F2F2)
    val OnSurfaceMuted = Color(0xFFB3B3B3)
    val Amber = Color(0xFFFBBF24)
    val Red = Color(0xFFF87171)
    val Navy = Color(0xFF121945)
}

private val DarkScheme = darkColorScheme(
    primary = KhpColors.Lime,
    onPrimary = Color.Black,
    secondary = KhpColors.LimeDark,
    background = KhpColors.Background,
    surface = KhpColors.Surface,
    onBackground = KhpColors.OnBackground,
    onSurface = KhpColors.OnBackground,
    surfaceVariant = KhpColors.SurfaceHigh,
    error = KhpColors.Red,
)

// A light scheme exists only so Material3 has one; the app always uses dark.
private val LightScheme = lightColorScheme(
    primary = KhpColors.LimeDark,
    onPrimary = Color.White,
)

@Composable
fun KhpTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        typography = Typography(),
        content = content,
    )
}
