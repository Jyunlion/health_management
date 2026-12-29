package io.github.jyunlion.healthhub.healthconnect

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.WeightRecord
import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

object HealthConnectRecords {
    private val asleepStages = setOf(
        SleepSessionRecord.STAGE_TYPE_SLEEPING,
        SleepSessionRecord.STAGE_TYPE_LIGHT,
        SleepSessionRecord.STAGE_TYPE_DEEP,
        SleepSessionRecord.STAGE_TYPE_REM,
    )
    private val awakeStages = setOf(
        SleepSessionRecord.STAGE_TYPE_AWAKE,
        SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
        SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
    )

    fun activity(date: LocalDate, steps: Long?, restingHeartRate: Long?): DailyActivity? =
        if (steps == null && restingHeartRate == null) {
            null
        } else {
            DailyActivity(date, steps?.toInt(), restingHeartRate?.toInt())
        }

    fun mainSleeps(sessions: List<SleepSessionRecord>, zone: ZoneId): List<Sleep> =
        sessions.map { sleep(it, zone) }
            .filterNot { it.asleep.isZero }
            .groupBy(Sleep::date)
            .map { (_, sameDay) -> sameDay.maxBy(Sleep::asleep) }

    fun distinctSessions(sessions: List<ExerciseSessionRecord>): List<ExerciseSessionRecord> =
        sessions.sortedByDescending { Duration.between(it.startTime, it.endTime) }
            .fold(emptyList()) { kept, session ->
                val repeated = kept.any {
                    it.metadata.dataOrigin != session.metadata.dataOrigin && overlapsMostOf(it, session)
                }
                if (repeated) kept else kept + session
            }

    fun workout(session: ExerciseSessionRecord, distanceMeters: Double?, zone: ZoneId) = Workout(
        externalId = session.metadata.id,
        kind = kind(session.exerciseType),
        name = session.title?.trim()?.ifEmpty { null },
        startedAt = session.startTime,
        offset = session.startZoneOffset ?: zone.offsetAt(session.startTime),
        duration = Duration.between(session.startTime, session.endTime),
        distanceMeters = distanceMeters?.takeIf { it > 0 },
        averageHeartRate = null,
        maxHeartRate = null,
    )

    fun weight(record: WeightRecord, zone: ZoneId) = WeightReading(
        externalId = record.metadata.id,
        measuredAt = record.time,
        date = record.time.atOffset(record.zoneOffset ?: zone.offsetAt(record.time)).toLocalDate(),
        kilograms = record.weight.inKilograms,
    )

    fun kind(type: Int): WorkoutKind = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
        -> WorkoutKind.RUN
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY,
        -> WorkoutKind.RIDE
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING,
        -> WorkoutKind.WALK
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER,
        -> WorkoutKind.SWIM
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
        -> WorkoutKind.STRENGTH
        else -> WorkoutKind.OTHER
    }

    private fun sleep(session: SleepSessionRecord, zone: ZoneId): Sleep {
        val offset = session.endZoneOffset ?: zone.offsetAt(session.endTime)
        val inBed = Duration.between(session.startTime, session.endTime)
        val asleep = session.total(asleepStages)
        return Sleep(
            date = session.endTime.atOffset(offset).toLocalDate(),
            asleep = asleep ?: (inBed - (session.total(awakeStages) ?: Duration.ZERO)),
            startedAt = session.startTime,
            endedAt = session.endTime,
            offset = offset,
            deep = session.total(setOf(SleepSessionRecord.STAGE_TYPE_DEEP)),
            light = session.total(setOf(SleepSessionRecord.STAGE_TYPE_LIGHT)),
            rem = session.total(setOf(SleepSessionRecord.STAGE_TYPE_REM)),
            awake = session.total(awakeStages),
            score = null,
        )
    }

    private fun SleepSessionRecord.total(types: Set<Int>): Duration? = stages
        .filter { it.stage in types }
        .map { Duration.between(it.startTime, it.endTime) }
        .reduceOrNull(Duration::plus)

    private fun overlapsMostOf(longer: ExerciseSessionRecord, shorter: ExerciseSessionRecord): Boolean {
        val start = maxOf(longer.startTime, shorter.startTime)
        val end = minOf(longer.endTime, shorter.endTime)
        return Duration.between(start, end).multipliedBy(2) >= Duration.between(shorter.startTime, shorter.endTime)
    }

    private fun ZoneId.offsetAt(instant: Instant): ZoneOffset = rules.getOffset(instant)
}
