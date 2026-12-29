package io.github.jyunlion.healthhub.synced

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.Source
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
        store(SyncBatch.Sleeps(day..day, listOfNotNull(expected.sleep)))
        store(SyncBatch.Activities(day..day, listOfNotNull(expected.activity)))
        store(SyncBatch.Workouts(day..day, expected.workouts))
        store(SyncBatch.Weights(day..day, listOfNotNull(expected.weight)))

        assertEquals(expected, repository.day(day).first())
        assertEquals(listOf(expected), repository.recentDays(5).first())
        assertEquals(expected.weight, repository.latestWeight().first())
    }

    @Test
    fun `missing values stay missing`() = runTest {
        val activity = DailyActivity(day, null, 52)
        store(SyncBatch.Activities(day..day, listOf(activity)))
        assertEquals(SyncedDay(day, activity), repository.day(day).first())
        assertEquals(SyncedDay(day.plusDays(1)), repository.day(day.plusDays(1)).first())
    }

    @Test
    fun `syncing again replaces the range and keeps older days and other data`() = runTest {
        val old = DailyActivity(day.minusDays(30), 1, null)
        store(SyncBatch.Activities(old.date..day, listOf(old, DailyActivity(day, 5, null))))
        store(SyncBatch.Workouts(day..day, sampleDay(day).workouts))
        store(SyncBatch.Activities(day.minusDays(7)..day, listOf(DailyActivity(day, 9, null))))
        store(SyncBatch.Activities(day.minusDays(7)..day, listOf(DailyActivity(day, 9, null))))

        assertEquals(listOf(9, 1), repository.recentDays(5).first().map { it.activity?.steps })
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
        assertEquals(5, repository.day(day).first().activity?.steps)
    }

    @Test
    fun `deleting a source leaves nothing behind`() = runTest {
        val sample = sampleDay(day)
        store(SyncBatch.Sleeps(day..day, listOfNotNull(sample.sleep)))
        store(SyncBatch.Weights(day..day, listOfNotNull(sample.weight)))
        repository.deleteAll(Source.GARMIN)
        assertEquals(emptyList<SyncedDay>(), repository.recentDays(5).first())
        assertEquals(emptyMap<Dataset, DatasetStatus>(), repository.statuses(Source.GARMIN).first())
    }
}
