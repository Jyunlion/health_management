package io.github.jyunlion.healthhub.journal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
import io.github.jyunlion.healthhub.core.weight.Weight
import io.github.jyunlion.healthhub.ui.Fact
import io.github.jyunlion.healthhub.ui.FactAction
import io.github.jyunlion.healthhub.ui.FactLine
import io.github.jyunlion.healthhub.ui.Muted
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

@get:StringRes
val Source.label: Int
    get() = when (this) {
        Source.GARMIN -> R.string.garmin_name
        Source.HEALTH_CONNECT -> R.string.health_connect_name
    }

@Composable
fun syncedFacts(summary: SyncedSummary): List<Fact> {
    val missing = stringResource(R.string.no_data)
    val withSource = summary.updates.size > 1
    return listOfNotNull(
        sleepFact(summary.day.sleep, missing, withSource),
        stepsFact(summary.day.steps, missing, withSource),
        workoutFact(summary.day.workouts, missing, withSource),
    )
}

@Composable
fun SyncedNotes(summary: SyncedSummary, modifier: Modifier = Modifier) {
    val today = summary.day.date
    Column(modifier) {
        summary.updates.forEach { update ->
            val name = stringResource(update.source.label)
            Muted(
                text = update.updatedAt?.let { stringResource(R.string.synced_source, name, it.momentText(today)) }
                    ?: stringResource(R.string.synced_never, name),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (summary.updates.any(SourceUpdate::hasProblem)) Muted(stringResource(R.string.synced_problem))
        summary.garminKeyEnds?.let { Muted(stringResource(R.string.synced_key_ends, it.dateText(today))) }
    }
}

@Composable
private fun syncedWeightFact(day: SyncedDay): Fact? = day.weight?.let {
    Fact(
        label = stringResource(R.string.weight_label),
        value = stringResource(R.string.weight_value, it.value.kilograms),
        note = it.sourceNote(true),
    )
}

@Composable
fun SyncedWeightLine(day: SyncedDay, modifier: Modifier = Modifier) {
    syncedWeightFact(day)?.let { FactLine(it, modifier) }
}

@Composable
fun SyncedDayLines(day: SyncedDay, modifier: Modifier = Modifier) {
    val heartRate = day.restingHeartRate?.let {
        Fact(
            label = stringResource(R.string.resting_heart_rate_label),
            value = stringResource(R.string.heart_rate_value, it.value),
            note = it.sourceNote(true),
        )
    }
    val facts = listOfNotNull(
        sleepFact(day.sleep, null, true),
        stepsFact(day.steps, null, true),
        heartRate,
        day.burned?.let { burnedFact(it) },
        syncedWeightFact(day),
        workoutFact(day.workouts, null, true),
    )
    Column(modifier) { facts.forEach { FactLine(it, Modifier.padding(vertical = 4.dp)) } }
}

@Composable
private fun Sourced<*>.sourceNote(show: Boolean): String? = if (show) stringResource(source.label) else null

private fun notes(vararg parts: String?): String? = parts.filterNotNull().joinToString("、").ifEmpty { null }

@Composable
private fun sleepFact(sleep: Sourced<Sleep>?, missing: String?, withSource: Boolean): Fact? {
    val value = sleep?.value?.asleep?.text() ?: missing ?: return null
    val note = sleep?.let { notes(it.value.rangeText(), it.value.awakeText(), it.value.scoreText(), it.sourceNote(withSource)) }
    return Fact(stringResource(R.string.sleep_label), value, note)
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
private fun stepsFact(steps: Sourced<Int>?, missing: String?, withSource: Boolean): Fact? {
    val value = steps?.let { stringResource(R.string.steps_value, it.value) } ?: missing ?: return null
    return Fact(stringResource(R.string.steps_label), value, steps?.sourceNote(withSource))
}

@Composable
private fun latestWeightFact(weight: ShownWeight?, today: LocalDate, onAdd: () -> Unit): Fact {
    val source = when (weight) {
        is ShownWeight.Manual -> stringResource(R.string.source_manual)
        is ShownWeight.Synced -> stringResource(weight.reading.source.label)
        null -> null
    }
    val measured = weight?.date?.takeIf { it != today }
        ?.let { stringResource(R.string.measured_on, it.dateText(today)) }
    return Fact(
        label = stringResource(R.string.weight_label),
        value = weight?.let { stringResource(R.string.weight_value, it.kilograms) } ?: stringResource(R.string.weight_none),
        note = notes(measured, source),
        action = FactAction(R.string.weight_add, onAdd),
    )
}

@Composable
fun weightFact(state: TodayState, onAdd: () -> Unit): Fact {
    val latest = latestWeightFact(state.weight, state.date, onAdd)
    val week = state.weekWeight ?: return latest
    val days = stringResource(R.string.weight_week_days, week.days)
    val before = week.before?.let { stringResource(R.string.weight_week_before, it) }
    val change = week.change?.let {
        if (it == 0.0) stringResource(R.string.weight_week_same) else stringResource(R.string.weight_change, it)
    }
    return latest.copy(
        label = stringResource(R.string.weight_week_label),
        value = stringResource(R.string.weight_value, week.kilograms),
        note = listOfNotNull(
            notes(days, before, change),
            notes(stringResource(R.string.weight_latest, latest.value), latest.note),
        ).joinToString("\n"),
        isWide = true,
    )
}

@Composable
fun ManualWeightLine(weight: Weight, onOpen: (Weight) -> Unit) {
    Surface(onClick = { onOpen(weight) }, color = Color.Transparent) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(weight.measuredAt.timeText(weight.zone), style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.weight_label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column {
                    Text(stringResource(R.string.weight_value, weight.kilograms), style = MaterialTheme.typography.bodyLarge)
                    Muted(stringResource(R.string.source_manual))
                }
            }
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
private fun workoutFact(workouts: List<Sourced<Workout>>, missing: String?, withSource: Boolean): Fact? {
    if (workouts.isEmpty() && missing == null) return null
    val lines = workouts.map { it.value.text() }
    val sources = workouts.map(Sourced<Workout>::source).distinct().sorted().map { stringResource(it.label) }
    return Fact(
        label = stringResource(R.string.workout_label),
        value = lines.joinToString("\n").ifEmpty { missing.orEmpty() },
        note = if (withSource) notes(*sources.toTypedArray()) else null,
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
