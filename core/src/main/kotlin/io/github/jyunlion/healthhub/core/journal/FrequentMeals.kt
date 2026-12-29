package io.github.jyunlion.healthhub.core.journal

import java.time.Instant

private const val SAME_SLOT_WEIGHT = 2

fun frequentMeals(entries: List<Entry>, slot: MealSlot, limit: Int): List<EntryDetail.Meal> = entries
    .mapNotNull { entry -> (entry.detail as? EntryDetail.Meal)?.let { NamedMeal(it, entry.occurredAt) } }
    .filter { it.meal.name.isNotBlank() }
    .groupBy { it.meal.name.trim() }
    .map { (name, eaten) ->
        val latest = eaten.maxBy(NamedMeal::at)
        val known = eaten.filter { it.meal.energy != null }.maxByOrNull(NamedMeal::at) ?: latest
        RankedMeal(
            meal = known.meal.copy(slot = slot, name = name),
            score = eaten.sumOf { if (it.meal.slot == slot) SAME_SLOT_WEIGHT else 1 },
            latest = latest.at,
        )
    }
    .sortedWith(compareByDescending(RankedMeal::score).thenByDescending(RankedMeal::latest))
    .take(limit)
    .map(RankedMeal::meal)

private data class NamedMeal(val meal: EntryDetail.Meal, val at: Instant)

private data class RankedMeal(val meal: EntryDetail.Meal, val score: Int, val latest: Instant)
