package io.github.jyunlion.healthhub.synced

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.EnergyBurned
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomSyncedRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        SyncedDatabase::class.java,
    ).build()
    private val repository = RoomSyncedRepository(database.synced())
    private val day = LocalDate.of(2026, 3, 10)
    private val at = Instant.parse("2026-03-10T04:00:00Z")

    @After
    fun tearDown() = database.close()

    private suspend fun store(batch: SyncBatch) = repository.replace(Source.GARMIN, batch, at)

    @Test
    fun `every field survives a round trip`() = runTest {
        val expected = sampleDay(day)
        store(SyncBatch.Sleeps(day..day, listOf(sampleSleep(day))))
        store(SyncBatch.Activities(day..day, listOf(DailyActivity(day, 8_123, 55))))
        store(SyncBatch.Workouts(day..day, listOf(sampleWorkout(day))))
        store(SyncBatch.Weights(day..day, listOf(sampleWeight(day))))

        assertEquals(expected, repository.day(day).first())
        assertEquals(listOf(expected), repository.recentDays(5).first())
        assertEquals(expected.weight, repository.latestWeight().first())
    }

    @Test
    fun `recent weight days skip days without a weight`() = runTest {
        store(SyncBatch.Activities(day..day, listOf(DailyActivity(day, 8_123, 55))))
        store(SyncBatch.Weights(day.minusDays(9)..day, listOf(sampleWeight(day.minusDays(9)))))
        assertEquals(listOf(day.minusDays(9)), repository.recentWeightDays(1).first().map(SyncedDay::date))
    }

    @Test
    fun `missing values stay missing`() = runTest {
        val activity = DailyActivity(day, null, 52)
        store(SyncBatch.Activities(day..day, listOf(activity)))
        assertEquals(SyncedDay(day, restingHeartRate = Sourced(Source.GARMIN, 52)), repository.day(day).first())
        assertEquals(SyncedDay(day.plusDays(1)), repository.day(day.plusDays(1)).first())
    }

    @Test
    fun `syncing again replaces the range and keeps older days and other data`() = runTest {
        val old = DailyActivity(day.minusDays(30), 1, null)
        store(SyncBatch.Activities(old.date..day, listOf(old, DailyActivity(day, 5, null))))
        store(SyncBatch.Workouts(day..day, listOf(sampleWorkout(day))))
        store(SyncBatch.Activities(day.minusDays(7)..day, listOf(DailyActivity(day, 9, null))))
        store(SyncBatch.Activities(day.minusDays(7)..day, listOf(DailyActivity(day, 9, null))))

        assertEquals(listOf(9, 1), repository.recentDays(5).first().map { it.steps?.value })
        assertEquals(sampleDay(day).workouts, repository.day(day).first().workouts)
    }

    @Test
    fun `failure keeps data and the last success`() = runTest {
        store(SyncBatch.Activities(day..day, listOf(DailyActivity(day, 5, null))))
        val later = at.plusSeconds(60)
        repository.recordFailure(Source.GARMIN, Dataset.ACTIVITY, SyncError.OFFLINE, later)
        repository.recordFailure(Source.GARMIN, Dataset.SLEEP, SyncError.SERVER, later)

        assertEquals(
            mapOf(
                Dataset.ACTIVITY to DatasetStatus(later, at, day, SyncError.OFFLINE, day),
                Dataset.SLEEP to DatasetStatus(later, null, null, SyncError.SERVER, null),
            ),
            repository.statuses(Source.GARMIN).first(),
        )
        assertEquals(5, repository.day(day).first().steps?.value)
    }

    @Test
    fun `clearing errors keeps data and the last success of that source only`() = runTest {
        store(SyncBatch.Sleeps(day..day, listOf(sampleSleep(day))))
        repository.recordFailure(Source.GARMIN, Dataset.SLEEP, SyncError.KEY_REJECTED, at)
        repository.recordFailure(Source.GARMIN, Dataset.WEIGHT, SyncError.KEY_REJECTED, at)
        repository.recordFailure(Source.HEALTH_CONNECT, Dataset.SLEEP, SyncError.SERVER, at)
        repository.clearErrors(Source.GARMIN)
        val left = repository.statuses(Source.GARMIN).first()
        assertEquals(setOf(Dataset.SLEEP), left.keys)
        assertEquals(null to at, left.getValue(Dataset.SLEEP).let { it.error to it.lastSuccessAt })
        assertEquals(SyncError.SERVER, repository.statuses(Source.HEALTH_CONNECT).first()[Dataset.SLEEP]?.error)
        assertEquals(1, repository.recentDays(5).first().size)
    }

    @Test
    fun `deleting a source leaves nothing behind`() = runTest {
        store(SyncBatch.Sleeps(day..day, listOf(sampleSleep(day))))
        store(SyncBatch.Weights(day..day, listOf(sampleWeight(day))))
        repository.deleteAll(Source.GARMIN)
        assertEquals(emptyList<SyncedDay>(), repository.recentDays(5).first())
        assertEquals(emptyMap<Dataset, DatasetStatus>(), repository.statuses(Source.GARMIN).first())
    }

    @Test
    fun `burned energy and the goal are stored and a removed goal disappears`() = runTest {
        val burned = EnergyBurned(2_150, 400, null)
        store(SyncBatch.Activities(day..day, listOf(DailyActivity(day, null, null, burned))))
        store(SyncBatch.Goal(day.minusDays(1)..day, EnergyGoal(day.minusDays(1), 1_900)))
        store(SyncBatch.Goal(day..day, EnergyGoal(day, 2_000)))
        assertEquals(Sourced(Source.GARMIN, burned), repository.day(day).first().burned)
        assertEquals(Sourced(Source.GARMIN, EnergyGoal(day, 2_000)), repository.energyGoal().first())
        assertEquals(day, repository.statuses(Source.GARMIN).first()[Dataset.ENERGY_GOAL]?.latestDate)
        store(SyncBatch.Goal(day..day, null))
        assertEquals(null, repository.energyGoal().first())
        store(SyncBatch.Goal(day..day, EnergyGoal(day, 2_000)))
        repository.deleteAll(Source.GARMIN)
        assertEquals(null, repository.energyGoal().first())
    }

    @Test
    fun `two sources are merged on reading and both stay stored`() = runTest {
        store(SyncBatch.Activities(day..day, listOf(DailyActivity(day, 8_000, null))))
        val other = SyncBatch.Activities(day..day, listOf(DailyActivity(day, 7_900, 57)))
        repository.replace(Source.HEALTH_CONNECT, other, at)
        repository.replace(Source.HEALTH_CONNECT, SyncBatch.Weights(day..day, listOf(sampleWeight(day))), at)

        val merged = repository.day(day).first()
        assertEquals(Sourced(Source.GARMIN, 8_000), merged.steps)
        assertEquals(Sourced(Source.HEALTH_CONNECT, 57), merged.restingHeartRate)
        assertEquals(Sourced(Source.HEALTH_CONNECT, sampleWeight(day)), repository.latestWeight().first())

        repository.deleteAll(Source.GARMIN)
        assertEquals(Sourced(Source.HEALTH_CONNECT, 7_900), repository.day(day).first().steps)
    }
}
