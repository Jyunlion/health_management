package io.github.jyunlion.healthhub.core.journal

import java.time.LocalDate

data class MealAmounts(
    val daily: Map<LocalDate, Double>,
    val meals: Int,
    val mealsWithAmount: Int,
    val includesEstimate: Boolean,
    val missing: Map<LocalDate, Int>,
)

fun energyAmounts(entries: List<Entry>): MealAmounts = mealAmounts(entries) { it.energy?.kcal?.toDouble() }

fun proteinAmounts(entries: List<Entry>): MealAmounts = mealAmounts(entries) { it.nutrients.protein }

private fun mealAmounts(entries: List<Entry>, amount: (EntryDetail.Meal) -> Double?): MealAmounts {
    val meals = entries.mapNotNull { entry -> (entry.detail as? EntryDetail.Meal)?.let { entry.date to it } }
    val known = meals.mapNotNull { (date, meal) -> amount(meal)?.let { KnownAmount(date, it, meal.isEstimate) } }
    return MealAmounts(
        daily = known.groupBy(KnownAmount::date).mapValues { (_, day) -> day.sumOf(KnownAmount::amount) },
        meals = meals.size,
        mealsWithAmount = known.size,
        includesEstimate = known.any(KnownAmount::isEstimate),
        missing = meals.filter { (_, meal) -> amount(meal) == null }.groupingBy { it.first }.eachCount(),
    )
}

private val EntryDetail.Meal.isEstimate: Boolean get() = energy?.isEstimate == true

private data class KnownAmount(val date: LocalDate, val amount: Double, val isEstimate: Boolean)
