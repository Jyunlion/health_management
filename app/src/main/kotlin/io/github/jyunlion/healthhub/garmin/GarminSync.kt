package io.github.jyunlion.healthhub.garmin

import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.remote.ApiKeyStore
import io.github.jyunlion.healthhub.synced.Connection
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.SyncException
import io.github.jyunlion.healthhub.synced.SyncRunner
import io.github.jyunlion.healthhub.synced.SyncedRepository
import java.time.Instant
import java.time.LocalDate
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
    private val expiry: KeyExpiry,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val mutex = Mutex()
    private val runner = SyncRunner(Source.GARMIN, repository, now, zone)

    private val _connection = MutableStateFlow(Connection.UNKNOWN)
    val connection: StateFlow<Connection> = _connection.asStateFlow()
    val storageFailed: StateFlow<Boolean> = runner.storageFailed
    val syncing: StateFlow<Boolean> = runner.syncing
    val keyEnds: StateFlow<LocalDate?> = expiry.date

    fun today(): LocalDate = now().atZone(zone()).toLocalDate()

    suspend fun connect(apiKey: String, validDays: Int? = null): SyncError? = mutex.withLock {
        try {
            client.verify(apiKey)
        } catch (failure: SyncException) {
            return failure.error
        }
        if (!keys.write(apiKey)) return SyncError.NOT_STORED
        expiry.set(validDays?.let { today().plusDays(it.toLong()) })
        _connection.value = Connection.CONNECTED
        null
    }

    suspend fun disconnect(deleteData: Boolean) = mutex.withLock {
        keys.clear()
        expiry.set(null)
        _connection.value = Connection.DISCONNECTED
        if (deleteData) repository.deleteAll(Source.GARMIN) else runner.clearErrors()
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
        if (it == null && !keys.isStored()) {
            expiry.set(null)
            runner.clearErrors()
        }
    }

    private suspend fun run(apiKey: String) = runner.run { dataset, dates -> client.fetch(apiKey, dataset, dates) }
}
