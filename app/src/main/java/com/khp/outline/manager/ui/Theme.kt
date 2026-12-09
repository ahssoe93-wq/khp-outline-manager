package com.khp.outline.manager.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography

/**
 * KHP theme (v1.0.4: dark AND light).
 *
 * Dark: dark navy + neon green (the KHP look). Light: warm off-white
 * background (as in the light-mode long-press sample) with the same neon
 * green accent.
 *
 * [KhpColors.dark] is a Compose state; the colour getters read it, so every
 * composable using a KhpColors value recomposes when the mode flips — no
 * call-site changes were needed.
 */
object KhpColors {
    var dark by mutableStateOf(true)

    /** v1.0.4: neon green replaces lime (user decision 2026-12-08). */
    val Lime = Color(0xFF39FF14)
    val LimeDark = Color(0xFF2CC80E)
    val Background: Color get() = if (dark) Color(0xFF121212) else Color(0xFFF7F4EC)
    val Surface: Color get() = if (dark) Color(0xFF1E1E1E) else Color(0xFFFFFFFF)
    val SurfaceHigh: Color get() = if (dark) Color(0xFF2A2A2A) else Color(0xFFEFEAE0)
    val OnBackground: Color get() = if (dark) Color(0xFFF2F2F2) else Color(0xFF1A1A1A)
    val OnSurfaceMuted: Color get() = if (dark) Color(0xFFB3B3B3) else Color(0xFF6B6B6B)
    val Amber: Color get() = Color(0xFFFBBF24)
    /** v1.0.16 (item 7): TG / VB pills — purple with white text. */
    val Purple = Color(0xFF9C27B0)
    /** v1.0.16 (item 8): Credit pill — solid pink with white text. */
    val Pink = Color(0xFFE91E63)
    /** v1.0.16 (item 3): 'FROM JP' pill — blue with white text. */
    val Blue = Color(0xFF3B82F6)
    val Red: Color get() = if (dark) Color(0xFFF87171) else Color(0xFFDC2626)
    val Navy = Color(0xFF121945)
}

private val DarkScheme = darkColorScheme(
    primary = KhpColors.Lime,
    onPrimary = Color.Black,
    secondary = KhpColors.LimeDark,
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    onBackground = Color(0xFFF2F2F2),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF2A2A2A),
    error = Color(0xFFF87171),
)

private val LightScheme = lightColorScheme(
    primary = KhpColors.Lime,
    onPrimary = Color.Black,
    secondary = KhpColors.LimeDark,
    background = Color(0xFFF7F4EC),
    surface = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1A1A1A),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFEFEAE0),
    error = Color(0xFFDC2626),
)

@Composable
fun KhpTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    if (KhpColors.dark != dark) KhpColors.dark = dark
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = Typography(),
        content = content,
    )
}
