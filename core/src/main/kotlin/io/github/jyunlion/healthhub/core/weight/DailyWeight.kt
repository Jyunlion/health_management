package io.github.jyunlion.healthhub.core.weight

import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.WeightReading
import java.time.LocalDate

data class DailyWeight(val date: LocalDate, val kilograms: Double, val source: Source?)

fun dailyWeights(manual: List<Weight>, readings: List<Sourced<WeightReading>>): List<DailyWeight> {
    val manualByDate = manual.groupBy(Weight::date).mapValues { (_, day) -> day.maxBy(Weight::measuredAt) }
    val syncedByDate = readings.associateBy { it.value.date }
    return (manualByDate.keys + syncedByDate.keys).sorted().mapNotNull { date ->
        val own = manualByDate[date]
        val synced = syncedByDate[date]
        when {
            own != null && (synced == null || own.measuredAt >= synced.value.measuredAt) ->
                DailyWeight(date, own.kilograms, null)
            synced != null -> DailyWeight(date, synced.value.kilograms, synced.source)
            else -> null
        }
    }
}
