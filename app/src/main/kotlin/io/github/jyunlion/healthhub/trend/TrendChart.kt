package io.github.jyunlion.healthhub.trend

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.core.trend.Trend
import io.github.jyunlion.healthhub.core.trend.TrendMetric

private const val FADED = 0.45f
private const val FOOT = 0.4f
private const val SHADE = 0.3f

@Composable
fun TrendChart(
    trend: Trend,
    color: Color,
    low: String,
    high: String,
    description: String,
    selected: Int?,
    onSelect: (Int) -> Unit,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodyMedium
    val count = trend.points.size
    Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
        Text(high, style = style, color = label)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .padding(vertical = 4.dp)
                .pointerInput(count) {
                    detectTapGestures { tap -> onSelect((tap.x / size.width * count).toInt().coerceIn(0, count - 1)) }
                },
        ) {
            drawLine(grid, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            if (trend.metric == TrendMetric.WEIGHT) line(trend, color, selected) else bars(trend, color, selected)
        }
        Text(low, style = style, color = label)
    }
}

private fun DrawScope.heightOf(trend: Trend, value: Double): Float {
    val axis = trend.axis
    return ((value - axis.low) / (axis.high - axis.low)).toFloat() * size.height
}

private fun DrawScope.bars(trend: Trend, color: Color, selected: Int?) {
    val slot = size.width / trend.points.size
    val gap = minOf(2.dp.toPx(), slot / 3)
    trend.points.forEachIndexed { index, point ->
        val value = point.value ?: return@forEachIndexed
        val height = maxOf(heightOf(trend, value), 2.dp.toPx())
        val width = minOf(slot - gap, 20.dp.toPx())
        val left = slot * index + (slot - width) / 2
        val corner = CornerRadius(minOf(4.dp.toPx(), width / 2, height))
        val bar = Rect(Offset(left, size.height - height), Size(width, height))
        val shape = Path().apply { addRoundRect(RoundRect(bar, topLeft = corner, topRight = corner)) }
        val shown = if (selected == null || selected == index) color else color.copy(alpha = FADED)
        drawPath(shape, Brush.verticalGradient(listOf(shown, shown.copy(alpha = shown.alpha * FOOT)), startY = 0f, endY = size.height))
    }
}

private fun DrawScope.line(trend: Trend, color: Color, selected: Int?) {
    val slot = size.width / trend.points.size
    val places = trend.points.mapIndexed { index, point ->
        point.value?.let { Offset(slot * (index + 0.5f), size.height - heightOf(trend, it)) }
    }
    places.zipWithNext().forEach { (from, to) ->
        if (from != null && to != null) {
            val below = Path().apply {
                moveTo(from.x, from.y)
                lineTo(to.x, to.y)
                lineTo(to.x, size.height)
                lineTo(from.x, size.height)
                close()
            }
            drawPath(below, Brush.verticalGradient(listOf(color.copy(alpha = SHADE), Color.Transparent), startY = 0f, endY = size.height))
            drawLine(color, from, to, 2.5.dp.toPx(), StrokeCap.Round)
        }
    }
    places.forEachIndexed { index, place ->
        val alone = places.getOrNull(index - 1) == null && places.getOrNull(index + 1) == null
        val radius = if (index == selected) 6.dp else if (alone) 4.dp else 2.5.dp
        if (place != null) drawCircle(color, radius.toPx(), place)
    }
}
