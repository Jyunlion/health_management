package io.github.jyunlion.healthhub.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val SECONDS_PER_DAY = 86_400f
private const val SECONDS_PER_HOUR = 3_600f
private const val MILLIS_PER_MINUTE = 60_000L
private const val SUNRISE = 6f
private const val SUNSET = 18f
private const val HOURS_PER_DAY = 24
private const val PATH_DOTS = 60
private const val GLOW_SHARE = 0.6f
private const val NIGHT = 1f
private const val STARLESS_SHARE = 0.4f

data class Sky(val top: Color, val upper: Color, val lower: Color, val horizon: Color, val stars: Float) {
    fun between(other: Sky, share: Float) = Sky(
        top = lerp(top, other.top, share),
        upper = lerp(upper, other.upper, share),
        lower = lerp(lower, other.lower, share),
        horizon = lerp(horizon, other.horizon, share),
        stars = stars + (other.stars - stars) * share,
    )
}

private val night = Sky(Color(0xFF0E0F2C), Color(0xFF181842), Color(0xFF29245C), Color(0xFF443A7C), NIGHT)
private val dawn = Sky(Color(0xFF231C52), Color(0xFF57346F), Color(0xFFB45C7C), Color(0xFFF3A676), 0.4f)
private val day = Sky(Color(0xFF1B3B72), Color(0xFF2A5F9E), Color(0xFF568FC4), Color(0xFFABCDE0), 0f)
private val afternoon = Sky(Color(0xFF25346F), Color(0xFF4E4A86), Color(0xFFB9707A), Color(0xFFFFBE78), 0f)
private val dusk = Sky(Color(0xFF231A4E), Color(0xFF58296F), Color(0xFFAD426B), Color(0xFFF08A50), 0.6f)

private val skies = listOf(
    0f to night,
    4.5f to night,
    6f to dawn,
    8f to day,
    15f to day,
    16.5f to afternoon,
    17.75f to dusk,
    19.5f to night,
    24f to night,
)

fun skyAt(time: LocalTime): Sky {
    val hour = time.toSecondOfDay() / SECONDS_PER_HOUR
    val next = skies.indexOfFirst { it.first > hour }
    val (from, before) = skies[next - 1]
    val (to, after) = skies[next]
    return before.between(after, (hour - from) / (to - from))
}

fun LocalTime.dayFraction(): Float = toSecondOfDay() / SECONDS_PER_DAY

fun heightInSky(fraction: Float): Float {
    val hour = fraction * HOURS_PER_DAY
    return abs(sin((hour - SUNRISE) / (SUNSET - SUNRISE) * PI)).toFloat()
}

fun LocalTime.isDaylight(): Boolean = toSecondOfDay() / SECONDS_PER_HOUR in SUNRISE..SUNSET

val dayBand: Brush = Brush.horizontalGradient(
    *(0 until HOURS_PER_DAY * 2)
        .map { half -> half / (HOURS_PER_DAY * 2f) to skyAt(LocalTime.of(half / 2, half % 2 * 30)).lower }
        .toTypedArray(),
)

@Composable
fun rememberTime(clock: () -> LocalTime): LocalTime {
    val read by rememberUpdatedState(clock)
    var time by remember { mutableStateOf(clock()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                time = read()
                delay(MILLIS_PER_MINUTE)
            }
        }
    }
    return time
}

fun Modifier.skyGlow(time: LocalTime, background: Color): Modifier =
    background(glow(time, background))

fun glowAt(time: LocalTime, background: Color): Color = lerp(skyAt(time).upper, background, 1 - GLOW_SHARE)

private fun glow(time: LocalTime, background: Color): Brush = object : ShaderBrush() {
    override fun createShader(size: Size) = LinearGradientShader(
        from = Offset.Zero,
        to = Offset(0f, size.height * 0.3f),
        colors = listOf(glowAt(time, background), background),
    )
}

