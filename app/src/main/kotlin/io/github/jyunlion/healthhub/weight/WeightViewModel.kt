package io.github.jyunlion.healthhub.weight

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.weight.Weight
import io.github.jyunlion.healthhub.core.weight.WeightProblem
import io.github.jyunlion.healthhub.core.weight.WeightRules
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WeightDraft(
    val original: Weight?,
    val text: String,
    val measuredAt: Instant,
    val zone: ZoneId,
    val problems: Set<WeightProblem> = emptySet(),
) {
    val isChanged: Boolean
        get() = if (original == null) {
            text.isNotBlank()
        } else {
            text != original.kilograms.toString() || measuredAt != original.measuredAt
        }
}

sealed interface WeightMessage {
    data class Added(val weight: Weight) : WeightMessage
    data class Deleted(val weight: Weight) : WeightMessage
    data class Discarded(val draft: WeightDraft) : WeightMessage
    data object Failed : WeightMessage
}

class WeightViewModel(
    private val repository: WeightRepository,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    private var saving = false

    private val _draft = MutableStateFlow<WeightDraft?>(null)
    val draft: StateFlow<WeightDraft?> = _draft.asStateFlow()

    private val _message = MutableStateFlow<WeightMessage?>(null)
    val message: StateFlow<WeightMessage?> = _message.asStateFlow()

    fun add() {
        _message.value = null
        _draft.value = WeightDraft(null, "", now(), zone())
    }

    fun edit(weight: Weight) {
        _message.value = null
        _draft.value = WeightDraft(weight, weight.kilograms.toString(), weight.measuredAt, weight.zone)
    }

    fun change(draft: WeightDraft) {
        val problems = if (draft.problems.isEmpty()) emptySet() else problems(draft)
        _draft.value = draft.copy(problems = problems)
    }

    fun save() {
        val draft = _draft.value ?: return
        val kilograms = WeightRules.parse(draft.text)
        val problems = problems(draft)
        if (kilograms == null || problems.isNotEmpty()) {
            _draft.value = draft.copy(problems = problems)
            return
        }
        if (saving) return
        val original = draft.original
        val weight = Weight(
            id = original?.id ?: newId(),
            measuredAt = draft.measuredAt,
            zone = draft.zone,
            kilograms = kilograms,
            createdAt = original?.createdAt ?: now(),
            updatedAt = now(),
        )
        write(if (original == null) WeightMessage.Added(weight) else null, { _draft.value = null }) {
            repository.save(weight)
        }
    }

    fun dismiss() {
        val draft = _draft.value ?: return
        _draft.value = null
        if (draft.isChanged) _message.value = WeightMessage.Discarded(draft)
    }

    fun deleteEdited() {
        val weight = _draft.value?.original ?: return
        write(WeightMessage.Deleted(weight), { _draft.value = null }) { repository.delete(weight.id) }
    }

    fun undo() {
        when (val message = _message.value) {
            is WeightMessage.Added -> write(null) { repository.delete(message.weight.id) }
            is WeightMessage.Deleted -> write(null) { repository.save(message.weight) }
            is WeightMessage.Discarded -> {
                _message.value = null
                _draft.value = message.draft
            }
            WeightMessage.Failed, null -> Unit
        }
    }

    fun clearMessage(shown: WeightMessage) {
        _message.update { if (it == shown) null else it }
    }

    private fun problems(draft: WeightDraft) = WeightRules.problems(draft.text, draft.measuredAt, now())

    private fun write(success: WeightMessage?, onSaved: () -> Unit = {}, block: suspend () -> Unit) {
        saving = true
        viewModelScope.launch {
            try {
                block()
                _message.value = success
                onSaved()
            } catch (_: SQLiteException) {
                _message.value = WeightMessage.Failed
            } finally {
                saving = false
            }
        }
    }
}
