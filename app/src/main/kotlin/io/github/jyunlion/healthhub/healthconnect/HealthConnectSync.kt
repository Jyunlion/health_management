package io.github.jyunlion.healthhub.healthconnect

import android.content.Context
import androidx.core.content.edit
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.synced.Connection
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

interface HealthConnectLink {
    var connected: Boolean
    var grantedOn: LocalDate?
}

class StoredHealthConnectLink(context: Context) : HealthConnectLink {
    private val stored = context.getSharedPreferences("health-connect", Context.MODE_PRIVATE)

    override var connected: Boolean
        get() = stored.getBoolean("connected", false)
        set(value) = stored.edit(commit = true) { putBoolean("connected", value) }

    override var grantedOn: LocalDate?
        get() = stored.getLong("granted_on", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)
        set(value) = stored.edit(commit = true) {
            if (value == null) remove("granted_on") else putLong("granted_on", value.toEpochDay())
        }
}

class HealthConnectSync(
    private val reader: HealthConnectReader,
    private val link: HealthConnectLink,
    private val repository: SyncedRepository,
    now: () -> Instant = Instant::now,
    zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val mutex = Mutex()
    private val runner = SyncRunner(Source.HEALTH_CONNECT, repository, now, zone)

    private val _connection = MutableStateFlow(Connection.UNKNOWN)
    val connection: StateFlow<Connection> = _connection.asStateFlow()

    private val _availability = MutableStateFlow(Availability.AVAILABLE)
    val availability: StateFlow<Availability> = _availability.asStateFlow()
    val storageFailed: StateFlow<Boolean> = runner.storageFailed
    val syncing: StateFlow<Boolean> = runner.syncing

    suspend fun connect() = mutex.withLock {
        if (granted().isEmpty()) {
            refresh()
        } else {
            link.connected = true
            if (refresh()) run()
        }
    }

    suspend fun disconnect(deleteData: Boolean) = mutex.withLock {
        link.connected = false
        refresh()
        if (deleteData) repository.deleteAll(Source.HEALTH_CONNECT) else runner.clearErrors()
    }

    suspend fun sync() = mutex.withLock {
        if (refresh()) run()
    }

    suspend fun syncIfStale() = mutex.withLock {
        if (refresh() && runner.isDue()) run()
        if (!link.connected) runner.clearErrors()
    }

    private fun refresh(): Boolean {
        _availability.value = reader.availability()
        _connection.value = if (link.connected) Connection.CONNECTED else Connection.DISCONNECTED
        return link.connected && _availability.value == Availability.AVAILABLE
    }

    private suspend fun run() {
        if (granted().isEmpty()) {
            link.grantedOn = null
        } else if (link.grantedOn == null) {
            link.grantedOn = runner.today()
        }
        val earliest = (link.grantedOn ?: runner.today()).minusDays(READABLE_DAYS_BEFORE_GRANT)
        runner.run(earliest, reader::fetch)
    }

    private suspend fun granted(): Set<String> {
        if (reader.availability() != Availability.AVAILABLE) return emptySet()
        return try {
            reader.granted()
        } catch (_: SyncException) {
            emptySet()
        }
    }

    private companion object {
        const val READABLE_DAYS_BEFORE_GRANT = 29L
    }
}
