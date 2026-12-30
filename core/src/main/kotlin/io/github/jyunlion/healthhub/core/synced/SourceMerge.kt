package io.github.jyunlion.healthhub.core.synced

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

object SourceMerge {
    private const val SAME_WORKOUT_OVERLAP = 0.5
    private val sameStart: Duration = Duration.ofMinutes(5)

    fun day(
        date: LocalDate,
        activities: List<Sourced<DailyActivity>>,
        sleeps: List<Sourced<Sleep>>,
        workouts: List<Sourced<Workout>>,
        weights: List<Sourced<WeightReading>>,
    ) = SyncedDay(
        date = date,
        steps = activities.preferred(DailyActivity::steps),
        restingHeartRate = activities.preferred(DailyActivity::restingHeartRate),
        sleep = sleeps.preferred { it },
        workouts = workouts(workouts),
        weight = latestWeight(weights),
        burned = activities.preferred(DailyActivity::burned),
    )

    fun workouts(all: List<Sourced<Workout>>): List<Sourced<Workout>> =
        all.sortedBy(Sourced<Workout>::source)
            .fold(emptyList<Sourced<Workout>>()) { kept, candidate ->
                val repeated = kept.any { it.source != candidate.source && isSame(it.value, candidate.value) }
                if (repeated) kept else kept + candidate
            }
            .sortedByDescending { it.value.startedAt }

    fun latestWeight(all: List<Sourced<WeightReading>>): Sourced<WeightReading>? =
        all.sortedBy(Sourced<WeightReading>::source).maxByOrNull { it.value.measuredAt }

    private fun <T, R : Any> List<Sourced<T>>.preferred(value: (T) -> R?): Sourced<R>? =
        sortedBy(Sourced<T>::source).firstNotNullOfOrNull { item ->
            value(item.value)?.let { Sourced(item.source, it) }
        }

    private fun isSame(first: Workout, second: Workout): Boolean {
        val firstDuration = first.duration
        val secondDuration = second.duration
        if (firstDuration == null || secondDuration == null || minOf(firstDuration, secondDuration).isZero) {
            return Duration.between(first.startedAt, second.startedAt).abs() <= sameStart
        }
        val start: Instant = maxOf(first.startedAt, second.startedAt)
        val end: Instant = minOf(first.startedAt + firstDuration, second.startedAt + secondDuration)
        val overlap = Duration.between(start, end).toMillis().toDouble()
        return overlap / minOf(firstDuration, secondDuration).toMillis() >= SAME_WORKOUT_OVERLAP
    }
}
