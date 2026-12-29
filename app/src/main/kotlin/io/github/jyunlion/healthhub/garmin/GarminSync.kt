package io.github.jyunlion.healthhub.garmin

import android.database.sqlite.SQLiteException
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.SyncWindow
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.DatasetStatus
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.SyncedRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Connection { UNKNOWN, DISCONNECTED, CONNECTED }

class GarminSync(
    private val client: GarminClient,
    private val keys: ApiKeyStore,
    private val repository: SyncedRepository,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val mutex = Mutex()

    private val _connection = MutableStateFlow(Connection.UNKNOWN)
    val connection: StateFlow<Connection> = _connection.asStateFlow()

    private val _storageFailed = MutableStateFlow(false)
    val storageFailed: StateFlow<Boolean> = _storageFailed.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    suspend fun connect(apiKey: String): SyncError? = mutex.withLock {
        try {
            client.verify(apiKey)
        } catch (failure: GarminException) {
            return failure.error
        }
        if (!keys.write(apiKey)) return SyncError.NOT_STORED
        _connection.value = Connection.CONNECTED
        null
    }

    suspend fun disconnect(deleteData: Boolean) = mutex.withLock {
        keys.clear()
        _connection.value = Connection.DISCONNECTED
        if (deleteData) repository.deleteAll(Source.GARMIN)
    }

    suspend fun sync() = mutex.withLock {
        storedKey()?.let { run(it) }
    }

    suspend fun syncIfStale() = mutex.withLock {
        val apiKey = storedKey() ?: return@withLock
        val statuses = repository.statuses(Source.GARMIN).first()
        if (statuses.values.any { it.error == SyncError.KEY_REJECTED }) return@withLock
        if (Dataset.entries.any { isDue(statuses[it]) }) run(apiKey)
    }

    private suspend fun storedKey(): String? = keys.read().also {
        _connection.value = if (it == null) Connection.DISCONNECTED else Connection.CONNECTED
    }

    private fun isDue(status: DatasetStatus?): Boolean {
        val since = if (status?.error == SyncError.OFFLINE) status.lastSuccessAt else status?.attemptedAt
        return SyncWindow.isStale(since, now())
    }

    private suspend fun run(apiKey: String) {
        _syncing.value = true
        _storageFailed.value = false
        try {
            val statuses = repository.statuses(Source.GARMIN).first()
            val today = now().atZone(zone()).toLocalDate()
            var blocked: SyncError? = null
            Dataset.entries.forEach { dataset ->
                val dates = SyncWindow.dates(statuses[dataset]?.syncedThrough, today)
                val error = blocked ?: update(apiKey, dataset, dates)
                if (error != null) repository.recordFailure(Source.GARMIN, dataset, error, now())
                if (error in stopping) blocked = error
            }
        } catch (_: SQLiteException) {
            _storageFailed.value = true
        } finally {
            _syncing.value = false
        }
    }

    private suspend fun update(apiKey: String, dataset: Dataset, dates: ClosedRange<LocalDate>): SyncError? = try {
        repository.replace(Source.GARMIN, client.fetch(apiKey, dataset, dates), now())
        null
    } catch (failure: GarminException) {
        failure.error
    }

    private companion object {
        val stopping = setOf(SyncError.OFFLINE, SyncError.KEY_REJECTED, SyncError.RATE_LIMITED)
    }
}
