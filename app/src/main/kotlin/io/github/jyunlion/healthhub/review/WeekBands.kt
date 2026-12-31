package io.github.jyunlion.healthhub.review

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.journal.HourLabels
import io.github.jyunlion.healthhub.journal.color
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.dayFraction
import io.github.jyunlion.healthhub.ui.Muted
import io.github.jyunlion.healthhub.ui.dayBand
import io.github.jyunlion.healthhub.ui.widthOf
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DATE_CHARACTERS = 6f
private val shortDay = DateTimeFormatter.ofPattern("d 日（EEEEE）", Locale.TAIWAN)

@Composable
fun WeekBands(state: WeekState, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.days.forEach { day -> DayBand(day, isAhead = day.date > state.today) }
        Row(Modifier.clearAndSetSemantics {}) {
            Spacer(Modifier.width(dateWidth()))
            HourLabels(Modifier.weight(1f))
        }
    }
}

@Composable
private fun dateWidth(): Dp = widthOf(DATE_CHARACTERS, MaterialTheme.typography.bodyMedium)

@Composable
private fun DayBand(day: WeekDay, isAhead: Boolean) {
    val count = when {
        isAhead -> stringResource(R.string.week_day_ahead)
        day.entries.isEmpty() -> stringResource(R.string.week_nothing)
        else -> stringResource(R.string.week_day_entries, day.entries.size)
    }
    val description = stringResource(R.string.week_day_description, day.date.dateText(), count)
    val outline = MaterialTheme.colorScheme.outlineVariant
    val ground = MaterialTheme.colorScheme.background
    val marks = day.entries.sortedBy(Entry::occurredAt).map { it.dayFraction() to it.detail.kind.color }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        Muted(shortDay.format(day.date), Modifier.width(dateWidth()))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 24.dp),
        ) {
            Canvas(Modifier.matchParentSize()) {
                val corner = CornerRadius(size.height / 2)
                if (marks.isEmpty()) {
                    val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    drawRoundRect(outline, cornerRadius = corner, style = Stroke(1.5.dp.toPx(), pathEffect = dashes))
                } else {
                    drawRoundRect(dayBand, cornerRadius = corner)
                }
                marks.forEach { (fraction, color) ->
                    val place = Offset(size.width * fraction, size.height / 2)
                    drawCircle(ground, 8.5.dp.toPx(), place)
                    drawCircle(color, 6.dp.toPx(), place)
                }
            }
            if (day.entries.isEmpty() && !isAhead) Muted(count, Modifier.padding(horizontal = 8.dp))
        }
    }
}
