package io.github.jyunlion.healthhub.core.journal

import java.time.Instant

private const val SAME_SLOT_WEIGHT = 2

fun frequentMeals(
    entries: List<Entry>,
    saved: List<SavedMeal>,
    slot: MealSlot,
    limit: Int,
): List<EntryDetail.Meal> {
    val savedByName = saved.associateBy(SavedMeal::name)
    return rankedNames(entries, slot).mapNotNull { savedByName[it]?.toDetail(slot) }.take(limit)
}

private fun rankedNames(entries: List<Entry>, slot: MealSlot): List<String> = entries
    .mapNotNull { entry -> (entry.detail as? EntryDetail.Meal)?.let { NamedMeal(it, entry.occurredAt) } }
    .filter { it.meal.name.isNotBlank() }
    .groupBy { it.meal.name.trim() }
    .map { (name, eaten) ->
        RankedName(
            name = name,
            score = eaten.sumOf { if (it.meal.slot == slot) SAME_SLOT_WEIGHT else 1 },
            latest = eaten.maxOf(NamedMeal::at),
        )
    }
    .sortedWith(compareByDescending(RankedName::score).thenByDescending(RankedName::latest))
    .map(RankedName::name)

private data class NamedMeal(val meal: EntryDetail.Meal, val at: Instant)

private data class RankedName(val name: String, val score: Int, val latest: Instant)
