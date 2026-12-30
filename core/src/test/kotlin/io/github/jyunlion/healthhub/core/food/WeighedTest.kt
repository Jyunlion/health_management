package io.github.jyunlion.healthhub.core.food

import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WeighedTest {
    private val foods = parseFoods(sequenceOf("白飯\t米飯\t183\t3.1\t0.3\t41\t\tcooked\t碗:200\t0"))
    private val rice = foods.single().eaten(160, MealSlot.LUNCH, "白飯（160 克）")

    @Test
    fun `a weight is read from the end of a name`() {
        assertEquals(WeighedName("白飯", 160), weighedName("白飯（160 克）"))
        assertEquals(WeighedName("豆漿(無糖)", 240), weighedName("豆漿(無糖)(240克)"))
        assertEquals("白飯", withoutWeight("白飯（160 克）"))
        assertEquals("便當", withoutWeight(" 便當 "))
        listOf("白飯", "白飯（0 克）", "白飯（9999 克）", "（160 克）", "白飯（160 克）加蛋").forEach { assertNull(weighedName(it), it) }
    }

    @Test
    fun `numbers follow a changed weight`() {
        assertEquals(293, rice.energy?.kcal)
        val more = rice.withGrams(200).followingWeight(rice, rice, foods)
        assertEquals("白飯（200 克）", more.name)
        assertEquals(Energy(366, EnergyBasis.FOOD_TABLE), more.energy)
        assertEquals(Nutrients(protein = 6.2, carbs = 82.0, fat = 0.6), more.nutrients)
        assertEquals(rice, more.withGrams(160).followingWeight(more, rice, foods))
        assertEquals(366, rice.withGrams(200).followingWeight(rice, rice, emptyList()).energy?.kcal)
    }

    @Test
    fun `small weights do not add up rounding when the food is known`() {
        val little = foods.single().eaten(1, MealSlot.LUNCH, "米飯（1 克）")
        assertEquals(366, little.withGrams(200).followingWeight(little, little, foods).energy?.kcal)
    }

    @Test
    fun `other changes keep the numbers`() {
        val typed = rice.copy(energy = Energy(300, EnergyBasis.ESTIMATE))
        assertNull(typed.weighed())
        assertEquals(300, typed.withGrams(200).followingWeight(typed, rice, foods).energy?.kcal)
        val renamed = rice.copy(name = "糙米飯（200 克）")
        assertEquals(renamed, renamed.followingWeight(rice, rice, foods))
        val bare = rice.copy(name = "白飯")
        assertEquals(bare, bare.followingWeight(rice, rice, foods))
        val own = rice.copy(name = "白飯（200 克）", energy = Energy(1, EnergyBasis.FOOD_TABLE))
        assertEquals(own, own.followingWeight(rice, rice, foods))
        val unweighed = EntryDetail.Meal(MealSlot.LUNCH, "便當", rice.energy)
        assertNull(unweighed.weighed())
    }
}
