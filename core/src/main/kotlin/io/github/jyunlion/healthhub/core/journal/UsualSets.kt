package io.github.jyunlion.healthhub.core.journal

import java.time.Duration
import java.time.Instant

private const val MIN_TIMES_TOGETHER = 2
private const val SAME_SLOT_SCORE = 2
private val SITTING_GAP: Duration = Duration.ofMinutes(30)

data class MealSet(val meals: List<SavedMeal>) {
    val names: List<String> get() = meals.map(SavedMeal::name)

    val energy: Energy?
        get() {
            val known = meals.mapNotNull(SavedMeal::energy)
            if (known.size < meals.size) return null
            val basis = known.firstOrNull(Energy::isEstimate)?.basis ?: EnergyBasis.LABEL
            return Energy(known.sumOf(Energy::kcal), basis)
        }
}

fun usualSets(entries: List<Entry>, saved: List<SavedMeal>, slot: MealSlot, limit: Int): List<MealSet> {
    val savedByName = saved.associateBy(SavedMeal::name)
    return sittings(entries)
        .groupBy { sitting -> sitting.map(NamedEntry::name).toSet() }
        .filter { (names, sittings) -> names.size > 1 && sittings.size >= MIN_TIMES_TOGETHER }
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<Set<String>, List<List<NamedEntry>>>> { (_, sittings) ->
                sittings.sumOf { if (it.first().slot == slot) SAME_SLOT_SCORE else 1 }
            }.thenByDescending { (_, sittings) -> sittings.maxOf { it.last().at } },
        )
        .mapNotNull { (names, _) ->
            names.mapNotNull(savedByName::get).takeIf { it.size == names.size }?.let(::MealSet)
        }
        .take(limit)
}

fun List<MealSet>.withKeywords(keywords: String): List<MealSet> =
    filter { set -> set.names.any { hasKeywords(it, keywords) } }

private fun sittings(entries: List<Entry>): List<List<NamedEntry>> = entries
    .mapNotNull { entry ->
        (entry.detail as? EntryDetail.Meal)
            ?.takeIf { it.name.isNotBlank() }
            ?.let { NamedEntry(it.name.trim(), it.slot, entry.occurredAt) }
    }
    .sortedWith(compareBy(NamedEntry::at, NamedEntry::name))
    .fold(mutableListOf<MutableList<NamedEntry>>()) { found, meal ->
        val current = found.lastOrNull()
        if (current != null && Duration.between(current.last().at, meal.at) <= SITTING_GAP) {
            current += meal
        } else {
            found += mutableListOf(meal)
        }
        found
    }

private data class NamedEntry(val name: String, val slot: MealSlot, val at: Instant)
