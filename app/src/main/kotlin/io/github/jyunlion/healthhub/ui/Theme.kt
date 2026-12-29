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
    primary = Color(0xFF8CCDC1),
    onPrimary = Color(0xFF0C332D),
    primaryContainer = Color(0xFF234F48),
    onPrimaryContainer = Color(0xFFCDE5E0),
    secondary = Color(0xFF8CCDC1),
    secondaryContainer = Color(0xFF234F48),
    onSecondaryContainer = Color(0xFFCDE5E0),
    background = Color(0xFF14201F),
    onBackground = Color(0xFFE1EBE8),
    surface = Color(0xFF14201F),
    onSurface = Color(0xFFE1EBE8),
    onSurfaceVariant = Color(0xFFAFC0BC),
    surfaceContainerLow = Color(0xFF1E2C2A),
    surfaceContainer = Color(0xFF1A2826),
    surfaceContainerHigh = Color(0xFF243432),
    surfaceContainerHighest = Color(0xFF2B3C39),
    outline = Color(0xFF879995),
    outlineVariant = Color(0xFF3A4B48),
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
