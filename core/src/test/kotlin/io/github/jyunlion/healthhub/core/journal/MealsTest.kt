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
        val saved = library(entries)
        val found = frequentMeals(entries, saved, MealSlot.LUNCH, 5)
        assertEquals(listOf("便當", "牛肉麵", "豆漿"), found.map(EntryDetail.Meal::name))
        assertEquals(700, found.first().energy?.kcal)
        assertEquals(setOf(MealSlot.LUNCH), found.map(EntryDetail.Meal::slot).toSet())
        assertEquals(1, frequentMeals(entries, saved, MealSlot.LUNCH, 1).size)
    }

    @Test
    fun `meals eaten together at least twice become a set`() {
        fun later(entry: Entry, minutes: Long) =
            entry.copy(id = "${entry.id}-$minutes", occurredAt = entry.occurredAt.plusSeconds(minutes * 60))
        val entries = listOf(
            meal("豆漿", 1, MealSlot.BREAKFAST, 130), later(meal("蛋餅", 1, MealSlot.BREAKFAST, 300), 30),
            meal("豆漿", 2, MealSlot.BREAKFAST, 130), later(meal("蛋餅", 2, MealSlot.BREAKFAST, 300), 10),
            meal("便當", 3), meal("湯", 3),
            meal("便當", 4), later(meal("湯", 4), 5),
            meal("飯", 5), later(meal("茶", 5), 31),
            meal("飯", 6), later(meal("茶", 6), 31),
            meal("麵", 7), meal("茶", 7),
        )
        val saved = library(entries)
        val sets = usualSets(entries, saved, MealSlot.LUNCH, 3)
        assertEquals(listOf(setOf("便當", "湯"), setOf("豆漿", "蛋餅")), sets.map { it.names.toSet() })
        assertEquals(listOf(null, Energy(430, EnergyBasis.ESTIMATE)), sets.map(MealSet::energy))
        assertEquals(listOf(sets[1]), sets.withKeywords("蛋"))
        assertEquals(1, usualSets(entries, saved.filter { it.name != "湯" }, MealSlot.LUNCH, 3).size)
    }

    private fun library(entries: List<Entry>): List<SavedMeal> = buildMap<String, SavedMeal> {
        entries.forEach { entry ->
            val name = (entry.detail as? EntryDetail.Meal)?.name.orEmpty().trim()
            savedMealAfter(get(name), entry)?.let { put(name, it) }
        }
    }.values.toList()

    @Test
    fun `names in another case or width count as one meal`() {
        val entries = listOf(
            meal("Latte", 1), meal("蛋餅", 1), meal("ｌatte", 2), meal("蛋餅", 2),
            meal("便當", 3), meal("便當", 4), meal("便當", 5),
            meal("LATTE", 6), meal("latte", 7),
        )
        val saved = listOf("Latte", "蛋餅", "便當").map { SavedMeal(it, null, Nutrients(), now) }
        assertEquals(listOf("Latte", "便當", "蛋餅"), frequentMeals(entries, saved, MealSlot.LUNCH, 5).map(EntryDetail.Meal::name))
        assertEquals(setOf("Latte", "蛋餅"), usualSets(entries, saved, MealSlot.LUNCH, 3).single().names.toSet())
    }

    @Test
    fun `a meal removed from the library is no longer suggested`() {
        val entries = listOf(meal("便當", 1), meal("牛肉麵", 2))
        val saved = library(entries).filter { it.name != "便當" }
        assertEquals(listOf("牛肉麵"), frequentMeals(entries, saved, MealSlot.LUNCH, 5).map(EntryDetail.Meal::name))
    }

    @Test
    fun `the library keeps the newest known numbers`() {
        val first = savedMealAfter(null, meal("便當", 3, kcal = 700))
        assertEquals(700, savedMealAfter(first, meal("便當", 1))?.energy?.kcal)
        assertEquals(now.minusSeconds(86_400), savedMealAfter(first, meal("便當", 1))?.lastEatenAt)
        assertEquals(650, savedMealAfter(first, meal("便當", 2, kcal = 650))?.energy?.kcal)
        assertEquals(700, savedMealAfter(first, meal("便當", 9, kcal = 999))?.energy?.kcal)
        assertEquals(null, savedMealAfter(null, meal(" ", 1)))
        assertEquals(null, savedMealAfter(null, EntryRules.quickEntry("id", EntryKind.HUNGER, now, zone)))
    }

    @Test
    fun `keywords match any part of a name in any width and case`() {
        val meals = library(listOf(meal("紅燒牛肉麵", 1), meal("牛肉", 5), meal("牛肉飯", 3), meal("Ｌatte 咖啡", 2)))
        fun names(keywords: String) = searchMeals(meals, keywords).map(SavedMeal::name)
        assertEquals(listOf("牛肉", "牛肉飯", "紅燒牛肉麵"), names("牛肉"))
        assertEquals(listOf("紅燒牛肉麵"), names("麵 牛"))
        assertEquals(listOf("Ｌatte 咖啡"), names("LATTE"))
        assertEquals(emptyList<String>(), names("壽司"))
        assertEquals(4, names(" ").size)
        assertEquals("牛肉", meals.named("牛 肉")?.name)
    }

    @Test
    fun `moving a meal to another time moves an untouched slot with it`() {
        val snack = EntryRules.quickEntry("id", EntryKind.MEAL, Instant.parse("2026-03-10T07:15:00Z"), zone)
        val noon = Instant.parse("2026-03-10T04:05:00Z")
        assertEquals(MealSlot.LUNCH, (EntryRules.moved(snack, noon).detail as EntryDetail.Meal).slot)
        val chosen = snack.copy(detail = EntryDetail.Meal(MealSlot.DINNER))
        assertEquals(MealSlot.DINNER, (EntryRules.moved(chosen, noon).detail as EntryDetail.Meal).slot)
    }

    @Test
    fun `a portion scales the numbers and the library keeps one portion`() {
        val whole = EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(333, EnergyBasis.LABEL), Nutrients(protein = 20.5))
        val half = whole.withPortion(0.5)
        assertEquals(167, half.energy?.kcal)
        assertEquals(Nutrients(protein = 10.3), half.nutrients)
        assertEquals(EntryDetail.Meal(MealSlot.LUNCH, portion = 2.0), EntryDetail.Meal(MealSlot.LUNCH).withPortion(2.0))
        val saved = savedMealAfter(null, EntryRules.entryNow("a", whole, now, zone))
        val afterHalf = savedMealAfter(saved, EntryRules.entryNow("b", half, now.plusSeconds(60), zone))
        assertEquals(333, afterHalf?.energy?.kcal)
        assertEquals(20.5, afterHalf?.nutrients?.protein)
        val firstEatenHalf = EntryDetail.Meal(MealSlot.LUNCH, "麵", Energy(300, EnergyBasis.ESTIMATE), portion = 0.5)
        assertEquals(600, savedMealAfter(null, EntryRules.entryNow("c", firstEatenHalf, now, zone))?.energy?.kcal)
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

    @Test
    fun `amounts add up per day and leave days without numbers out`() {
        val labelled = meal("優格", 0).copy(
            detail = EntryDetail.Meal(MealSlot.SNACK, "優格", Energy(120, EnergyBasis.LABEL), Nutrients(protein = 8.0)),
        )
        val entries = listOf(meal("便當", 0, kcal = 700), labelled, meal("茶", 1))
        val today = labelled.date
        assertEquals(MealAmounts(mapOf(today to 820.0), 3, 2, setOf(today), mapOf(today.minusDays(1) to 1)), energyAmounts(entries))
        assertEquals(MealAmounts(mapOf(today to 8.0), 3, 1, emptySet(), mapOf(today to 1, today.minusDays(1) to 1)), proteinAmounts(entries))
    }

    @Test
    fun `a saved meal needs a name of its own`() {
        fun saved(name: String) = SavedMeal(name, null, Nutrients(), now)
        val all = listOf(saved("便當"), saved("Milk tea"))
        fun problems(name: String, original: SavedMeal? = null) = EntryRules.problems(saved(name), original, all)
        assertEquals(setOf(EntryProblem.NAME_MISSING), problems(" "))
        assertEquals(setOf(EntryProblem.NAME_TAKEN), problems("milk TEA"))
        assertEquals(emptySet<EntryProblem>(), problems("便當", all[0]))
        assertEquals(emptySet<EntryProblem>(), problems("Milk Tea", all[1]))
        assertEquals(setOf(EntryProblem.NAME_TAKEN), problems("便當", all[1]))
    }

    @Test
    fun `one serving survives rounding and zero stays zero`() {
        val serving = EntryDetail.Meal(MealSlot.LUNCH, "餅乾", Energy(101, EnergyBasis.LABEL), Nutrients(protein = 0.3), 0.5)
        val entry = EntryRules.entryNow("a", serving.eaten(), now, zone)
        val saved = savedMealAfter(null, entry, serving)
        assertEquals(101 to 0.3, saved?.energy?.kcal to saved?.nutrients?.protein)
        assertEquals(serving, serving.eaten().serving(saved))
        assertEquals(0, EntryDetail.Meal(MealSlot.LUNCH, "茶", Energy(0, EnergyBasis.LABEL), portion = 2.0).eaten().energy?.kcal)
    }

    @Test
    fun `energy far from its nutrients is pointed out only when all are known`() {
        val rice = Nutrients(protein = 5.0, carbs = 38.0, fat = 4.0)
        assertEquals(208, unlikelyEnergy(Energy(2_210, EnergyBasis.LABEL), rice))
        assertEquals(null, unlikelyEnergy(Energy(210, EnergyBasis.LABEL), rice))
        assertEquals(null, unlikelyEnergy(Energy(100, EnergyBasis.LABEL), Nutrients(0.0, 0.0, 0.0)))
        assertEquals(null, unlikelyEnergy(Energy(2_210, EnergyBasis.LABEL), rice.copy(fat = null)))
        assertEquals(null, unlikelyEnergy(null, rice))
    }
}
