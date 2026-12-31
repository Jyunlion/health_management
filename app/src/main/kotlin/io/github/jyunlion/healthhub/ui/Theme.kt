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
data class KindColor(val mark: Color, val top: Color, val bottom: Color)

@Immutable
data class KindColors(val meal: KindColor, val hunger: KindColor, val craving: KindColor, val discomfort: KindColor)

val LocalKindColors = staticCompositionLocalOf<KindColors> { error("KindColors not provided") }

private val kindColors = KindColors(
    meal = KindColor(Color(0xFFFFC65C), Color(0xFFC27A1C), Color(0xFF82440E)),
    hunger = KindColor(Color(0xFF7CC4FF), Color(0xFF3786D2), Color(0xFF1B4688)),
    craving = KindColor(Color(0xFFDC9DFF), Color(0xFFA15BDC), Color(0xFF562A92)),
    discomfort = KindColor(Color(0xFFFF96A0), Color(0xFFDC5268), Color(0xFF8A2342)),
)

private val colors = darkColorScheme(
    primary = Color(0xFFFFDDB8),
    onPrimary = Color(0xFF3A1D10),
    primaryContainer = Color(0xFF5B3F78),
    onPrimaryContainer = Color(0xFFFBF4EE),
    secondary = Color(0xFFFFDDB8),
    onSecondary = Color(0xFF3A1D10),
    secondaryContainer = Color(0xFFFFC27A),
    onSecondaryContainer = Color(0xFF3A1D10),
    tertiary = Color(0xFFDCC8FF),
    onTertiary = Color(0xFF2E1D52),
    tertiaryContainer = Color(0xFF5B3F78),
    onTertiaryContainer = Color(0xFFFBF4EE),
    background = Color(0xFF17152C),
    onBackground = Color(0xFFFBF4EE),
    surface = Color(0xFF17152C),
    onSurface = Color(0xFFFBF4EE),
    surfaceVariant = Color(0xFF393558),
    onSurfaceVariant = Color(0xFFC3BBD6),
    surfaceTint = Color(0xFFFFDDB8),
    surfaceContainerLowest = Color(0xFF121024),
    surfaceContainerLow = Color(0xFF26233F),
    surfaceContainer = Color(0xFF1F1C38),
    surfaceContainerHigh = Color(0xFF2D2A49),
    surfaceContainerHighest = Color(0xFF393558),
    outline = Color(0xFF9189B0),
    outlineVariant = Color(0xFF514B72),
)

private val typography = Typography(
    headlineSmall = TextStyle(fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontFeatureSettings = "tnum"),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, fontFeatureSettings = "tnum"),
)

@Composable
fun HealthHubTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalKindColors provides kindColors) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
