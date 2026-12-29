package io.github.jyunlion.healthhub.journal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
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
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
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

@Composable
fun SyncedLines(summary: SyncedSummary, modifier: Modifier = Modifier) {
    val day = summary.day
    val missing = stringResource(R.string.no_data)
    val line = Modifier.padding(vertical = 8.dp)
    Column(modifier) {
        SleepLine(day.sleep, missing, line)
        StepsLine(day.activity?.steps, missing, line)
        WeightLine(summary.latestWeight, day.date, missing, line)
        WorkoutLine(day.workouts, missing, line)
        val updated = summary.updatedAt?.let {
            stringResource(R.string.synced_source, it.momentText(day.date))
        } ?: stringResource(R.string.synced_never)
        SecondaryText(updated, Modifier.padding(top = 4.dp))
        if (summary.hasProblem) SecondaryText(stringResource(R.string.synced_problem))
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun SyncedDayLines(day: SyncedDay, modifier: Modifier = Modifier) {
    val line = Modifier.padding(vertical = 4.dp)
    Column(modifier) {
        SleepLine(day.sleep, null, line)
        StepsLine(day.activity?.steps, null, line)
        day.activity?.restingHeartRate?.let {
            FactLine(
                label = stringResource(R.string.resting_heart_rate_label),
                value = stringResource(R.string.heart_rate_value, it),
                note = null,
                modifier = line,
            )
        }
        WeightLine(day.weight, day.date, null, line)
        WorkoutLine(day.workouts, null, line)
    }
}

@Composable
private fun SleepLine(sleep: Sleep?, missing: String?, modifier: Modifier) {
    val value = sleep?.asleep?.text() ?: missing ?: return
    FactLine(stringResource(R.string.sleep_label), value, sleep?.note(), modifier)
}

@Composable
private fun Sleep.note(): String? {
    val zone = offset
    val start = startedAt
    val end = endedAt
    val range = if (zone != null && start != null && end != null) {
        stringResource(R.string.sleep_range, start.timeText(zone), end.timeText(zone))
    } else {
        null
    }
    return listOfNotNull(range, score?.let { stringResource(R.string.sleep_score, it) })
        .joinToString("、")
        .ifEmpty { null }
}

@Composable
private fun StepsLine(steps: Int?, missing: String?, modifier: Modifier) {
    val value = steps?.let { stringResource(R.string.steps_value, it) } ?: missing ?: return
    FactLine(stringResource(R.string.steps_label), value, null, modifier)
}

@Composable
private fun WeightLine(weight: WeightReading?, today: LocalDate, missing: String?, modifier: Modifier) {
    val value = weight?.let { stringResource(R.string.weight_value, it.kilograms) } ?: missing ?: return
    val note = weight?.date?.takeIf { it != today }?.let { stringResource(R.string.measured_on, it.dateText(today)) }
    FactLine(stringResource(R.string.weight_label), value, note, modifier)
}

@Composable
private fun WorkoutLine(workouts: List<Workout>, missing: String?, modifier: Modifier) {
    if (workouts.isEmpty() && missing == null) return
    val lines = workouts.map { it.text() }
    FactLine(
        label = stringResource(R.string.workout_label),
        value = lines.joinToString("\n").ifEmpty { missing.orEmpty() },
        note = null,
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
private fun Duration.text(): String {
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
