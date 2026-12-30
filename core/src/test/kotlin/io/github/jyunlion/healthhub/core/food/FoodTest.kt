package io.github.jyunlion.healthhub.core.food

import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FoodTest {
    private val foods = parseFoods(
        sequenceOf(
            "甘藷\t地瓜|番薯\t121\t1.3\t0.2\t27.8\t\t",
            "甘藷葉\t地瓜葉\t28\t3.2\t0.3\t4.4\t\tcooked",
            "雞蛋豆腐\t\t79\t7.1\t4.6\t2.1\t\t",
            "雞蛋\t土雞蛋\t134\t12.5\t8.8\t1.6\t55\traw",
            "broken line",
            "茶\t\t0\t\t\t\t\t",
        ),
    )
    private val eggs = parseFoods(
        sequenceOf(
            "蛋塔\t\t300\t5\t18\t30\t60\t",
            "雞水煮蛋\t水煮雞蛋\t144\t14\t9.2\t1.7\t55\t\t\t2",
            "雞蛋\t\t135\t12.7\t8.9\t1.6\t54\traw\t\t1",
            "雞蛋豆腐\t\t79\t7\t4\t2\t\t\t盒:300",
        ),
    )

    private fun names(keywords: String) = searchFoods(foods, keywords).map(Food::name)

    @Test
    fun `common names find foods and closer names come first`() {
        assertEquals(listOf("甘藷", "甘藷葉"), names("地瓜"))
        assertEquals(listOf("雞蛋", "雞蛋豆腐"), names("雞蛋"))
        assertEquals(listOf("雞蛋豆腐"), names("豆腐 蛋"))
        assertEquals(emptyList<String>(), names(" "))
        assertEquals(emptyList<String>(), names("便當"))
    }

    @Test
    fun `everyday foods come before others that only contain the word`() {
        assertEquals(listOf("雞蛋", "雞水煮蛋", "蛋塔", "雞蛋豆腐"), searchFoods(eggs, "蛋").map(Food::name))
        assertEquals(listOf("雞蛋", "雞水煮蛋", "雞蛋豆腐"), searchFoods(eggs, "雞蛋").map(Food::name))
        assertEquals("蛋塔", searchFoods(eggs, "蛋塔").first().name)
        assertEquals(listOf(null, null, null, Measure("盒", 300)), eggs.map(Food::measure))
    }

    @Test
    fun `a plain way of cooking still finds the food`() {
        assertEquals(listOf("甘藷", "甘藷葉"), names("蒸地瓜"))
        assertEquals(listOf("甘藷", "甘藷葉"), names("水煮的地瓜"))
        assertEquals("地瓜", foods.first().calledBy("烤地瓜"))
        assertEquals(emptyList<String>(), names("炸地瓜"))
        assertEquals(emptyList<String>(), names("煮"))
    }

    @Test
    fun `a food is called by the name that was searched`() {
        val sweetPotato = foods.first()
        assertEquals("地瓜", sweetPotato.calledBy("地瓜"))
        assertEquals("甘藷", sweetPotato.calledBy("甘"))
        assertEquals("甘藷", sweetPotato.calledBy("沒有"))
    }

    @Test
    fun `numbers follow the weight and missing ones stay missing`() {
        val egg = foods.first { it.name == "雞蛋" }
        assertEquals(55, egg.unitGrams)
        assertEquals(listOf(null, FoodState.COOKED, null, FoodState.RAW, null), foods.map(Food::state))
        val eaten = egg.eaten(110, MealSlot.BREAKFAST, "雞蛋（110 克）")
        assertEquals("雞蛋（110 克）", eaten.name)
        assertEquals(Energy(147, EnergyBasis.FOOD_TABLE), eaten.energy)
        assertEquals(Nutrients(protein = 13.8, carbs = 1.8, fat = 9.7), eaten.nutrients)
        val tea = foods.first { it.name == "茶" }
        assertNull(tea.unitGrams)
        assertEquals(0, tea.eaten(300, MealSlot.SNACK).energy?.kcal)
        assertEquals(Nutrients(), tea.eaten(300, MealSlot.SNACK).nutrients)
    }
}
