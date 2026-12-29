package io.github.jyunlion.healthhub.core.synced

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

enum class Source { GARMIN }

enum class WorkoutKind { RUN, RIDE, WALK, SWIM, STRENGTH, OTHER }

data class DailyActivity(val date: LocalDate, val steps: Int?, val restingHeartRate: Int?)

data class Sleep(
    val date: LocalDate,
    val asleep: Duration,
    val startedAt: Instant?,
    val endedAt: Instant?,
    val offset: ZoneOffset?,
    val deep: Duration?,
    val light: Duration?,
    val rem: Duration?,
    val awake: Duration?,
    val score: Int?,
)

data class Workout(
    val externalId: String,
    val kind: WorkoutKind,
    val name: String?,
    val startedAt: Instant,
    val offset: ZoneOffset,
    val duration: Duration?,
    val distanceMeters: Double?,
    val averageHeartRate: Int?,
    val maxHeartRate: Int?,
) {
    val date: LocalDate get() = startedAt.atOffset(offset).toLocalDate()
}

data class WeightReading(
    val externalId: String,
    val measuredAt: Instant,
    val date: LocalDate,
    val kilograms: Double,
)

data class SyncedDay(
    val date: LocalDate,
    val activity: DailyActivity? = null,
    val sleep: Sleep? = null,
    val workouts: List<Workout> = emptyList(),
    val weight: WeightReading? = null,
)
