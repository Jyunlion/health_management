package io.github.jyunlion.healthhub.core.journal

import kotlin.math.roundToInt

val PORTIONS = listOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0)

private const val GRAM_STEPS = 10

fun EntryDetail.Meal.withPortion(wanted: Double): EntryDetail.Meal {
    if (wanted == portion) return this
    val factor = wanted / portion
    return copy(
        energy = energy?.let { it.copy(kcal = (it.kcal * factor).roundToInt().coerceAtLeast(minOf(it.kcal, 1))) },
        nutrients = Nutrients(
            protein = nutrients.protein?.scaled(factor),
            carbs = nutrients.carbs?.scaled(factor),
            fat = nutrients.fat?.scaled(factor),
        ),
        portion = wanted,
    )
}

fun EntryDetail.Meal.serving(saved: SavedMeal?): EntryDetail.Meal {
    val known = saved?.toDetail(slot)?.copy(name = name)
    val single = if (known?.withPortion(portion) == this) known else withPortion(1.0)
    return single.copy(portion = portion)
}

fun EntryDetail.Meal.eaten(): EntryDetail.Meal = copy(portion = 1.0).withPortion(portion)

private fun Double.scaled(factor: Double): Double = (this * factor * GRAM_STEPS).roundToInt() / GRAM_STEPS.toDouble()
