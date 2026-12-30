package io.github.jyunlion.healthhub.journal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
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
import io.github.jyunlion.healthhub.ui.Muted
import io.github.jyunlion.healthhub.ui.dayFraction

private const val DROP_MILLIS = 420
private val FALL = 90.dp

@Composable
fun DayStrip(entries: List<Entry>, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.strip_description, entries.size)
    val line = MaterialTheme.colorScheme.outline
    val ground = MaterialTheme.colorScheme.background
    val marks = entries.sortedBy(Entry::occurredAt).map { Triple(it.id, it.dayFraction(), it.detail.kind.color) }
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
                .height(28.dp),
        ) {
            val middle = size.height / 2
            drawLine(line, Offset(0f, middle), Offset(size.width, middle), 3.dp.toPx(), StrokeCap.Round)
            marks.forEach { (id, fraction, color) ->
                val progress = if (id == newestId) drop.value else 1f
                val place = Offset(size.width * fraction, middle - FALL.toPx() * (1 - progress))
                drawCircle(ground, 9.dp.toPx(), place)
                drawCircle(color, 7.dp.toPx(), place)
            }
        }
        HourLabels()
    }
}

@Composable
fun HourLabels(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        (0..24 step 6).forEach { hour ->
            Muted(
                text = hour.toString(),
                modifier = Modifier.align(BiasAlignment(horizontalBias = hour / 12f - 1f, verticalBias = 0f)),
            )
        }
    }
}

fun Entry.dayFraction(): Float = occurredAt.atZone(zone).toLocalTime().dayFraction()
