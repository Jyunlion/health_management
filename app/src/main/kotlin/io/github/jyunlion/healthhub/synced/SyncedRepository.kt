package io.github.jyunlion.healthhub.synced

import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

enum class Dataset { SLEEP, ACTIVITY, WORKOUT, WEIGHT, ENERGY_GOAL }

val Source.datasets: List<Dataset>
    get() = when (this) {
        Source.GARMIN -> Dataset.entries
        Source.HEALTH_CONNECT -> Dataset.entries - Dataset.ENERGY_GOAL
    }

enum class SyncError { OFFLINE, KEY_REJECTED, RATE_LIMITED, NOT_ALLOWED, SERVER, UNEXPECTED_RESPONSE, NOT_STORED }

data class DatasetStatus(
    val attemptedAt: Instant,
    val lastSuccessAt: Instant?,
    val syncedThrough: LocalDate?,
    val error: SyncError?,
    val latestDate: LocalDate?,
)

sealed interface SyncBatch {
    val dataset: Dataset
    val dates: ClosedRange<LocalDate>

    data class Sleeps(override val dates: ClosedRange<LocalDate>, val items: List<Sleep>) : SyncBatch {
        override val dataset get() = Dataset.SLEEP
    }

    data class Activities(override val dates: ClosedRange<LocalDate>, val items: List<DailyActivity>) : SyncBatch {
        override val dataset get() = Dataset.ACTIVITY
    }

    data class Workouts(override val dates: ClosedRange<LocalDate>, val items: List<Workout>) : SyncBatch {
        override val dataset get() = Dataset.WORKOUT
    }

    data class Weights(override val dates: ClosedRange<LocalDate>, val items: List<WeightReading>) : SyncBatch {
        override val dataset get() = Dataset.WEIGHT
    }

    data class Goal(override val dates: ClosedRange<LocalDate>, val item: EnergyGoal?) : SyncBatch {
        override val dataset get() = Dataset.ENERGY_GOAL
    }
}

interface SyncedRepository {
    fun day(date: LocalDate): Flow<SyncedDay>

    fun recentDays(days: Int): Flow<List<SyncedDay>>

    fun recentWeightDays(days: Int): Flow<List<SyncedDay>>

    fun between(dates: ClosedRange<LocalDate>): Flow<List<SyncedDay>>

    fun latestWeight(): Flow<Sourced<WeightReading>?>

    fun energyGoal(): Flow<Sourced<EnergyGoal>?>

    fun statuses(source: Source): Flow<Map<Dataset, DatasetStatus>>

    suspend fun replace(source: Source, batch: SyncBatch, syncedAt: Instant)

    suspend fun recordFailure(source: Source, dataset: Dataset, error: SyncError, attemptedAt: Instant)

    suspend fun clearErrors(source: Source)

    suspend fun deleteAll(source: Source)
}
