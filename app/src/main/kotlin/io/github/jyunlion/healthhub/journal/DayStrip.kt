package io.github.jyunlion.healthhub.journal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Entry
import java.time.LocalTime

private const val SECONDS_PER_DAY = 86_400f
private const val DROP_MILLIS = 320

@Composable
fun DayStrip(entries: List<Entry>, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.strip_description, entries.size)
    val line = MaterialTheme.colorScheme.outlineVariant
    val marks = entries.map { entry ->
        Triple(entry.id, entry.occurredAt.atZone(entry.zone).toLocalTime().dayFraction(), entry.detail.kind.color)
    }
    val newestId = entries.maxByOrNull(Entry::createdAt)?.id
    var settledId by remember { mutableStateOf(newestId) }
    val drop = remember { Animatable(1f) }
    LaunchedEffect(newestId) {
        if (newestId != null && newestId != settledId) {
            drop.snapTo(0f)
            settledId = newestId
            drop.animateTo(1f, tween(DROP_MILLIS))
        } else {
            settledId = newestId
        }
    }

    Column(modifier.clearAndSetSemantics { contentDescription = description }) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            val inset = 4.dp.toPx()
            val base = size.height - 4.dp.toPx()
            val width = size.width - inset * 2
            drawLine(line, Offset(0f, base), Offset(size.width, base), 2.dp.toPx(), StrokeCap.Round)
            marks.forEach { (id, fraction, color) ->
                val progress = if (id == newestId) drop.value else 1f
                val x = inset + width * fraction
                val bottom = (base - 5.dp.toPx()) * progress
                drawLine(
                    color = color,
                    start = Offset(x, bottom - 20.dp.toPx() * progress),
                    end = Offset(x, bottom),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        Box(Modifier.fillMaxWidth()) {
            (0..24 step 6).forEach { hour ->
                Text(
                    text = hour.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(BiasAlignment(horizontalBias = hour / 12f - 1f, verticalBias = 0f)),
                )
            }
        }
    }
}

private fun LocalTime.dayFraction(): Float = toSecondOfDay() / SECONDS_PER_DAY
