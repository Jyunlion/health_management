package io.github.jyunlion.healthhub.journal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
import io.github.jyunlion.healthhub.core.weight.Weight
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val METERS_PER_KILOMETER = 1_000.0

@get:StringRes
private val WorkoutKind.label: Int
    get() = when (this) {
        WorkoutKind.RUN -> R.string.workout_run
        WorkoutKind.RIDE -> R.string.workout_ride
        WorkoutKind.WALK -> R.string.workout_walk
        WorkoutKind.SWIM -> R.string.workout_swim
        WorkoutKind.STRENGTH -> R.string.workout_strength
        WorkoutKind.OTHER -> R.string.workout_other
    }

@Composable
fun FactLine(label: String, value: String, note: String?, modifier: Modifier = Modifier) {
    FactRow(
        label = label,
        value = value,
        note = note,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    )
}

@Composable
private fun FactRow(label: String, value: String, note: String?, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column {
            Text(value, style = MaterialTheme.typography.bodyLarge)
            if (note != null) SecondaryText(note)
        }
    }
}

@Composable
private fun SecondaryText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@get:StringRes
val Source.label: Int
    get() = when (this) {
        Source.GARMIN -> R.string.garmin_name
        Source.HEALTH_CONNECT -> R.string.health_connect_name
    }

@Composable
fun SyncedLines(summary: SyncedSummary, modifier: Modifier = Modifier) {
    val day = summary.day
    val missing = stringResource(R.string.no_data)
    val withSource = summary.updates.size > 1
    val line = Modifier.padding(vertical = 8.dp)
    Column(modifier) {
        SleepLine(day.sleep, missing, withSource, line)
        StepsLine(day.steps, missing, withSource, line)
        WorkoutLine(day.workouts, missing, withSource, line)
        summary.updates.forEach { update ->
            val name = stringResource(update.source.label)
            SecondaryText(
                text = update.updatedAt?.let { stringResource(R.string.synced_source, name, it.momentText(day.date)) }
                    ?: stringResource(R.string.synced_never, name),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (summary.updates.any(SourceUpdate::hasProblem)) SecondaryText(stringResource(R.string.synced_problem))
        summary.garminKeyEnds?.let { SecondaryText(stringResource(R.string.synced_key_ends, it.dateText(day.date))) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun SyncedWeightLine(day: SyncedDay, modifier: Modifier = Modifier) {
    day.weight?.let {
        FactLine(
            label = stringResource(R.string.weight_label),
            value = stringResource(R.string.weight_value, it.value.kilograms),
            note = it.sourceNote(true),
            modifier = modifier,
        )
    }
}

@Composable
fun SyncedDayLines(day: SyncedDay, modifier: Modifier = Modifier) {
    val line = Modifier.padding(vertical = 4.dp)
    Column(modifier) {
        SleepLine(day.sleep, null, true, line)
        StepsLine(day.steps, null, true, line)
        day.restingHeartRate?.let {
            FactLine(
                label = stringResource(R.string.resting_heart_rate_label),
                value = stringResource(R.string.heart_rate_value, it.value),
                note = it.sourceNote(true),
                modifier = line,
            )
        }
        day.burned?.let { BurnedLine(it, line) }
        SyncedWeightLine(day, line)
        WorkoutLine(day.workouts, null, true, line)
    }
}

@Composable
private fun Sourced<*>.sourceNote(show: Boolean): String? = if (show) stringResource(source.label) else null

private fun notes(vararg parts: String?): String? = parts.filterNotNull().joinToString("、").ifEmpty { null }

@Composable
private fun SleepLine(sleep: Sourced<Sleep>?, missing: String?, withSource: Boolean, modifier: Modifier) {
    val value = sleep?.value?.asleep?.text() ?: missing ?: return
    val note = sleep?.let { notes(it.value.rangeText(), it.value.awakeText(), it.value.scoreText(), it.sourceNote(withSource)) }
    FactLine(stringResource(R.string.sleep_label), value, note, modifier)
}

@Composable
private fun Sleep.rangeText(): String? {
    val zone = offset ?: return null
    val start = startedAt ?: return null
    val end = endedAt ?: return null
    return stringResource(R.string.sleep_range, start.timeText(zone), end.timeText(zone))
}

@Composable
private fun Sleep.awakeText(): String? =
    awake?.takeIf { it.toMinutes() > 0 }?.let { stringResource(R.string.sleep_awake, it.text()) }

@Composable
private fun Sleep.scoreText(): String? = score?.let { stringResource(R.string.sleep_score, it) }

@Composable
private fun StepsLine(steps: Sourced<Int>?, missing: String?, withSource: Boolean, modifier: Modifier) {
    val value = steps?.let { stringResource(R.string.steps_value, it.value) } ?: missing ?: return
    FactLine(stringResource(R.string.steps_label), value, steps?.sourceNote(withSource), modifier)
}

@Composable
fun LatestWeightLine(
    weight: ShownWeight?,
    shown: Boolean,
    today: LocalDate,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = when (weight) {
        is ShownWeight.Manual -> stringResource(R.string.source_manual)
        is ShownWeight.Synced -> stringResource(weight.reading.source.label)
        null -> null
    }
    val measured = weight?.date?.takeIf { it != today }
        ?.let { stringResource(R.string.measured_on, it.dateText(today)) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        if (shown) {
            FactLine(
                label = stringResource(R.string.weight_label),
                value = weight?.let { stringResource(R.string.weight_value, it.kilograms) }
                    ?: stringResource(R.string.weight_none),
                note = notes(measured, source),
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        TextButton(onClick = onAdd) { Text(stringResource(R.string.weight_add)) }
    }
}

@Composable
fun ManualWeightLine(weight: Weight, onOpen: (Weight) -> Unit) {
    Surface(onClick = { onOpen(weight) }, color = MaterialTheme.colorScheme.surface) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(weight.measuredAt.timeText(weight.zone), style = MaterialTheme.typography.bodyLarge)
            FactRow(
                label = stringResource(R.string.weight_label),
                value = stringResource(R.string.weight_value, weight.kilograms),
                note = stringResource(R.string.source_manual),
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun WorkoutLine(
    workouts: List<Sourced<Workout>>,
    missing: String?,
    withSource: Boolean,
    modifier: Modifier,
) {
    if (workouts.isEmpty() && missing == null) return
    val lines = workouts.map { it.value.text() }
    val sources = workouts.map(Sourced<Workout>::source).distinct().sorted().map { stringResource(it.label) }
    FactLine(
        label = stringResource(R.string.workout_label),
        value = lines.joinToString("\n").ifEmpty { missing.orEmpty() },
        note = if (withSource) notes(*sources.toTypedArray()) else null,
        modifier = modifier,
    )
}

@Composable
private fun Workout.text(): String = listOfNotNull(
    stringResource(kind.label),
    distanceMeters?.let { stringResource(R.string.distance_value, it / METERS_PER_KILOMETER) },
    duration?.text(),
).joinToString("　")

@Composable
internal fun Duration.text(): String {
    val minutes = toMinutes()
    return if (minutes >= 60) {
        stringResource(R.string.duration_hours, minutes / 60, minutes % 60)
    } else {
        stringResource(R.string.duration_minutes, minutes)
    }
}

fun Instant.momentText(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    val date = atZone(zone).toLocalDate()
    return if (date == today) "${timeText(zone)} " else "${date.dateText(today)} ${timeText(zone)} "
}
