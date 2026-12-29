package io.github.jyunlion.healthhub.pattern

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.pattern.DiscomfortPatterns
import io.github.jyunlion.healthhub.core.pattern.discomfortPatterns
import io.github.jyunlion.healthhub.core.pattern.patternDates
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.journal.JournalRepository
import io.github.jyunlion.healthhub.synced.SyncedRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class PatternState(val today: LocalDate, val patterns: DiscomfortPatterns)

@OptIn(ExperimentalCoroutinesApi::class)
class PatternViewModel(
    private val journal: JournalRepository,
    private val synced: SyncedRepository,
    private val today: () -> LocalDate = LocalDate::now,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val date = MutableStateFlow(today())
    private val symptom = MutableStateFlow<Symptom?>(null)

    val state: StateFlow<PatternState?> = date
        .flatMapLatest { day ->
            val dates = patternDates(day)
            combine(journal.entriesBetween(dates), synced.between(dates), symptom) { entries, days, chosen ->
                PatternState(day, discomfortPatterns(entries, sleepOf(days), day, chosen))
            }
        }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun choose(wanted: Symptom?) {
        symptom.value = wanted
    }

    fun refreshDate() {
        date.value = today()
    }

    private fun sleepOf(days: List<SyncedDay>) =
        days.mapNotNull { day -> day.sleep?.let { day.date to it.value.asleep } }.toMap()

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
