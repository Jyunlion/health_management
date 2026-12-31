package io.github.jyunlion.healthhub.synced

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.SourceMerge
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.WeightReading
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class CoverageRow(
    val sleep: String?,
    val activity: String?,
    val workout: String?,
    val weight: String?,
    val goal: String?,
)

data class DateRow(@ColumnInfo(name = "local_date") val localDate: String)

@Dao
interface SyncedDao {
    @Query("SELECT * FROM daily_activities WHERE local_date BETWEEN :from AND :to")
    fun activities(from: String, to: String): Flow<List<DailyActivityRow>>

    @Query("SELECT * FROM sleeps WHERE local_date BETWEEN :from AND :to")
    fun sleeps(from: String, to: String): Flow<List<SleepRow>>

    @Query("SELECT * FROM workouts WHERE local_date BETWEEN :from AND :to ORDER BY started_at DESC")
    fun workouts(from: String, to: String): Flow<List<WorkoutRow>>

    @Query("SELECT * FROM weights WHERE local_date BETWEEN :from AND :to ORDER BY measured_at")
    fun weights(from: String, to: String): Flow<List<WeightRow>>

    @Query("SELECT * FROM weights WHERE measured_at = (SELECT MAX(measured_at) FROM weights)")
    fun latestWeights(): Flow<List<WeightRow>>

    @Query(
        "SELECT local_date FROM daily_activities UNION SELECT local_date FROM sleeps " +
            "UNION SELECT local_date FROM workouts UNION SELECT local_date FROM weights " +
            "ORDER BY local_date DESC LIMIT :days",
    )
    fun recentDates(days: Int): Flow<List<DateRow>>

    @Query("SELECT DISTINCT local_date FROM weights ORDER BY local_date DESC LIMIT :days")
    fun recentWeightDates(days: Int): Flow<List<DateRow>>

    @Query("SELECT * FROM energy_goals")
    fun goals(): Flow<List<EnergyGoalRow>>

    @Query("SELECT * FROM sync_states WHERE source = :source")
    fun states(source: String): Flow<List<SyncStateRow>>

    @Query(
        "SELECT (SELECT MAX(local_date) FROM sleeps WHERE source = :source) AS sleep, " +
            "(SELECT MAX(local_date) FROM daily_activities WHERE source = :source) AS activity, " +
            "(SELECT MAX(local_date) FROM workouts WHERE source = :source) AS workout, " +
            "(SELECT MAX(local_date) FROM weights WHERE source = :source) AS weight, " +
            "(SELECT local_date FROM energy_goals WHERE source = :source) AS goal",
    )
    fun coverage(source: String): Flow<CoverageRow>

    @Upsert
    suspend fun saveActivities(rows: List<DailyActivityRow>)

    @Upsert
    suspend fun saveSleeps(rows: List<SleepRow>)

    @Upsert
    suspend fun saveWorkouts(rows: List<WorkoutRow>)

    @Upsert
    suspend fun saveWeights(rows: List<WeightRow>)

    @Upsert
    suspend fun saveGoal(row: EnergyGoalRow)

    @Upsert
    suspend fun saveState(row: SyncStateRow)

    @Query(
        "UPDATE sync_states SET error = :error, attempted_at = :attemptedAt " +
            "WHERE source = :source AND dataset = :dataset",
    )
    suspend fun updateError(source: String, dataset: String, error: String, attemptedAt: Long): Int

    @Query("DELETE FROM daily_activities WHERE source = :source AND local_date BETWEEN :from AND :to")
    suspend fun deleteActivities(source: String, from: String, to: String)

    @Query("DELETE FROM sleeps WHERE source = :source AND local_date BETWEEN :from AND :to")
    suspend fun deleteSleeps(source: String, from: String, to: String)

    @Query("DELETE FROM workouts WHERE source = :source AND local_date BETWEEN :from AND :to")
    suspend fun deleteWorkouts(source: String, from: String, to: String)

    @Query("DELETE FROM weights WHERE source = :source AND local_date BETWEEN :from AND :to")
    suspend fun deleteWeights(source: String, from: String, to: String)

    @Query("DELETE FROM energy_goals WHERE source = :source")
    suspend fun deleteGoal(source: String)

    @Query("DELETE FROM sync_states WHERE source = :source AND last_success_at IS NULL")
    suspend fun deleteUnsyncedStates(source: String)

    @Query("UPDATE sync_states SET error = NULL WHERE source = :source AND error IS NOT NULL")
    suspend fun deleteErrors(source: String)

    @Transaction
    suspend fun clearErrors(source: String) {
        deleteUnsyncedStates(source)
        deleteErrors(source)
    }

    @Query("DELETE FROM sync_states WHERE source = :source")
    suspend fun deleteStates(source: String)

    @Transaction
    suspend fun replace(source: String, batch: SyncBatch, state: SyncStateRow) {
        val from = batch.dates.start.toString()
        val to = batch.dates.endInclusive.toString()
        when (batch) {
            is SyncBatch.Sleeps -> {
                deleteSleeps(source, from, to)
                saveSleeps(batch.items.map { it.toRow(source) })
            }
            is SyncBatch.Activities -> {
                deleteActivities(source, from, to)
                saveActivities(batch.items.map { it.toRow(source) })
            }
            is SyncBatch.Workouts -> {
                deleteWorkouts(source, from, to)
                saveWorkouts(batch.items.map { it.toRow(source) })
            }
            is SyncBatch.Weights -> {
                deleteWeights(source, from, to)
                saveWeights(batch.items.map { it.toRow(source) })
            }
            is SyncBatch.Goal -> {
                deleteGoal(source)
                batch.item?.let { saveGoal(it.toRow(source)) }
            }
        }
        saveState(state)
    }

