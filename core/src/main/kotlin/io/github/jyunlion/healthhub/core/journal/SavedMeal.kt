package io.github.jyunlion.healthhub.core.journal

import java.text.Normalizer
import java.time.Instant

data class SavedMeal(
    val name: String,
    val energy: Energy?,
    val nutrients: Nutrients,
    val lastEatenAt: Instant,
    val barcode: String? = null,
) {
    val hasNumbers: Boolean get() = energy != null || !nutrients.isEmpty

    fun toDetail(slot: MealSlot): EntryDetail.Meal = EntryDetail.Meal(slot, name, energy, nutrients)
}

fun savedMealAfter(saved: SavedMeal?, entry: Entry, serving: EntryDetail.Meal? = null): SavedMeal? {
    val meal = entry.detail as? EntryDetail.Meal ?: return null
    if (meal.name.isBlank()) return null
    val single = serving ?: meal.serving(saved)
    val eaten = SavedMeal(saved?.name ?: meal.name.trim(), single.energy, single.nutrients, entry.occurredAt)
    return when {
        saved == null -> eaten
        !eaten.hasNumbers -> saved.copy(lastEatenAt = maxOf(saved.lastEatenAt, eaten.lastEatenAt))
        saved.hasNumbers && eaten.lastEatenAt < saved.lastEatenAt -> saved
        else -> eaten.copy(lastEatenAt = maxOf(saved.lastEatenAt, eaten.lastEatenAt), barcode = saved.barcode)
    }
}

fun searchMeals(meals: List<SavedMeal>, keywords: String): List<SavedMeal> {
    val whole = searchable(keywords)
    return meals
        .filter { hasKeywords(it.name, keywords) }
        .sortedWith(
            compareByDescending<SavedMeal> { whole.isNotEmpty() && searchable(it.name) == whole }
                .thenByDescending { whole.isNotEmpty() && searchable(it.name).startsWith(whole) }
                .thenByDescending(SavedMeal::lastEatenAt),
        )
}

fun hasKeywords(name: String, keywords: String): Boolean {
    val searched = searchable(name)
    return keywords.trim().split(whitespace).map(::searchable).all(searched::contains)
}

fun List<SavedMeal>.named(name: String): SavedMeal? =
    firstOrNull { it.name == name } ?: firstOrNull { searchable(it.name) == searchable(name) }

internal fun List<SavedMeal>.bySearchableName(): Map<String, SavedMeal> =
    sortedBy(SavedMeal::lastEatenAt).associateBy { searchable(it.name) }

private val whitespace = Regex("""\s+""")

fun searchable(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase().replace(whitespace, "")
