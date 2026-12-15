package com.chanhgroup.granaryiot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val GranaryGreen = Color(0xFF157A4B)
val GranaryGreenDark = Color(0xFF0E5A36)
val GranaryMint = Color(0xFFD5F2E3)
val GranaryAmber = Color(0xFFD97706)
val GranaryRed = Color(0xFFDC2626)
val GranarySlate = Color(0xFF64748B)

// Semantic sensor accents
val SensorTempColor = Color(0xFFEA580C)
val SensorHumidityColor = Color(0xFF0284C7)
val SensorGasColor = Color(0xFFB45309)

private val LightColors = lightColorScheme(
    primary = GranaryGreen,
    onPrimary = Color.White,
    primaryContainer = GranaryMint,
    onPrimaryContainer = Color(0xFF073B22),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7F3E6),
    onSecondaryContainer = Color(0xFF0A3F26),
    tertiary = SensorHumidityColor,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0F2FE),
    onTertiaryContainer = Color(0xFF0C4A6E),
    background = Color(0xFFF2F6F4),
    onBackground = Color(0xFF0F1F18),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1F18),
    surfaceVariant = Color(0xFFE8F0EC),
    onSurfaceVariant = Color(0xFF4B6056),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7FAF8),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEDF3F0),
    surfaceContainerHighest = Color(0xFFE2EBE6),
    outline = Color(0xFFCBD8D1),
    outlineVariant = Color(0xFFE2EAE6),
    error = GranaryRed,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF052E1C),
    primaryContainer = Color(0xFF114B33),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF082F49),
    background = Color(0xFF0B1410),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF121F1A),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF1C2E26),
    onSurfaceVariant = Color(0xFF9BB4A7),
    surfaceContainerLowest = Color(0xFF0E1915),
    surfaceContainerLow = Color(0xFF13221C),
    surfaceContainer = Color(0xFF172821),
    surfaceContainerHigh = Color(0xFF1E332A),
    surfaceContainerHighest = Color(0xFF263E34),
    outline = Color(0xFF334D41),
    outlineVariant = Color(0xFF23382F),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

private val GranaryShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GranaryIoTTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = GranaryShapes,
        content = content,
    )
}
