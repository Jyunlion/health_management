package io.github.jyunlion.healthhub.synced

import android.database.sqlite.SQLiteException
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private val taipei = ZoneOffset.ofHours(8)

private fun LocalDate.at(hour: Int, minute: Int): Instant = atTime(hour, minute).toInstant(taipei)

fun sampleSleep(date: LocalDate) = Sleep(
    date = date,
    asleep = Duration.ofMinutes(432),
    startedAt = date.minusDays(1).at(23, 40),
    endedAt = date.at(7, 5),
    offset = taipei,
    deep = Duration.ofMinutes(80),
    light = Duration.ofMinutes(262),
    rem = Duration.ofMinutes(90),
    awake = null,
    score = 82,
)

fun sampleWorkout(date: LocalDate) =
    Workout("11", WorkoutKind.RUN, "Run", date.at(8, 0), taipei, Duration.ofMinutes(32), 5_200.0, 140, 165)

fun sampleWeight(date: LocalDate) = WeightReading("21", date.at(7, 30), date, 60.5)

fun sampleDay(date: LocalDate, source: Source = Source.GARMIN) = SyncedDay(
    date = date,
    steps = Sourced(source, 8_123),
    restingHeartRate = Sourced(source, 55),
    sleep = Sourced(source, sampleSleep(date)),
    workouts = listOf(Sourced(source, sampleWorkout(date))),
    weight = Sourced(source, sampleWeight(date)),
)

class FakeSyncedRepository : SyncedRepository {
    val days = MutableStateFlow<Map<LocalDate, SyncedDay>>(emptyMap())
    val states = MutableStateFlow<Map<Dataset, DatasetStatus>>(emptyMap())
    val otherStates = MutableStateFlow<Map<Dataset, DatasetStatus>>(emptyMap())
    val batches = mutableListOf<SyncBatch>()
    val goal = MutableStateFlow<Sourced<EnergyGoal>?>(null)
    var failing = false

    override fun day(date: LocalDate): Flow<SyncedDay> = days.map { it[date] ?: SyncedDay(date) }

    override fun recentDays(days: Int): Flow<List<SyncedDay>> =
        this.days.map { all -> all.values.sortedByDescending(SyncedDay::date).take(days) }

    override fun recentWeightDays(days: Int): Flow<List<SyncedDay>> = this.days.map { all ->
        all.values.filter { it.weight != null }.sortedByDescending(SyncedDay::date).take(days)
    }

    override fun between(dates: ClosedRange<LocalDate>): Flow<List<SyncedDay>> =
        days.map { all -> all.values.filter { it.date in dates } }

    override fun latestWeight(): Flow<Sourced<WeightReading>?> =
        days.map { all -> all.values.mapNotNull(SyncedDay::weight).maxByOrNull { it.value.measuredAt } }

    override fun energyGoal(): Flow<Sourced<EnergyGoal>?> = goal

    override fun statuses(source: Source): Flow<Map<Dataset, DatasetStatus>> = statesOf(source)

    private fun statesOf(source: Source) = if (source == Source.GARMIN) states else otherStates

    override suspend fun replace(source: Source, batch: SyncBatch, syncedAt: Instant) {
        if (failing) throw SQLiteException("disk full")
        batches += batch
        statesOf(source).update {
            it + (batch.dataset to DatasetStatus(syncedAt, syncedAt, batch.dates.endInclusive, null, null))
        }
    }

    override suspend fun recordFailure(source: Source, dataset: Dataset, error: SyncError, attemptedAt: Instant) {
        if (failing) throw SQLiteException("disk full")
        statesOf(source).update { all ->
            val known = all[dataset]
            all + (
                dataset to DatasetStatus(attemptedAt, known?.lastSuccessAt, known?.syncedThrough, error, null)
                )
        }
    }

    override suspend fun clearErrors(source: Source) = statesOf(source).update { all ->
        all.filterValues { it.lastSuccessAt != null }.mapValues { it.value.copy(error = null) }
    }

    override suspend fun deleteAll(source: Source) {
        days.value = emptyMap()
        statesOf(source).value = emptyMap()
    }
}
