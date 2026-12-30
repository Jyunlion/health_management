package io.github.jyunlion.healthhub.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.review.PeriodFacts
import io.github.jyunlion.healthhub.core.review.UsualWeek
import io.github.jyunlion.healthhub.core.review.periodFacts
import io.github.jyunlion.healthhub.core.review.usualDates
import io.github.jyunlion.healthhub.core.review.usualWeek
import io.github.jyunlion.healthhub.core.review.weekOf
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.trend.TrendPeriod
import io.github.jyunlion.healthhub.core.trend.trendDates
import io.github.jyunlion.healthhub.core.weight.dailyWeights
import io.github.jyunlion.healthhub.journal.JournalRepository
import io.github.jyunlion.healthhub.synced.SyncedRepository
import io.github.jyunlion.healthhub.weight.WeightRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class WeekDay(val date: LocalDate, val entries: List<Entry>)

data class WeekState(val today: LocalDate, val week: PeriodFacts, val before: PeriodFacts, val usual: UsualWeek?, val entries: List<Entry>) {
    val days: List<WeekDay> get() = week.dates.days().map { date -> WeekDay(date, entries.filter { it.date == date }) }
    val isCurrent: Boolean get() = today in week.dates
}

data class SummaryState(val today: LocalDate, val period: TrendPeriod, val facts: PeriodFacts)

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModel(
    private val journal: JournalRepository,
    private val synced: SyncedRepository,
    private val weights: WeightRepository,
    private val today: () -> LocalDate = LocalDate::now,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val shownWeek = MutableStateFlow(lastWeek())
    private val period = MutableStateFlow(today() to TrendPeriod.MONTH)

    val week: StateFlow<WeekState?> = shownWeek
        .flatMapLatest { (today, day) ->
            val dates = weekOf(day)
            val before = weekOf(day.minusWeeks(1))
            val usual = usualDates(dates)
            combine(facts(today, listOf(dates, before, usual)), journal.countsBetween(usual)) { loaded, counts ->
                val (week, previous, earlier) = loaded.facts
                WeekState(today, week, previous, usualWeek(earlier, counts.map { it.date }), loaded.entries.filter { it.date in dates })
            }
        }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    val summary: StateFlow<SummaryState?> = period
        .flatMapLatest { (today, chosen) ->
            facts(today, listOf(trendDates(chosen, today))).map { SummaryState(today, chosen, it.facts.single()) }
        }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun openWeek() {
        shownWeek.value = lastWeek()
    }

    fun moveWeek(weeks: Long) = shownWeek.update { (_, day) -> today() to minOf(day.plusWeeks(weeks), today()) }

    fun openSummary() = choose(TrendPeriod.MONTH)

    fun choose(wanted: TrendPeriod) {
        period.value = today() to wanted
    }

    private fun lastWeek() = today() to today().minusWeeks(1)

    private fun facts(today: LocalDate, periods: List<ClosedRange<LocalDate>>): Flow<LoadedFacts> {
        val dates = periods.minOf { it.start }..periods.maxOf { it.endInclusive }
        return combine(
            journal.entriesBetween(dates),
            synced.between(dates),
            weights.between(dates),
        ) { entries, days, manual ->
            val measured = dailyWeights(manual, days.mapNotNull(SyncedDay::weight))
            LoadedFacts(periods.map { periodFacts(it, today, entries, days, measured) }, entries)
        }
    }

    private class LoadedFacts(val facts: List<PeriodFacts>, val entries: List<Entry>)

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}

private fun ClosedRange<LocalDate>.days(): List<LocalDate> =
    generateSequence(start) { it.plusDays(1) }.takeWhile { it <= endInclusive }.toList()
