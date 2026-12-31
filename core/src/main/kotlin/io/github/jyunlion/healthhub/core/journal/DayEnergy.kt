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

fun dayEnergyAfter(entries: List<Entry>, added: List<Energy?>, replacing: String? = null): DayEnergy? {
    if (added.all { it == null }) return null
    val kept = entries.filterNot { it.id == replacing }.mapNotNull { it.detail as? EntryDetail.Meal }
    return totalEnergy(kept.map(EntryDetail.Meal::energy) + added)
}
