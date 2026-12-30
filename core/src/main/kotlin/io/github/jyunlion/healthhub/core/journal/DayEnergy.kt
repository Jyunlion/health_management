package io.github.jyunlion.healthhub.core.journal

data class DayEnergy(
    val kcal: Int?,
    val includesEstimate: Boolean,
    val mealsWithoutEnergy: Int,
)

fun dayEnergy(entries: List<Entry>): DayEnergy =
    totalEnergy(entries.mapNotNull { it.detail as? EntryDetail.Meal }.map(EntryDetail.Meal::energy))

fun totalEnergy(meals: List<Energy?>): DayEnergy {
    val known = meals.filterNotNull()
    return DayEnergy(
        kcal = if (known.isEmpty()) null else known.sumOf { it.kcal },
        includesEstimate = known.any(Energy::isEstimate),
        mealsWithoutEnergy = meals.size - known.size,
    )
}
