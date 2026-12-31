package io.github.jyunlion.healthhub.healthconnect

import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.synced.Connection
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.FakeSyncedRepository
import io.github.jyunlion.healthhub.synced.SyncError
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthConnectSyncTest {
    private val reader = FakeHealthConnectReader()
    private val link = FakeHealthConnectLink()
    private val repository = FakeSyncedRepository()
    private var now = Instant.parse("2026-03-10T04:00:00Z")
    private val today = LocalDate.of(2026, 3, 10)
    private val sync = HealthConnectSync(reader, link, repository, { now }, { ZoneId.of("Asia/Taipei") })

    private fun errors() = repository.otherStates.value.mapValues { it.value.error }

    @Test
    fun `denying everything leaves it disconnected`() = runTest {
        sync.connect()
        assertEquals(Connection.DISCONNECTED, sync.connection.value)
        assertEquals(0, reader.requests.size)
    }

    @Test
    fun `connecting reads only the thirty days that can be read`() = runTest {
        reader.granted = HealthConnectPermissions.all
        sync.connect()
        assertEquals(Connection.CONNECTED, sync.connection.value)
        assertEquals(setOf(today.minusDays(29)..today), reader.requests.map { it.second }.toSet())
    }

    @Test
    fun `a partial grant reads the rest`() = runTest {
        reader.granted = setOf(HealthConnectPermissions.steps, HealthConnectPermissions.sleep)
        sync.connect()
        assertEquals(
            mapOf(
                Dataset.SLEEP to null,
                Dataset.ACTIVITY to null,
                Dataset.WORKOUT to SyncError.NOT_ALLOWED,
                Dataset.WEIGHT to SyncError.NOT_ALLOWED,
            ),
            errors(),
        )
    }

    @Test
    fun `after access was withdrawn and given again older stored days are not touched`() = runTest {
        reader.granted = HealthConnectPermissions.all
        sync.connect()
        now = now.plusSeconds(86_400L * 60)
        reader.granted = emptySet()
        sync.sync()
        assertEquals(setOf<SyncError?>(SyncError.NOT_ALLOWED), errors().values.toSet())

        now = now.plusSeconds(86_400)
        reader.granted = HealthConnectPermissions.all
        reader.requests.clear()
        sync.sync()
        assertEquals(today.plusDays(61 - 29), reader.requests.first().second.start)
    }

    @Test
    fun `while access stays a long gap is read completely`() = runTest {
        reader.granted = HealthConnectPermissions.all
        sync.connect()
        now = now.plusSeconds(86_400L * 60)
        reader.requests.clear()
        sync.syncIfStale()
        assertEquals(today.minusDays(7), reader.requests.first().second.start)
    }

    @Test
    fun `nothing is read when disconnected or unavailable`() = runTest {
        reader.granted = HealthConnectPermissions.all
        sync.syncIfStale()
        link.connected = true
        reader.availability = Availability.NEEDS_UPDATE
        sync.sync()
        assertEquals(0, reader.requests.size)
        assertEquals(Availability.NEEDS_UPDATE, sync.availability.value)
    }

    @Test
    fun `a disconnected source keeps no problem`() = runTest {
        reader.granted = setOf(HealthConnectPermissions.steps)
        sync.connect()
        sync.disconnect(deleteData = false)
        assertEquals(mapOf<Dataset, SyncError?>(Dataset.ACTIVITY to null), errors())
        repository.recordFailure(Source.HEALTH_CONNECT, Dataset.ACTIVITY, SyncError.SERVER, now)
        sync.syncIfStale()
        assertEquals(mapOf<Dataset, SyncError?>(Dataset.ACTIVITY to null), errors())
    }

    @Test
    fun `disconnecting keeps data unless asked`() = runTest {
        reader.granted = HealthConnectPermissions.all
        sync.connect()
        sync.disconnect(deleteData = false)
        assertEquals(4, repository.otherStates.value.size)
        assertEquals(false, link.connected)
        sync.disconnect(deleteData = true)
        assertEquals(0, repository.otherStates.value.size)
    }
}
