package io.github.jyunlion.healthhub.synced

import android.database.sqlite.SQLiteException
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.SyncWindow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

enum class Connection { UNKNOWN, DISCONNECTED, CONNECTED }

class SyncException(val error: SyncError) : Exception(error.name)

class SyncRunner(
    private val source: Source,
    private val repository: SyncedRepository,
    private val now: () -> Instant,
    private val zone: () -> ZoneId,
) {
    private val _storageFailed = MutableStateFlow(false)
    val storageFailed: StateFlow<Boolean> = _storageFailed.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    fun today(): LocalDate = now().atZone(zone()).toLocalDate()

    suspend fun isDue(): Boolean {
        val statuses = repository.statuses(source).first()
        if (statuses.values.any { it.error == SyncError.KEY_REJECTED }) return false
        return source.datasets.any { isDue(statuses[it]) }
    }

    suspend fun run(
        earliest: LocalDate = LocalDate.MIN,
        fetch: suspend (Dataset, ClosedRange<LocalDate>) -> SyncBatch,
    ) {
        _syncing.value = true
        _storageFailed.value = false
        try {
            val statuses = repository.statuses(source).first()
            var blocked: SyncError? = null
            source.datasets.forEach { dataset ->
                val window = SyncWindow.dates(statuses[dataset]?.syncedThrough, today())
                val dates = maxOf(window.start, earliest)..window.endInclusive
                val error = blocked ?: update(dataset, dates, fetch)
                if (error != null) repository.recordFailure(source, dataset, error, now())
                if (error in stopping) blocked = error
            }
        } catch (_: SQLiteException) {
            _storageFailed.value = true
        } finally {
            _syncing.value = false
        }
    }

    suspend fun clearErrors() {
        try {
            val statuses = repository.statuses(source).first()
            if (statuses.values.any { it.error != null }) repository.clearErrors(source)
        } catch (_: SQLiteException) {
            _storageFailed.value = true
        }
    }

    private fun isDue(status: DatasetStatus?): Boolean {
        val since = if (status?.error == SyncError.OFFLINE) status.lastSuccessAt else status?.attemptedAt
        return SyncWindow.isStale(since, now())
    }

    private suspend fun update(
        dataset: Dataset,
        dates: ClosedRange<LocalDate>,
        fetch: suspend (Dataset, ClosedRange<LocalDate>) -> SyncBatch,
    ): SyncError? = try {
        repository.replace(source, fetch(dataset, dates), now())
        null
    } catch (failure: SyncException) {
        failure.error
    }

    private companion object {
        val stopping = setOf(SyncError.OFFLINE, SyncError.KEY_REJECTED, SyncError.RATE_LIMITED)
    }
}