    @Transaction
    suspend fun fail(source: String, dataset: String, error: String, attemptedAt: Long) {
        if (updateError(source, dataset, error, attemptedAt) == 0) {
            saveState(SyncStateRow(source, dataset, attemptedAt, null, null, error))
        }
    }

    @Transaction
    suspend fun deleteSource(source: String) {
        deleteActivities(source, FIRST_DATE, LAST_DATE)
        deleteSleeps(source, FIRST_DATE, LAST_DATE)
        deleteWorkouts(source, FIRST_DATE, LAST_DATE)
        deleteWeights(source, FIRST_DATE, LAST_DATE)
        deleteGoal(source)
        deleteStates(source)
    }

    companion object {
        const val FIRST_DATE = "0000-01-01"
        const val LAST_DATE = "9999-12-31"
    }
}

@Database(
    entities = [
        DailyActivityRow::class,
        SleepRow::class,
        WorkoutRow::class,
        WeightRow::class,
        EnergyGoalRow::class,
        SyncStateRow::class,
    ],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2, spec = ReadActivitiesAgain::class)],
)
abstract class SyncedDatabase : RoomDatabase() {
    abstract fun synced(): SyncedDao
}

class ReadActivitiesAgain : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL("UPDATE sync_states SET synced_through = NULL WHERE source = 'GARMIN' AND dataset = 'ACTIVITY'")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RoomSyncedRepository(private val dao: SyncedDao) : SyncedRepository {
    override fun day(date: LocalDate): Flow<SyncedDay> =
        days(date.toString(), date.toString()).map { it[date] ?: SyncedDay(date) }

    override fun recentDays(days: Int): Flow<List<SyncedDay>> = daysOn(dao.recentDates(days))

    override fun recentWeightDays(days: Int): Flow<List<SyncedDay>> = daysOn(dao.recentWeightDates(days))

    private fun daysOn(dates: Flow<List<DateRow>>): Flow<List<SyncedDay>> = dates.flatMapLatest { rows ->
        if (rows.isEmpty()) {
            flowOf(emptyList())
        } else {
            days(rows.last().localDate, rows.first().localDate)
                .map { found -> rows.mapNotNull { found[LocalDate.parse(it.localDate)] } }
        }
    }

    override fun between(dates: ClosedRange<LocalDate>): Flow<List<SyncedDay>> =
        days(dates.start.toString(), dates.endInclusive.toString()).map { it.values.toList() }

    override fun latestWeight(): Flow<Sourced<WeightReading>?> = dao.latestWeights().map { rows ->
        SourceMerge.latestWeight(rows.map { it.sourced(it.source, WeightRow::toModel) })
    }

    override fun energyGoal(): Flow<Sourced<EnergyGoal>?> = dao.goals().map { rows ->
        rows.map { it.sourced(it.source, EnergyGoalRow::toModel) }.minByOrNull(Sourced<EnergyGoal>::source)
    }

    override fun statuses(source: Source): Flow<Map<Dataset, DatasetStatus>> =
        combine(dao.states(source.name), dao.coverage(source.name)) { rows, coverage ->
            rows.associate { row ->
                val dataset = Dataset.valueOf(row.dataset)
                val latest = when (dataset) {
                    Dataset.SLEEP -> coverage.sleep
                    Dataset.ACTIVITY -> coverage.activity
                    Dataset.WORKOUT -> coverage.workout
                    Dataset.WEIGHT -> coverage.weight
                    Dataset.ENERGY_GOAL -> coverage.goal
                }
                dataset to DatasetStatus(
                    attemptedAt = Instant.ofEpochMilli(row.attemptedAt),
                    lastSuccessAt = row.lastSuccessAt?.let(Instant::ofEpochMilli),
                    syncedThrough = row.syncedThrough?.let(LocalDate::parse),
                    error = row.error?.let(SyncError::valueOf),
                    latestDate = latest?.let(LocalDate::parse),
                )
            }
        }

    override suspend fun replace(source: Source, batch: SyncBatch, syncedAt: Instant) {
        val at = syncedAt.toEpochMilli()
        val through = batch.dates.endInclusive.toString()
        dao.replace(source.name, batch, SyncStateRow(source.name, batch.dataset.name, at, at, through, null))
    }

    override suspend fun recordFailure(source: Source, dataset: Dataset, error: SyncError, attemptedAt: Instant) =
        dao.fail(source.name, dataset.name, error.name, attemptedAt.toEpochMilli())

    override suspend fun clearErrors(source: Source) = dao.clearErrors(source.name)

    override suspend fun deleteAll(source: Source) = dao.deleteSource(source.name)

    private fun days(from: String, to: String): Flow<Map<LocalDate, SyncedDay>> = combine(
        dao.activities(from, to),
        dao.sleeps(from, to),
        dao.workouts(from, to),
        dao.weights(from, to),
    ) { activityRows, sleepRows, workoutRows, weightRows ->
        val activities = activityRows.map { it.sourced(it.source, DailyActivityRow::toModel) }.groupBy { it.value.date }
        val sleeps = sleepRows.map { it.sourced(it.source, SleepRow::toModel) }.groupBy { it.value.date }
        val workouts = workoutRows.map { it.sourced(it.source, WorkoutRow::toModel) }.groupBy { it.value.date }
        val weights = weightRows.map { it.sourced(it.source, WeightRow::toModel) }.groupBy { it.value.date }
        (activities.keys + sleeps.keys + workouts.keys + weights.keys).associateWith { date ->
            SourceMerge.day(
                date,
                activities[date].orEmpty(),
                sleeps[date].orEmpty(),
                workouts[date].orEmpty(),
                weights[date].orEmpty(),
            )
        }
    }

    private fun <R, T> R.sourced(source: String, model: (R) -> T) = Sourced(Source.valueOf(source), model(this))
}
