package io.github.jyunlion.healthhub.core.journal

import java.time.Instant
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MealsTest {
    private val now = Instant.parse("2026-03-10T04:00:00Z")
    private val zone = ZoneId.of("Asia/Taipei")

    private fun meal(name: String, daysAgo: Long, slot: MealSlot = MealSlot.LUNCH, kcal: Int? = null) = Entry(
        id = "$name-$daysAgo",
        occurredAt = now.minusSeconds(daysAgo * 86_400),
        zone = zone,
        detail = EntryDetail.Meal(slot, name, kcal?.let { Energy(it, EnergyBasis.ESTIMATE) }),
        note = "",
        createdAt = now,
        updatedAt = now,
    )

    @Test
    fun `meals of the same slot come first and carry their latest known numbers`() {
        val entries = listOf(
            meal("豆漿", 1, MealSlot.BREAKFAST),
            meal("便當", 1),
            meal(" 便當", 2, kcal = 700),
            meal("便當", 3, kcal = 900),
            meal("牛肉麵", 4),
            meal("", 0),
            EntryRules.quickEntry("other", EntryKind.HUNGER, now, zone),
        )
        val found = frequentMeals(entries, MealSlot.LUNCH, 5)
        assertEquals(listOf("便當", "牛肉麵", "豆漿"), found.map(EntryDetail.Meal::name))
        assertEquals(700, found.first().energy?.kcal)
        assertEquals(setOf(MealSlot.LUNCH), found.map(EntryDetail.Meal::slot).toSet())
        assertEquals(1, frequentMeals(entries, MealSlot.LUNCH, 1).size)
    }

    @Test
    fun `nutrients add up only what is known`() {
        fun withNutrients(nutrients: Nutrients) =
            EntryRules.entryNow("id", EntryDetail.Meal(MealSlot.LUNCH, nutrients = nutrients), now, zone)
        assertEquals(null, dayNutrients(listOf(withNutrients(Nutrients()))))
        assertEquals(
            DayNutrients(Nutrients(protein = 30.5, carbs = 40.0, fat = null), 2),
            dayNutrients(
                listOf(
                    withNutrients(Nutrients(protein = 20.0)),
                    withNutrients(Nutrients(protein = 10.5, carbs = 40.0)),
                    withNutrients(Nutrients()),
                ),
            ),
        )
    }

    @Test
    fun `impossible nutrients are reported`() {
        val entry = EntryRules.entryNow(
            "id",
            EntryDetail.Meal(MealSlot.LUNCH, nutrients = Nutrients(fat = 1_000.5)),
            now,
            zone,
        )
        assertEquals(setOf(EntryProblem.NUTRIENT_OUT_OF_RANGE), EntryRules.problems(entry, now))
    }
}
