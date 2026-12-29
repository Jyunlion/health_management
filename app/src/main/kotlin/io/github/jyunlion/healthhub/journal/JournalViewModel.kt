package io.github.jyunlion.healthhub.journal

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.journal.DayEnergy
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryProblem
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.dayEnergy
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TodayState(val date: LocalDate, val entries: List<Entry>, val energy: DayEnergy)

data class HistoryState(val days: List<Pair<LocalDate, List<Entry>>>, val hasMore: Boolean)

data class EditorState(val original: Entry, val draft: Entry, val problems: Set<EntryProblem> = emptySet())

sealed interface JournalMessage {
    data class Logged(val entry: Entry) : JournalMessage
    data class Deleted(val entry: Entry) : JournalMessage
    data class Discarded(val editor: EditorState) : JournalMessage
    data object Failed : JournalMessage
}

@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModel(
    private val repository: JournalRepository,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    private val date = MutableStateFlow(currentDate())
    private val historyDays = MutableStateFlow(HISTORY_PAGE)
    private var lastLogged: Entry? = null

    private val _editor = MutableStateFlow<EditorState?>(null)
    val editor: StateFlow<EditorState?> = _editor.asStateFlow()

    private val _message = MutableStateFlow<JournalMessage?>(null)
    val message: StateFlow<JournalMessage?> = _message.asStateFlow()

    val today: StateFlow<TodayState?> = date
        .flatMapLatest { day ->
            repository.entriesOn(day).map { TodayState(day, it, dayEnergy(it)) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    val history: StateFlow<HistoryState?> = historyDays
        .flatMapLatest { days ->
            repository.recentDays(days + 1).map { entries ->
                val grouped = entries.groupBy(Entry::date).toList()
                HistoryState(grouped.take(days), grouped.size > days)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun refreshDate() {
        date.value = currentDate()
    }

    fun showMoreHistory() {
        historyDays.update { it + HISTORY_PAGE }
    }

    fun log(kind: EntryKind) {
        val time = now()
        if (EntryRules.isAccidentalRepeat(lastLogged, kind, time)) return
        val entry = EntryRules.quickEntry(newId(), kind, time, zone())
        lastLogged = entry
        refreshDate()
        write(JournalMessage.Logged(entry), onFailed = { lastLogged = null }) { repository.save(entry) }
    }

    fun edit(entry: Entry) {
        _message.value = null
        _editor.value = EditorState(entry, entry)
    }

    fun change(draft: Entry) {
        _editor.update { editor ->
            editor?.copy(
                draft = draft,
                problems = if (editor.problems.isEmpty()) emptySet() else EntryRules.problems(draft, now()),
            )
        }
    }

    fun saveEdit() {
        val editor = _editor.value ?: return
        val problems = EntryRules.problems(editor.draft, now())
        if (problems.isNotEmpty()) {
            _editor.value = editor.copy(problems = problems)
            return
        }
        if (editor.draft == editor.original) {
            _editor.value = null
            return
        }
        write(null, onSaved = { _editor.value = null }) {
            repository.save(editor.draft.copy(updatedAt = now()))
        }
    }

    fun dismissEdit() {
        val editor = _editor.value ?: return
        _editor.value = null
        if (editor.draft != editor.original) _message.value = JournalMessage.Discarded(editor)
    }

    fun deleteEdited() {
        val entry = _editor.value?.original ?: return
        _editor.value = null
        write(JournalMessage.Deleted(entry)) { repository.delete(entry.id) }
    }

    fun undo() {
        when (val message = _message.value) {
            is JournalMessage.Logged -> {
                lastLogged = null
                write(null) { repository.delete(message.entry.id) }
            }
            is JournalMessage.Deleted -> write(null) { repository.save(message.entry) }
            is JournalMessage.Discarded -> {
                _message.value = null
                _editor.value = message.editor
            }
            JournalMessage.Failed, null -> Unit
        }
    }

    fun clearMessage(shown: JournalMessage) {
        _message.update { if (it == shown) null else it }
    }

    private fun write(
        success: JournalMessage?,
        onSaved: () -> Unit = {},
        onFailed: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                block()
                _message.value = success
                onSaved()
            } catch (_: SQLiteException) {
                _message.value = JournalMessage.Failed
                onFailed()
            }
        }
    }

    private fun currentDate(): LocalDate = now().atZone(zone()).toLocalDate()

    private companion object {
        const val HISTORY_PAGE = 30
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
