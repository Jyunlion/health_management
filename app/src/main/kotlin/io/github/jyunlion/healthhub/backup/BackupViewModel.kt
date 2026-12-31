package io.github.jyunlion.healthhub.backup

import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class BackupWork { EXPORTING, CHECKING, DELETING }

enum class RestartNotice { RESTORED, DELETED }

sealed interface BackupStep {
    data object Idle : BackupStep
    data object ChoosingPassword : BackupStep
    data class ChoosingPlace(val requested: Boolean) : BackupStep
    data class EnteringPassword(val document: Uri, val problem: BackupProblem? = null) : BackupStep
    data class ConfirmingRestore(val createdAt: Instant) : BackupStep
    data object ConfirmingDelete : BackupStep
    data class Working(val work: BackupWork) : BackupStep
    data object Exported : BackupStep
    data class Failed(val problem: BackupProblem) : BackupStep
    data class Restarting(val notice: RestartNotice) : BackupStep
}

class BackupViewModel(
    private val store: BackupStore,
    private val documents: BackupDocuments,
    private val exports: ExportLog,
    private val forgetEverything: suspend () -> Unit,
) : ViewModel() {
    private var password: String? = null

    val lastExport: StateFlow<Instant?> = exports.lastAt

    private val _step = MutableStateFlow<BackupStep>(BackupStep.Idle)
    val step: StateFlow<BackupStep> = _step.asStateFlow()

    fun startExport() {
        _step.value = BackupStep.ChoosingPassword
    }

    fun choosePassword(chosen: String) {
        password = chosen
        _step.value = BackupStep.ChoosingPlace(requested = false)
    }

    fun placeRequested() {
        _step.value = BackupStep.ChoosingPlace(requested = true)
    }

    fun exportTo(document: Uri?) {
        val chosen = password
        password = null
        if (document == null) {
            _step.value = BackupStep.Idle
            return
        }
        work(BackupWork.EXPORTING, onFailed = { documents.delete(document) }) {
            if (chosen == null) throw BackupException(BackupProblem.NOT_WRITTEN)
            documents.write(document, store.export(chosen))
            exports.record()
            BackupStep.Exported
        }
    }

    fun restoreFrom(document: Uri?) {
        if (document != null) _step.value = BackupStep.EnteringPassword(document)
    }

    fun enterPassword(entered: String) {
        val document = (_step.value as? BackupStep.EnteringPassword)?.document ?: return
        _step.value = BackupStep.Working(BackupWork.CHECKING)
        viewModelScope.launch {
            _step.value = try {
                BackupStep.ConfirmingRestore(store.check(documents.read(document), entered))
            } catch (failure: BackupException) {
                if (failure.problem == BackupProblem.WRONG_PASSWORD_OR_DAMAGED) {
                    BackupStep.EnteringPassword(document, failure.problem)
                } else {
                    BackupStep.Failed(failure.problem)
                }
            }
        }
    }

    fun confirmRestore() = work(BackupWork.CHECKING) {
        if (!store.useChecked()) throw BackupException(BackupProblem.NOT_WRITTEN)
        BackupStep.Restarting(RestartNotice.RESTORED)
    }

    fun startDelete() {
        _step.value = BackupStep.ConfirmingDelete
    }

    fun confirmDelete() = work(BackupWork.DELETING) {
        try {
            forgetEverything()
            store.clearDatabases()
        } catch (_: SQLiteException) {
            throw BackupException(BackupProblem.NOT_DELETED)
        }
        BackupStep.Restarting(RestartNotice.DELETED)
    }

    fun close() {
        if (_step.value is BackupStep.ConfirmingRestore) viewModelScope.launch { store.discardChecked() }
        password = null
        _step.value = BackupStep.Idle
    }

    private fun work(work: BackupWork, onFailed: suspend () -> Unit = {}, block: suspend () -> BackupStep) {
        _step.value = BackupStep.Working(work)
        viewModelScope.launch {
            _step.value = try {
                block()
            } catch (failure: BackupException) {
                onFailed()
                BackupStep.Failed(failure.problem)
            }
        }
    }
}
