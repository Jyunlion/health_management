package io.github.jyunlion.healthhub.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class KindColors(val meal: Color, val hunger: Color, val craving: Color, val discomfort: Color)

val LocalKindColors = staticCompositionLocalOf<KindColors> { error("KindColors not provided") }

private val kindColors = KindColors(
    meal = Color(0xFFEBC06D),
    hunger = Color(0xFF9BC8EE),
    craving = Color(0xFFD9B2EA),
    discomfort = Color(0xFFF2B0A9),
)

private val colors = darkColorScheme(
    primary = Color(0xFFDADBE0),
    onPrimary = Color(0xFF222327),
    primaryContainer = Color(0xFF50515A),
    onPrimaryContainer = Color(0xFFF0F0F3),
    secondary = Color(0xFFDADBE0),
    secondaryContainer = Color(0xFF50515A),
    onSecondaryContainer = Color(0xFFF0F0F3),
    background = Color(0xFF17181B),
    onBackground = Color(0xFFE6E6E8),
    surface = Color(0xFF17181B),
    onSurface = Color(0xFFE6E6E8),
    onSurfaceVariant = Color(0xFFB4B5BA),
    surfaceTint = Color(0xFFDADBE0),
    surfaceContainerLow = Color(0xFF212226),
    surfaceContainer = Color(0xFF1C1D20),
    surfaceContainerHigh = Color(0xFF28292E),
    surfaceContainerHighest = Color(0xFF33343A),
    outline = Color(0xFF8C8D93),
    outlineVariant = Color(0xFF45464D),
)

private val typography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontFeatureSettings = "tnum"),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, fontFeatureSettings = "tnum"),
)

@Composable
fun HealthHubTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalKindColors provides kindColors) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