fun Modifier.skyScene(time: LocalTime, ground: Color, side: Dp, arc: Dp): Modifier = clipToBounds().drawBehind {
    val sky = skyAt(time)
    val arcTop = (1 - arc.toPx() / size.height).coerceAtLeast(0f)
    drawRect(
        Brush.verticalGradient(0f to sky.top, arcTop to sky.upper, (1 + arcTop) / 2 to sky.lower, 1f to sky.horizon),
    )
    stars(sky.stars, top = size.height - arc.toPx(), bottom = size.height - arc.toPx() * STARLESS_SHARE)
    val now = time.dayFraction()
    val inset = side.toPx()
    fun place(fraction: Float) = Offset(
        x = inset + (size.width - inset * 2) * fraction,
        y = size.height - 26.dp.toPx() - (arc.toPx() - 50.dp.toPx()) * heightInSky(fraction),
    )
    repeat(PATH_DOTS + 1) { dot ->
        drawCircle(Color.White.copy(alpha = 0.32f), 0.9.dp.toPx(), place(dot / PATH_DOTS.toFloat()))
    }
    if (time.isDaylight()) sun(place(now)) else moon(place(now), sky.top)
    hill(lerp(sky.upper, ground, 0.35f), 34.dp.toPx(), 7.dp.toPx(), 34.dp.toPx())
    hill(ground, 12.dp.toPx(), 3.dp.toPx(), 12.dp.toPx())
}

private val starPlaces = listOf(
    0.08f to 0.7f, 0.2f to 0.95f, 0.52f to 0.1f, 0.6f to 0.4f, 0.72f to 0.15f,
    0.8f to 0.6f, 0.91f to 0.3f, 0.5f to 0.75f, 0.96f to 0.9f, 0.34f to 0.85f,
)

private fun DrawScope.stars(brightness: Float, top: Float, bottom: Float) {
    if (brightness == 0f) return
    starPlaces.forEachIndexed { index, (x, y) ->
        val radius = if (index % 3 == 0) 1.4.dp else 1.dp
        drawCircle(Color.White.copy(alpha = 0.8f * brightness), radius.toPx(), Offset(size.width * x, top + (bottom - top) * y))
    }
}

private fun DrawScope.sun(center: Offset) {
    val glow = 78.dp.toPx()
    drawCircle(
        Brush.radialGradient(
            0f to Color(0x99FFD98A),
            0.4f to Color(0x44FFB35C),
            1f to Color(0x00FF9A50),
            center = center,
            radius = glow,
        ),
        glow,
        center,
    )
    drawCircle(Color(0xFFFFE5AC), 15.dp.toPx(), center)
}

private fun DrawScope.moon(center: Offset, shade: Color) {
    val radius = 13.dp.toPx()
    val glow = 48.dp.toPx()
    drawCircle(
        Brush.radialGradient(0f to Color(0x66D9D4FF), 1f to Color(0x00D9D4FF), center = center, radius = glow),
        glow,
        center,
    )
    val full = Path().apply { addOval(Rect(center, radius)) }
    val shadow = Path().apply {
        addOval(Rect(center + Offset(radius * 0.5f, -radius * 0.3f), radius * 0.9f))
    }
    drawPath(Path.combine(PathOperation.Difference, full, shadow), lerp(Color(0xFFF4EFFF), shade, 0.05f))
}

private fun DrawScope.hill(color: Color, left: Float, middle: Float, right: Float) {
    val base = size.height
    val path = Path().apply {
        moveTo(0f, base - left * 0.6f)
        cubicTo(size.width * 0.12f, base - left * 1.2f, size.width * 0.34f, base - middle * 2.2f, size.width * 0.44f, base - middle * 1.6f)
        cubicTo(size.width * 0.54f, base - middle, size.width * 0.74f, base - middle, size.width * 0.84f, base - right * 0.6f)
        cubicTo(size.width * 0.94f, base - right * 1.2f + middle, size.width * 0.97f, base - right, size.width, base - right)
        lineTo(size.width, base + 1.dp.toPx())
        lineTo(0f, base + 1.dp.toPx())
        close()
    }
    drawPath(path, color)
}
