package io.github.jyunlion.healthhub.trend

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.MealAmounts
import io.github.jyunlion.healthhub.core.journal.energyAmounts
import io.github.jyunlion.healthhub.core.journal.proteinAmounts
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.trend.Trend
import io.github.jyunlion.healthhub.core.trend.TrendMetric
import io.github.jyunlion.healthhub.core.trend.TrendPeriod
import io.github.jyunlion.healthhub.core.trend.trend
import io.github.jyunlion.healthhub.core.trend.trendDates
import io.github.jyunlion.healthhub.core.weight.Weight
import io.github.jyunlion.healthhub.journal.JournalRepository
import io.github.jyunlion.healthhub.journal.KindCount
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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class TrendChoice(
    val metric: TrendMetric = TrendMetric.MEAL,
    val period: TrendPeriod = TrendPeriod.MONTH,
    val today: LocalDate,
)

data class TrendState(
    val trend: Trend,
    val sources: Set<Source>,
    val hasManual: Boolean,
    val amounts: MealAmounts? = null,
    val complete: Trend? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TrendViewModel(
    private val journal: JournalRepository,
    private val synced: SyncedRepository,
    private val weights: WeightRepository,
    private val today: () -> LocalDate = LocalDate::now,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _choice = MutableStateFlow(TrendChoice(today = today()))
    val choice: StateFlow<TrendChoice> = _choice.asStateFlow()

    val state: StateFlow<TrendState?> = _choice
        .flatMapLatest(::load)
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun choose(metric: TrendMetric) = _choice.update { it.copy(metric = metric, today = today()) }

    fun choose(period: TrendPeriod) = _choice.update { it.copy(period = period, today = today()) }

    fun refreshDate() = _choice.update { it.copy(today = today()) }

    private fun load(choice: TrendChoice): Flow<TrendState> {
        val dates = trendDates(choice.period, choice.today)
        return when (choice.metric) {
            TrendMetric.SLEEP -> syncedValues(choice, dates) { day ->
                day.sleep?.let { Sourced(it.source, it.value.asleep.toMinutes().toDouble()) }
            }
            TrendMetric.STEPS -> syncedValues(choice, dates) { day ->
                day.steps?.let { Sourced(it.source, it.value.toDouble()) }
            }
            TrendMetric.WORKOUT -> syncedValues(choice, dates) { day ->
                val timed = day.workouts.filter { it.value.duration != null }
                timed.firstOrNull()?.let { first ->
                    Sourced(first.source, timed.sumOf { it.value.duration?.toMinutes() ?: 0 }.toDouble())
                }
            }
            TrendMetric.WEIGHT -> combine(weights.between(dates), synced.between(dates)) { manual, days ->
                weightState(choice, manual, days.mapNotNull(SyncedDay::weight))
            }
            TrendMetric.MEAL -> counts(choice, dates, EntryKind.MEAL)
            TrendMetric.ENERGY -> amounts(choice, dates, ::energyAmounts)
            TrendMetric.PROTEIN -> amounts(choice, dates, ::proteinAmounts)
            TrendMetric.HUNGER -> counts(choice, dates, EntryKind.HUNGER)
            TrendMetric.CRAVING -> counts(choice, dates, EntryKind.CRAVING)
            TrendMetric.DISCOMFORT -> counts(choice, dates, EntryKind.DISCOMFORT)
        }
    }

    private fun syncedValues(
        choice: TrendChoice,
        dates: ClosedRange<LocalDate>,
        value: (SyncedDay) -> Sourced<Double>?,
    ): Flow<TrendState> = synced.between(dates).map { days ->
        val found = days.mapNotNull { day -> value(day)?.let { day.date to it } }.toMap()
        TrendState(choice.trendOf(found.mapValues { it.value.value }), found.values.map { it.source }.toSet(), false)
    }

    private fun weightState(
        choice: TrendChoice,
        manual: List<Weight>,
        readings: List<Sourced<WeightReading>>,
    ): TrendState {
        val manualByDate = manual.groupBy(Weight::date).mapValues { (_, day) -> day.maxBy(Weight::measuredAt) }
        val syncedByDate = readings.associateBy { it.value.date }
        val usesManual = manualByDate.filter { (date, weight) ->
            val reading = syncedByDate[date]
            reading == null || weight.measuredAt >= reading.value.measuredAt
        }
        val usesSynced = syncedByDate - usesManual.keys
        val daily = usesManual.mapValues { it.value.kilograms } + usesSynced.mapValues { it.value.value.kilograms }
        return TrendState(choice.trendOf(daily), usesSynced.values.map { it.source }.toSet(), usesManual.isNotEmpty())
    }

    private fun counts(choice: TrendChoice, dates: ClosedRange<LocalDate>, kind: EntryKind): Flow<TrendState> =
        journal.countsBetween(dates).map { counts ->
            val daily = counts.filter { it.kind == kind }.associate { it.date to it.count.toDouble() }
            TrendState(choice.trendOf(daily), emptySet(), daily.isNotEmpty())
        }

    private fun amounts(
        choice: TrendChoice,
        dates: ClosedRange<LocalDate>,
        amounts: (List<Entry>) -> MealAmounts,
    ): Flow<TrendState> = journal.entriesBetween(dates).map { entries ->
        val found = amounts(entries)
        TrendState(choice.trendOf(found.daily), emptySet(), found.daily.isNotEmpty(), found, choice.trendOf(found.daily - found.missing.keys))
    }

    private fun TrendChoice.trendOf(daily: Map<LocalDate, Double>) = trend(metric, period, today, daily)

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
