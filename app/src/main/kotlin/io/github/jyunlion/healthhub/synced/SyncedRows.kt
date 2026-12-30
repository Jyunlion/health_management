package io.github.jyunlion.healthhub.synced

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.EnergyBurned
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Entity(tableName = "daily_activities", primaryKeys = ["source", "local_date"])
data class DailyActivityRow(
    val source: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    val steps: Int?,
    @ColumnInfo(name = "resting_heart_rate") val restingHeartRate: Int?,
    @ColumnInfo(name = "burned_kcal") val burnedKcal: Int?,
    @ColumnInfo(name = "burned_active_kcal") val burnedActiveKcal: Int?,
    @ColumnInfo(name = "burned_resting_kcal") val burnedRestingKcal: Int?,
)

@Entity(tableName = "energy_goals")
data class EnergyGoalRow(
    @PrimaryKey val source: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    val kcal: Int,
)

@Entity(tableName = "sleeps", primaryKeys = ["source", "local_date"])
data class SleepRow(
    val source: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "asleep_seconds") val asleepSeconds: Long,
    @ColumnInfo(name = "started_at") val startedAt: Long?,
    @ColumnInfo(name = "ended_at") val endedAt: Long?,
    @ColumnInfo(name = "offset_seconds") val offsetSeconds: Int?,
    @ColumnInfo(name = "deep_seconds") val deepSeconds: Long?,
    @ColumnInfo(name = "light_seconds") val lightSeconds: Long?,
    @ColumnInfo(name = "rem_seconds") val remSeconds: Long?,
    @ColumnInfo(name = "awake_seconds") val awakeSeconds: Long?,
    val score: Int?,
)

@Entity(tableName = "workouts", primaryKeys = ["source", "external_id"], indices = [Index("local_date")])
data class WorkoutRow(
    val source: String,
    @ColumnInfo(name = "external_id") val externalId: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    val kind: String,
    val name: String?,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "offset_seconds") val offsetSeconds: Int,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Long?,
    @ColumnInfo(name = "distance_meters") val distanceMeters: Double?,
    @ColumnInfo(name = "average_heart_rate") val averageHeartRate: Int?,
    @ColumnInfo(name = "max_heart_rate") val maxHeartRate: Int?,
)

@Entity(tableName = "weights", primaryKeys = ["source", "external_id"], indices = [Index("local_date")])
data class WeightRow(
    val source: String,
    @ColumnInfo(name = "external_id") val externalId: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "measured_at") val measuredAt: Long,
    val kilograms: Double,
)

@Entity(tableName = "sync_states", primaryKeys = ["source", "dataset"])
data class SyncStateRow(
    val source: String,
    val dataset: String,
    @ColumnInfo(name = "attempted_at") val attemptedAt: Long,
    @ColumnInfo(name = "last_success_at") val lastSuccessAt: Long?,
    @ColumnInfo(name = "synced_through") val syncedThrough: String?,
    val error: String?,
)

fun DailyActivity.toRow(source: String) = DailyActivityRow(
    source = source,
    localDate = date.toString(),
    steps = steps,
    restingHeartRate = restingHeartRate,
    burnedKcal = burned?.total,
    burnedActiveKcal = burned?.active,
    burnedRestingKcal = burned?.resting,
)

fun DailyActivityRow.toModel() = DailyActivity(
    date = LocalDate.parse(localDate),
    steps = steps,
    restingHeartRate = restingHeartRate,
    burned = burnedKcal?.let { EnergyBurned(it, burnedActiveKcal, burnedRestingKcal) },
)

fun EnergyGoal.toRow(source: String) = EnergyGoalRow(source, date.toString(), kcal)

fun EnergyGoalRow.toModel() = EnergyGoal(LocalDate.parse(localDate), kcal)

fun Sleep.toRow(source: String) = SleepRow(
    source = source,
    localDate = date.toString(),
    asleepSeconds = asleep.seconds,
    startedAt = startedAt?.toEpochMilli(),
    endedAt = endedAt?.toEpochMilli(),
    offsetSeconds = offset?.totalSeconds,
    deepSeconds = deep?.seconds,
    lightSeconds = light?.seconds,
    remSeconds = rem?.seconds,
    awakeSeconds = awake?.seconds,
    score = score,
)

fun SleepRow.toModel() = Sleep(
    date = LocalDate.parse(localDate),
    asleep = Duration.ofSeconds(asleepSeconds),
    startedAt = startedAt?.let(Instant::ofEpochMilli),
    endedAt = endedAt?.let(Instant::ofEpochMilli),
    offset = offsetSeconds?.let(ZoneOffset::ofTotalSeconds),
    deep = deepSeconds?.let(Duration::ofSeconds),
    light = lightSeconds?.let(Duration::ofSeconds),
    rem = remSeconds?.let(Duration::ofSeconds),
    awake = awakeSeconds?.let(Duration::ofSeconds),
    score = score,
)

fun Workout.toRow(source: String) = WorkoutRow(
    source = source,
    externalId = externalId,
    localDate = date.toString(),
    kind = kind.name,
    name = name,
    startedAt = startedAt.toEpochMilli(),
    offsetSeconds = offset.totalSeconds,
    durationSeconds = duration?.seconds,
    distanceMeters = distanceMeters,
    averageHeartRate = averageHeartRate,
    maxHeartRate = maxHeartRate,
)

fun WorkoutRow.toModel() = Workout(
    externalId = externalId,
    kind = WorkoutKind.valueOf(kind),
    name = name,
    startedAt = Instant.ofEpochMilli(startedAt),
    offset = ZoneOffset.ofTotalSeconds(offsetSeconds),
    duration = durationSeconds?.let(Duration::ofSeconds),
    distanceMeters = distanceMeters,
    averageHeartRate = averageHeartRate,
    maxHeartRate = maxHeartRate,
)

fun WeightReading.toRow(source: String) =
    WeightRow(source, externalId, date.toString(), measuredAt.toEpochMilli(), kilograms)

fun WeightRow.toModel() =
    WeightReading(externalId, Instant.ofEpochMilli(measuredAt), LocalDate.parse(localDate), kilograms)
