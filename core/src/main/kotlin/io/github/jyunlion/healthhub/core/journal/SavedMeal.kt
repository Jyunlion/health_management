package io.github.jyunlion.healthhub.core.journal

import java.text.Normalizer
import java.time.Instant

data class SavedMeal(
    val name: String,
    val energy: Energy?,
    val nutrients: Nutrients,
    val lastEatenAt: Instant,
) {
    val hasNumbers: Boolean get() = energy != null || !nutrients.isEmpty

    fun toDetail(slot: MealSlot): EntryDetail.Meal = EntryDetail.Meal(slot, name, energy, nutrients)
}

fun savedMealAfter(saved: SavedMeal?, entry: Entry): SavedMeal? {
    val meal = entry.detail as? EntryDetail.Meal ?: return null
    if (meal.name.isBlank()) return null
    val eaten = SavedMeal(meal.name.trim(), meal.energy, meal.nutrients, entry.occurredAt)
    return when {
        saved == null -> eaten
        !eaten.hasNumbers -> saved.copy(lastEatenAt = maxOf(saved.lastEatenAt, eaten.lastEatenAt))
        saved.hasNumbers && eaten.lastEatenAt < saved.lastEatenAt -> saved
        else -> eaten.copy(lastEatenAt = maxOf(saved.lastEatenAt, eaten.lastEatenAt))
    }
}

fun searchMeals(meals: List<SavedMeal>, keywords: String): List<SavedMeal> {
    val wanted = keywords.trim().split(whitespace).map(::searchable).filter(String::isNotEmpty)
    val whole = searchable(keywords)
    return meals
        .filter { meal -> searchable(meal.name).let { name -> wanted.all(name::contains) } }
        .sortedWith(
            compareByDescending<SavedMeal> { whole.isNotEmpty() && searchable(it.name) == whole }
                .thenByDescending { whole.isNotEmpty() && searchable(it.name).startsWith(whole) }
                .thenByDescending(SavedMeal::lastEatenAt),
        )
}

fun List<SavedMeal>.named(name: String): SavedMeal? = firstOrNull { searchable(it.name) == searchable(name) }

private val whitespace = Regex("""\s+""")

private fun searchable(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase().replace(whitespace, "")
