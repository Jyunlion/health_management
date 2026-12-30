package io.github.jyunlion.healthhub.core.food

import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.searchable
import io.github.jyunlion.healthhub.core.journal.withPortion

val GRAMS_RANGE = 1..5_000

data class WeighedName(val food: String, val grams: Int)

private val weightSuffix = Regex("""^(.*\S)\s*[（(]\s*(\d{1,4})\s*克\s*[）)]\s*$""")

fun weighedName(name: String): WeighedName? {
    val (food, grams) = weightSuffix.find(name)?.destructured ?: return null
    return grams.toInt().takeIf { it in GRAMS_RANGE }?.let { WeighedName(food.trim(), it) }
}

fun withoutWeight(name: String): String = weighedName(name)?.food ?: name.trim()

fun EntryDetail.Meal.weighed(): EntryDetail.Meal? =
    takeIf { energy?.basis == EnergyBasis.FOOD_TABLE && weighedName(name) != null }

fun EntryDetail.Meal.withGrams(grams: Int): EntryDetail.Meal {
    val digits = weightSuffix.find(name)?.groups?.get(2)?.range ?: return this
    return copy(name = name.replaceRange(digits, grams.toString()))
}

fun EntryDetail.Meal.hasNumbersOf(other: EntryDetail.Meal): Boolean =
    energy == other.energy && nutrients == other.nutrients

fun EntryDetail.Meal.followingWeight(
    before: EntryDetail.Meal,
    weighed: EntryDetail.Meal?,
    foods: List<Food>,
): EntryDetail.Meal {
    if (weighed == null || name == before.name || !hasNumbersOf(before) || energy?.basis != EnergyBasis.FOOD_TABLE) return this
    val from = weighedName(weighed.name) ?: return this
    val to = weighedName(name) ?: return this
    if (searchable(from.food) != searchable(to.food)) return this
    val food = foods.firstOrNull { it.isCalled(from.food) && it.eaten(from.grams, slot).hasNumbersOf(weighed) }
    val numbers = when {
        from.grams == to.grams -> weighed
        food != null -> food.eaten(to.grams, slot)
        else -> weighed.copy(portion = from.grams.toDouble()).withPortion(to.grams.toDouble())
    }
    return copy(energy = numbers.energy, nutrients = numbers.nutrients)
}
