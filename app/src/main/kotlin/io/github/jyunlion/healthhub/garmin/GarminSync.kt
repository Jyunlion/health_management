package io.github.jyunlion.healthhub.garmin

import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.remote.ApiKeyStore
import io.github.jyunlion.healthhub.synced.Connection
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.SyncException
import io.github.jyunlion.healthhub.synced.SyncRunner
import io.github.jyunlion.healthhub.synced.SyncedRepository
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class GarminSync(
    private val client: GarminClient,
    private val keys: ApiKeyStore,
    private val repository: SyncedRepository,
    now: () -> Instant = Instant::now,
    zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val mutex = Mutex()
    private val runner = SyncRunner(Source.GARMIN, repository, now, zone)

    private val _connection = MutableStateFlow(Connection.UNKNOWN)
    val connection: StateFlow<Connection> = _connection.asStateFlow()
    val storageFailed: StateFlow<Boolean> = runner.storageFailed
    val syncing: StateFlow<Boolean> = runner.syncing

    suspend fun connect(apiKey: String): SyncError? = mutex.withLock {
        try {
            client.verify(apiKey)
        } catch (failure: SyncException) {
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
        val apiKey = storedKey()
        if (apiKey != null && runner.isDue()) run(apiKey)
    }

    private suspend fun storedKey(): String? = keys.read().also {
        _connection.value = if (it == null) Connection.DISCONNECTED else Connection.CONNECTED
    }

    private suspend fun run(apiKey: String) = runner.run { dataset, dates -> client.fetch(apiKey, dataset, dates) }
}
