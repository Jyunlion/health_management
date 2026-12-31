package io.github.jyunlion.healthhub.pattern

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.pattern.Appetite
import io.github.jyunlion.healthhub.core.pattern.AppetitePatterns
import io.github.jyunlion.healthhub.core.pattern.DiscomfortPatterns
import io.github.jyunlion.healthhub.core.pattern.Onset
import io.github.jyunlion.healthhub.core.pattern.appetitePatterns
import io.github.jyunlion.healthhub.core.pattern.discomfortPatterns
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.trend.TrendPeriod
import io.github.jyunlion.healthhub.core.trend.trendDates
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
import kotlinx.coroutines.flow.update

data class AppetiteState(val today: LocalDate, val period: TrendPeriod, val patterns: AppetitePatterns)

data class PatternState(val today: LocalDate, val period: TrendPeriod, val onset: Onset, val patterns: DiscomfortPatterns)

@OptIn(ExperimentalCoroutinesApi::class)
class PatternViewModel(
    private val journal: JournalRepository,
    private val synced: SyncedRepository,
    private val today: () -> LocalDate = LocalDate::now,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val shown = MutableStateFlow(today() to TrendPeriod.QUARTER)
    private val symptom = MutableStateFlow<Symptom?>(null)
    private val onset = MutableStateFlow(Onset.SAME_DAY)
    private val appetite = MutableStateFlow(Appetite.HUNGER)

    val state: StateFlow<PatternState?> = shown
        .flatMapLatest { (day, period) ->
            val dates = trendDates(period, day)
            combine(journal.entriesBetween(dates), synced.between(dates), symptom, onset) { entries, days, chosen, wanted ->
                PatternState(day, period, wanted, discomfortPatterns(entries, sleepOf(days), day, chosen, wanted))
            }
        }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    val appetites: StateFlow<AppetiteState?> = shown
        .flatMapLatest { (day, period) ->
            val dates = trendDates(period, day)
            combine(journal.entriesBetween(dates), synced.between(dates), appetite) { entries, days, chosen ->
                AppetiteState(day, period, appetitePatterns(entries, sleepOf(days), day, chosen))
            }
        }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun choose(wanted: Appetite) {
        appetite.value = wanted
    }

    fun choose(wanted: Symptom?) {
        symptom.value = wanted
    }

    fun choose(wanted: Onset) {
        onset.value = wanted
    }

    fun choose(period: TrendPeriod) {
        shown.value = today() to period
    }

    fun refreshDate() = shown.update { (_, period) -> today() to period }

    private fun sleepOf(days: List<SyncedDay>) =
        days.mapNotNull { day -> day.sleep?.let { day.date to it.value.asleep } }.toMap()

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
