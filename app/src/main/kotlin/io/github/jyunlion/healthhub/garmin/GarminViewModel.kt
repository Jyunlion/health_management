package io.github.jyunlion.healthhub.garmin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.synced.Connection
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.DatasetStatus
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.SyncedRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ConnectForm(val connecting: Boolean = false, val error: SyncError? = null)

data class GarminState(
    val connection: Connection,
    val syncing: Boolean,
    val storageFailed: Boolean,
    val statuses: Map<Dataset, DatasetStatus>,
    val keyEnds: LocalDate? = null,
    val today: LocalDate = LocalDate.MAX,
) {
    val keyRejected: Boolean get() = statuses.values.any { it.error == SyncError.KEY_REJECTED }
    val keyEndsSoon: Boolean get() = keyEnds?.isNearExpiry(today) == true
}

class GarminViewModel(private val sync: GarminSync, repository: SyncedRepository) : ViewModel() {
    private val _form = MutableStateFlow(ConnectForm())
    val form: StateFlow<ConnectForm> = _form.asStateFlow()

    val state: StateFlow<GarminState?> = combine(
        sync.connection,
        sync.syncing,
        sync.storageFailed,
        repository.statuses(Source.GARMIN),
        sync.keyEnds,
    ) { connection, syncing, storageFailed, statuses, keyEnds ->
        GarminState(connection, syncing, storageFailed, statuses, keyEnds, sync.today())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun connect(key: String, validDays: Int?) {
        if (_form.value.connecting) return
        _form.value = ConnectForm(connecting = true)
        viewModelScope.launch {
            val error = sync.connect(key.trim(), validDays)
            _form.value = ConnectForm(error = error)
            if (error == null) sync.sync()
        }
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
