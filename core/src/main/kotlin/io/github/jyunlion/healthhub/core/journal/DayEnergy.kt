package io.github.jyunlion.healthhub.core.journal

data class DayEnergy(
    val kcal: Int?,
    val includesEstimate: Boolean,
    val mealsWithoutEnergy: Int,
)

fun dayEnergy(entries: List<Entry>): DayEnergy {
    val meals = entries.mapNotNull { it.detail as? EntryDetail.Meal }
    val known = meals.mapNotNull { it.energy }
    return DayEnergy(
        kcal = if (known.isEmpty()) null else known.sumOf { it.kcal },
        includesEstimate = known.any { it.basis == EnergyBasis.ESTIMATE },
        mealsWithoutEnergy = meals.size - known.size,
    )
}
