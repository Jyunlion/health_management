package io.github.jyunlion.healthhub.core.review

import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.journal.energyAmounts
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.weight.DailyWeight
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

const val RECENT_DAYS = 7L

data class DayAverage(val value: Double, val days: Int)

data class PeriodFacts(
    val dates: ClosedRange<LocalDate>,
    val loggedDays: Int,
    val counts: Map<EntryKind, Int>,
    val discomforts: List<Entry>,
    val sleepMinutes: DayAverage?,
    val steps: DayAverage?,
    val energy: DayAverage?,
    val energyIsEstimate: Boolean,
    val mealsWithoutEnergy: Int,
    val firstWeight: DailyWeight?,
    val lastWeight: DailyWeight?,
    val burned: DayAverage?,
) {
    val symptoms: Map<Symptom, Int>
        get() = discomforts
            .flatMap { (it.detail as EntryDetail.Discomfort).symptoms }
            .groupingBy { it }
            .eachCount()
}

fun weekOf(date: LocalDate): ClosedRange<LocalDate> {
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return monday..monday.plusDays(6)
}

fun recentDates(today: LocalDate): ClosedRange<LocalDate> = today.minusDays(RECENT_DAYS)..today.minusDays(1)

fun periodFacts(
    dates: ClosedRange<LocalDate>,
    today: LocalDate,
    entries: List<Entry>,
    days: List<SyncedDay>,
    weights: List<DailyWeight>,
): PeriodFacts {
    val logged = entries.filter { it.date in dates }
    val synced = days.filter { it.date in dates }
    val measured = weights.filter { it.date in dates }
    val finished = logged.filter { it.date < today }
    val missing = energyAmounts(finished).missing
    val energy = energyAmounts(finished.filter { it.date !in missing })
    return PeriodFacts(
        dates = dates,
        loggedDays = logged.distinctBy(Entry::date).size,
        counts = logged.groupingBy { it.detail.kind }.eachCount(),
        discomforts = logged.filter { it.detail is EntryDetail.Discomfort }.sortedBy(Entry::occurredAt),
        sleepMinutes = average(synced.mapNotNull { it.sleep?.value?.asleep?.toMinutes()?.toDouble() }),
        steps = average(synced.filter { it.date < today }.mapNotNull { it.steps?.value?.toDouble() }),
        energy = average(energy.daily.values),
        energyIsEstimate = energy.includesEstimate,
        mealsWithoutEnergy = missing.values.sum(),
        firstWeight = measured.minByOrNull(DailyWeight::date),
        lastWeight = measured.maxByOrNull(DailyWeight::date),
        burned = average(synced.filter { it.date < today }.mapNotNull { it.burned?.value?.total?.toDouble() }),
    )
}

private fun average(values: Collection<Double>): DayAverage? =
    if (values.isEmpty()) null else DayAverage(values.average(), values.size)
