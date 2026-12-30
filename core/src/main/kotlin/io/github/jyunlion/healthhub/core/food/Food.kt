package io.github.jyunlion.healthhub.core.food

import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.searchable
import io.github.jyunlion.healthhub.core.product.NutritionFacts
import kotlin.math.roundToInt

private const val COLUMNS = 8
private const val HUNDRED = 100.0
private const val TENTHS = 10.0
private const val ALIAS_SEPARATOR = '|'
private val whitespace = Regex("""\s+""")

val GRAMS_RANGE = 1..5_000

enum class FoodState { RAW, COOKED }

data class Food(
    val name: String,
    val aliases: List<String>,
    val hundred: NutritionFacts,
    val unitGrams: Int?,
    val state: FoodState? = null,
) {
    internal val searchNames: List<String> by lazy { (listOf(name) + aliases).map(::searchable) }

    fun calledBy(keywords: String): String {
        val words = searchWords(keywords)
        return (listOf(name) + aliases).firstOrNull { called -> words.all(searchable(called)::contains) } ?: name
    }

    fun eaten(grams: Int, slot: MealSlot, named: String = name): EntryDetail.Meal {
        val facts = hundred.times(grams / HUNDRED)
        val kcal = facts.kcal?.roundToInt()?.takeIf { it in EntryRules.ENERGY_RANGE }
        return EntryDetail.Meal(
            slot = slot,
            name = named,
            energy = kcal?.let { Energy(it, EnergyBasis.FOOD_TABLE) },
            nutrients = Nutrients(facts.protein?.tenths(), facts.carbs?.tenths(), facts.fat?.tenths()),
        )
    }

    private fun Double.tenths(): Double = (this * TENTHS).roundToInt() / TENTHS
}

fun parseFoods(lines: Sequence<String>): List<Food> = lines.mapNotNull { line ->
    val columns = line.split('\t')
    if (columns.size != COLUMNS) return@mapNotNull null
    Food(
        name = columns[0],
        aliases = columns[1].split(ALIAS_SEPARATOR).filter(String::isNotEmpty),
        hundred = NutritionFacts(
            kcal = columns[2].toDoubleOrNull(),
            protein = columns[3].toDoubleOrNull(),
            fat = columns[4].toDoubleOrNull(),
            carbs = columns[5].toDoubleOrNull(),
        ),
        unitGrams = columns[6].toIntOrNull(),
        state = FoodState.entries.firstOrNull { it.name.equals(columns[7], ignoreCase = true) },
    )
}.toList()

private fun searchWords(keywords: String): List<String> =
    keywords.trim().split(whitespace).map(::searchable).filter(String::isNotEmpty)

fun searchFoods(foods: List<Food>, keywords: String): List<Food> {
    val words = searchWords(keywords)
    if (words.isEmpty()) return emptyList()
    val whole = searchable(keywords)
    return foods.mapNotNull { food ->
        val names = food.searchNames
        if (!words.all { word -> names.any { word in it } }) return@mapNotNull null
        val rank = when {
            names.first() == whole -> 0
            whole in names -> 1
            names.first().startsWith(whole) -> 2
            names.any { it.startsWith(whole) } -> 3
            else -> 4
        }
        food to rank
    }.sortedWith(compareBy({ it.second }, { it.first.name.length })).map { it.first }
}
