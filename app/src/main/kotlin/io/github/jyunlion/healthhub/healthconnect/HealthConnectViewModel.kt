package io.github.jyunlion.healthhub.healthconnect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.synced.Connection
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.DatasetStatus
import io.github.jyunlion.healthhub.synced.SyncedRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HealthConnectState(
    val availability: Availability,
    val connection: Connection,
    val syncing: Boolean,
    val storageFailed: Boolean,
    val statuses: Map<Dataset, DatasetStatus>,
)

class HealthConnectViewModel(private val sync: HealthConnectSync, repository: SyncedRepository) : ViewModel() {
    val state: StateFlow<HealthConnectState?> = combine(
        sync.availability,
        sync.connection,
        sync.syncing,
        sync.storageFailed,
        repository.statuses(Source.HEALTH_CONNECT),
        ::HealthConnectState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun permissionsAnswered() {
        viewModelScope.launch { sync.connect() }
    }

    fun syncIfStale() {
        viewModelScope.launch { sync.syncIfStale() }
    }

    fun syncNow() {
        if (sync.syncing.value) return
        viewModelScope.launch { sync.sync() }
    }

    fun disconnect(deleteData: Boolean) {
        viewModelScope.launch { sync.disconnect(deleteData) }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
