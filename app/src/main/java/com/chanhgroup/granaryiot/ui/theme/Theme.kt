package com.chanhgroup.granaryiot.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GranaryGreen = Color(0xFF1B7A43)
val GranaryAmber = Color(0xFFD97706)
val GranaryRed = Color(0xFFDC2626)
val GranarySlate = Color(0xFF64748B)

private val LightColors = lightColorScheme(
    primary = GranaryGreen,
    onPrimary = Color.White,
    secondary = Color(0xFF0F766E),
    background = Color(0xFFF8FAFC),
    surface = Color.White,
    error = GranaryRed,
)

@Composable
fun GranaryIoTTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content,
    )
}
