package io.github.jyunlion.healthhub.core.pattern

import io.github.jyunlion.healthhub.core.food.withoutWeight
import io.github.jyunlion.healthhub.core.journal.DayEnergy
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.journal.dayEnergy
import io.github.jyunlion.healthhub.core.journal.searchable
import java.time.Duration
import java.time.LocalDate
import kotlin.math.roundToInt

const val MIN_COMPARED_DAYS = 3
val MEAL_WINDOW: Duration = Duration.ofHours(8)
private const val NIGHT_ENDS_AT_HOUR = 5

enum class Onset(val days: Long) { SAME_DAY(0), NEXT_DAY(1) }

data class Episode(val entry: Entry, val mealsBefore: List<Entry>, val sleepAfter: Duration?)

data class NightAverage(val nights: Int, val asleep: Duration)

data class EnergyAverage(val days: Int, val kcal: Int, val isEstimate: Boolean)

data class DayGroup(val days: Int, val withDiscomfort: Int, val nights: NightAverage?)

data class MealPattern(val name: String, val eaten: DayGroup, val notEaten: DayGroup)

data class DiscomfortPatterns(
    val symptom: Symptom?,
    val symptoms: List<Symptom>,
    val recordedDays: Int,
    val episodes: List<Episode>,
    val nightsWith: NightAverage?,
    val nightsWithout: NightAverage?,
    val energyWith: EnergyAverage?,
    val energyWithout: EnergyAverage?,
    val meals: List<MealPattern>,
)

fun discomfortPatterns(
    entries: List<Entry>,
    sleep: Map<LocalDate, Duration>,
    today: LocalDate,
    symptom: Symptom?,
    onset: Onset = Onset.SAME_DAY,
): DiscomfortPatterns {
    val discomforts = entries.filter { it.detail is EntryDetail.Discomfort }
    val chosen = discomforts
        .filter { symptom == null || symptom in (it.detail as EntryDetail.Discomfort).symptoms }
        .sortedByDescending(Entry::occurredAt)
    val meals = entries.filter { it.detail is EntryDetail.Meal }.sortedBy(Entry::occurredAt)
    val firstDate = entries.minOfOrNull(Entry::date) ?: today
    val days = meals.map(Entry::loggedDay).filter { it >= firstDate && it.plusDays(onset.days) < today }.toSet()
    val daysWith = chosen.map { it.loggedDay.minusDays(onset.days) }.toSet()
    val energies = meals.filter { it.loggedDay in days }.groupBy(Entry::loggedDay)
        .mapValues { (_, eaten) -> dayEnergy(eaten) }
        .filterValues { it.mealsWithoutEnergy == 0 }
    return DiscomfortPatterns(
        symptom = symptom,
        symptoms = discomforts.flatMap { (it.detail as EntryDetail.Discomfort).symptoms }.distinct().sorted(),
        recordedDays = days.size,
        episodes = chosen.map { episode ->
            Episode(episode, meals.filter { it.isShortlyBefore(episode) }, sleep[episode.loggedDay.plusDays(1)])
        },
        nightsWith = nightAverage(days.filter { it in daysWith }, sleep),
        nightsWithout = nightAverage(days.filter { it !in daysWith }, sleep),
        energyWith = energyAverage(energies.filterKeys { it in daysWith }.values),
        energyWithout = energyAverage(energies.filterKeys { it !in daysWith }.values),
        meals = mealPatterns(meals, daysWith, days, sleep),
    )
}

private fun mealPatterns(
    meals: List<Entry>,
    daysWith: Set<LocalDate>,
    days: Set<LocalDate>,
    sleep: Map<LocalDate, Duration>,
): List<MealPattern> {
    return meals
        .filter { it.loggedDay in days && it.mealName.isNotBlank() }
        .groupBy { searchable(withoutWeight(it.mealName)) }
        .values
        .mapNotNull { eaten ->
            val eatenDays = eaten.map(Entry::loggedDay).toSet()
            val otherDays = days - eatenDays
            if (eatenDays.size < MIN_COMPARED_DAYS || otherDays.size < MIN_COMPARED_DAYS) return@mapNotNull null
            MealPattern(
                name = withoutWeight(eaten.last().mealName),
                eaten = DayGroup(eatenDays.size, eatenDays.count { it in daysWith }, nightAverage(eatenDays, sleep)),
                notEaten = DayGroup(otherDays.size, otherDays.count { it in daysWith }, nightAverage(otherDays, sleep)),
            )
        }
        .sortedWith(
            compareByDescending<MealPattern> { it.eaten.share - it.notEaten.share }
                .thenByDescending { it.eaten.days }
                .thenBy(MealPattern::name),
        )
}

private val DayGroup.share: Double get() = withDiscomfort.toDouble() / days

private val Entry.mealName: String get() = (detail as? EntryDetail.Meal)?.name.orEmpty()

internal fun Entry.isShortlyBefore(felt: Entry): Boolean =
    occurredAt <= felt.occurredAt && Duration.between(occurredAt, felt.occurredAt) <= MEAL_WINDOW

internal val Entry.loggedDay: LocalDate
    get() = if (occurredAt.atZone(zone).hour < NIGHT_ENDS_AT_HOUR) date.minusDays(1) else date

private fun nightAverage(days: Collection<LocalDate>, sleep: Map<LocalDate, Duration>): NightAverage? =
    nightAverage(days.mapNotNull { sleep[it.plusDays(1)] })

internal fun nightAverage(nights: List<Duration>): NightAverage? {
    if (nights.size < MIN_COMPARED_DAYS) return null
    return NightAverage(nights.size, nights.reduce(Duration::plus).dividedBy(nights.size.toLong()))
}

private fun energyAverage(days: Collection<DayEnergy>): EnergyAverage? {
    if (days.size < MIN_COMPARED_DAYS) return null
    return EnergyAverage(
        days = days.size,
        kcal = days.mapNotNull(DayEnergy::kcal).average().roundToInt(),
        isEstimate = days.any(DayEnergy::includesEstimate),
    )
}
