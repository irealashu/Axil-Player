package com.axil.vlcplayer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Claymorphism Soft Alabaster & Warm Coral Palette
val ClayCanvas = Color(0xFFEDF1F7)
val ClaySurface = Color(0xFFF7F9FD)
val ClayRecessed = Color(0xFFE2E8F2)
val ClayShadowDark = Color(0xFFC5D0E2)
val ClayHighlightLight = Color(0xFFFFFFFF)

val ClayCoral = Color(0xFFFF6B4A)
val ClayCoralLight = Color(0xFFFF967D)
val ClayCoralDark = Color(0xFFD94D2E)

val ClayIndigo = Color(0xFF5B6CF6)
val ClayIndigoLight = Color(0xFF8B97FF)

val ClayMint = Color(0xFF22B89A)
val ClayAmber = Color(0xFFF5A623)

val InkPrimary = Color(0xFF1D2433)
val InkSecondary = Color(0xFF6B778C)

private val ClayColorScheme = lightColorScheme(
    primary = ClayCoral,
    onPrimary = Color.White,
    secondary = ClayIndigo,
    onSecondary = Color.White,
    tertiary = ClayAmber,
    background = ClayCanvas,
    onBackground = InkPrimary,
    surface = ClaySurface,
    onSurface = InkPrimary,
    surfaceVariant = ClayRecessed,
    onSurfaceVariant = InkSecondary
)

@Composable
fun AxilVlcTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ClayColorScheme,
        content = content
    )
}
