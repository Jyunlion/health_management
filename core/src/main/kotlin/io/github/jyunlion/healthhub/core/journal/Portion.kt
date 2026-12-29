package io.github.jyunlion.healthhub.core.journal

import kotlin.math.roundToInt

val PORTIONS = listOf(0.5, 1.0, 1.5, 2.0)

private const val GRAM_STEPS = 10

fun EntryDetail.Meal.withPortion(wanted: Double): EntryDetail.Meal {
    if (wanted == portion) return this
    val factor = wanted / portion
    return copy(
        energy = energy?.let { it.copy(kcal = (it.kcal * factor).roundToInt().coerceAtLeast(1)) },
        nutrients = Nutrients(
            protein = nutrients.protein?.scaled(factor),
            carbs = nutrients.carbs?.scaled(factor),
            fat = nutrients.fat?.scaled(factor),
        ),
        portion = wanted,
    )
}

private fun Double.scaled(factor: Double): Double = (this * factor * GRAM_STEPS).roundToInt() / GRAM_STEPS.toDouble()
