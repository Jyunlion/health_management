package io.github.jyunlion.healthhub.garmin

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.remote.ApiKeyStore
import io.github.jyunlion.healthhub.remote.HttpAnswer
import io.github.jyunlion.healthhub.synced.Connection
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.FakeSyncedRepository
import io.github.jyunlion.healthhub.synced.SyncBatch
import io.github.jyunlion.healthhub.synced.SyncError
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GarminSyncTest {
    private val garmin = FakeGarmin()
    private val repository = FakeSyncedRepository()
    private var now = Instant.parse("2026-03-10T04:00:00Z")
    private val today = LocalDate.of(2026, 3, 10)

    private fun sync(keys: ApiKeyStore = FakeApiKeyStore("good")) = GarminSync(
        GarminClient(garmin, Dispatchers.Unconfined), keys, repository, KeyExpiry(ApplicationProvider.getApplicationContext()), { now }, { ZoneId.of("Asia/Taipei") },
    )

    private fun errors() = repository.states.value.mapValues { it.value.error }

    @Test
    fun `a working key is stored and a wrong one is not`() = runTest {
        val keys = FakeApiKeyStore()
        val sync = sync(keys)
        assertEquals(SyncError.KEY_REJECTED, sync.connect("bad"))
        assertNull(keys.stored)
        assertNull(sync.connect("good"))
        assertEquals("good", keys.stored)
        assertEquals(Connection.CONNECTED, sync.connection.value)
    }

    @Test
    fun `the end of a key is remembered until it is replaced or removed`() = runTest {
        val sync = sync(FakeApiKeyStore())
        sync.connect("bad", 90)
        assertNull(sync.keyEnds.value)
        sync.connect("good", 90)
        val ends = sync.today().plusDays(90)
        assertEquals(ends, sync.keyEnds.value)
        assertEquals(ends, KeyExpiry(ApplicationProvider.getApplicationContext()).date.value)
        assertEquals(listOf(false, true, true), listOf(8L, 7L, -1L).map { ends.isNearExpiry(ends.minusDays(it)) })
        sync.connect("good")
        assertNull(sync.keyEnds.value)
        sync.connect("good", 30)
        sync.disconnect(deleteData = false)
        assertNull(sync.keyEnds.value)
    }

    @Test
    fun `a key that cannot be a header is rejected without a request`() = runTest {
        assertEquals(SyncError.KEY_REJECTED, sync().connect("bad\nkey"))
        assertEquals(emptyList<String>(), garmin.requests)
    }

    @Test
    fun `a key that cannot be stored is reported`() = runTest {
        assertEquals(SyncError.NOT_STORED, sync(FakeApiKeyStore(writable = false)).connect("good"))
    }

    @Test
    fun `first sync reads ninety days and the next one only the last week`() = runTest {
        val sync = sync()
        sync.sync()
        assertEquals(Dataset.entries.toList(), repository.batches.map(SyncBatch::dataset))
        assertEquals(today.minusDays(89)..today, repository.batches.first().dates)
        assertEquals(3, garmin.requests.count { "sleep-service" in it })
        repository.batches.clear()
        sync.sync()
        assertEquals(today.minusDays(7)..today, repository.batches.first().dates)
        assertEquals(1, garmin.requests.count { it.startsWith("POST") })
    }

    @Test
    fun `an expired token is renewed once`() = runTest {
        val sync = sync()
        sync.sync()
        garmin.validToken = "a.b.2"
        sync.sync()
        assertEquals(setOf<SyncError?>(null), errors().values.toSet())
        assertEquals(2, garmin.requests.count { it.startsWith("POST") })
    }

    @Test
    fun `one unreadable kind of data does not block the others`() = runTest {
        garmin.answers["sleep-service"] = { HttpAnswer(200, "<html>") }
        garmin.answers["weight-service"] = { HttpAnswer(403, "") }
        sync().sync()
        assertEquals(
            mapOf(
                Dataset.SLEEP to SyncError.UNEXPECTED_RESPONSE,
                Dataset.ACTIVITY to null,
                Dataset.WORKOUT to null,
                Dataset.WEIGHT to SyncError.NOT_ALLOWED,
                Dataset.ENERGY_GOAL to null,
            ),
            errors(),
        )
    }

    @Test
    fun `no connection and rate limits stop the remaining requests`() = runTest {
        garmin.answers["sleep-service"] = { throw IOException("offline") }
        sync().sync()
        assertEquals(setOf<SyncError?>(SyncError.OFFLINE), errors().values.toSet())
        assertEquals(2, garmin.requests.size)
        garmin.answers["sleep-service"] = { HttpAnswer(429, "") }
        sync().sync()
        assertEquals(setOf<SyncError?>(SyncError.RATE_LIMITED), errors().values.toSet())
        assertEquals(0, repository.batches.size)
    }

    @Test
    fun `opening the app syncs at most once an hour but retries after being offline`() = runTest {
        val sync = sync()
        sync.syncIfStale()
        val first = garmin.requests.size
        now = now.plusSeconds(600)
        sync.syncIfStale()
        assertEquals(first, garmin.requests.size)

        now = now.plusSeconds(3600)
        garmin.answers["sleep-service"] = { throw IOException("offline") }
        sync.syncIfStale()
        garmin.answers.clear()
        sync.syncIfStale()
        assertEquals(setOf<SyncError?>(null), errors().values.toSet())
    }

    @Test
    fun `a rejected key is not tried again until the user acts`() = runTest {
        garmin.keyAccepted = false
        val sync = sync()
        sync.sync()
        val requests = garmin.requests.size
        now = now.plusSeconds(86_400)
        sync.syncIfStale()
        assertEquals(requests, garmin.requests.size)
    }

    @Test
    fun `a long list of workouts is read page by page`() = runTest {
        fun item(id: Int) = """{"activityId":$id,"startTimeGMT":"2026-03-10 00:00:00",
            "startTimeLocal":"2026-03-10 08:00:00","activityType":{"typeKey":"running"}}"""
        garmin.answers["activitylist-service"] = { path ->
            val ids = if ("start=0&" in path) 1..100 else 101..105
            HttpAnswer(200, ids.joinToString(",", "[", "]", transform = ::item))
        }
        sync().sync()
        assertEquals(105, repository.batches.filterIsInstance<SyncBatch.Workouts>().single().items.size)
    }

    @Test
    fun `only the goal of today is read and an account without one is not a failure`() = runTest {
        garmin.answers["nutrition-service"] = { HttpAnswer(200, """{"dailyNutritionGoals":{"calories":2000}}""") }
        val sync = sync()
        sync.sync()
        assertEquals(listOf("GET /nutrition-service/food/logs/$today"), garmin.requests.filter { "nutrition" in it })
        assertEquals(EnergyGoal(today, 2_000), repository.batches.filterIsInstance<SyncBatch.Goal>().single().item)
        repository.batches.clear()
        garmin.answers["nutrition-service"] = { HttpAnswer(404, "") }
        sync.sync()
        assertNull(repository.batches.filterIsInstance<SyncBatch.Goal>().single().item)
        assertNull(errors()[Dataset.ENERGY_GOAL])
    }

    @Test
    fun `a full disk is reported and does not crash`() = runTest {
        repository.failing = true
        val sync = sync()
        sync.sync()
        assertEquals(true, sync.storageFailed.value)
        assertEquals(false, sync.syncing.value)
    }

    @Test
    fun `a disconnected source keeps its data but no problem`() = runTest {
        val sync = sync()
        sync.sync()
        garmin.answers["sleep-service"] = { HttpAnswer(500, "") }
        sync.sync()
        assertEquals(SyncError.SERVER, errors()[Dataset.SLEEP])
        sync.disconnect(deleteData = false)
        assertEquals(Dataset.entries.associateWith { null }, errors())

        repository.recordFailure(Source.GARMIN, Dataset.SLEEP, SyncError.KEY_REJECTED, now)
        sync.syncIfStale()
        assertNull(errors()[Dataset.SLEEP])
    }

    @Test
    fun `a key that cannot be read for a moment keeps its end date`() = runTest {
        val keys = FakeApiKeyStore()
        val sync = sync(keys)
        sync.connect("good", 90)
        keys.readable = false
        sync.syncIfStale()
        assertEquals(sync.today().plusDays(90), sync.keyEnds.value)
        keys.stored = null
        sync.syncIfStale()
        assertNull(sync.keyEnds.value)
    }

    @Test
    fun `disconnecting removes the key and only deletes data when asked`() = runTest {
        val keys = FakeApiKeyStore("good")
        val sync = sync(keys)
        sync.sync()
        sync.disconnect(deleteData = false)
        assertNull(keys.stored)
        assertEquals(Dataset.entries.size, repository.states.value.size)
        sync.disconnect(deleteData = true)
        assertEquals(0, repository.states.value.size)
        val requests = garmin.requests.size
        sync.syncIfStale()
        assertEquals(requests, garmin.requests.size)
    }
}
