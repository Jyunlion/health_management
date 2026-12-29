package io.github.jyunlion.healthhub.core.journal

data class DayNutrients(val total: Nutrients, val meals: Int)

fun dayNutrients(entries: List<Entry>): DayNutrients? {
    val known = entries.mapNotNull { (it.detail as? EntryDetail.Meal)?.nutrients }.filterNot(Nutrients::isEmpty)
    if (known.isEmpty()) return null
    return DayNutrients(
        total = Nutrients(
            protein = known.sumOfKnown(Nutrients::protein),
            carbs = known.sumOfKnown(Nutrients::carbs),
            fat = known.sumOfKnown(Nutrients::fat),
        ),
        meals = known.size,
    )
}

private fun List<Nutrients>.sumOfKnown(value: (Nutrients) -> Double?): Double? =
    mapNotNull(value).takeIf { it.isNotEmpty() }?.sum()
