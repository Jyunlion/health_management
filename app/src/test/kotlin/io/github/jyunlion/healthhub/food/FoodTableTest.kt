package io.github.jyunlion.healthhub.food

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.food.searchFoods
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FoodTableTest {
    @Test
    fun `the built in table is complete and finds everyday names`() = runTest {
        val foods = BuiltInFoodTable(ApplicationProvider.getApplicationContext()).read()
        assertEquals(2213, foods.size)
        assertEquals(foods.size, foods.map { it.name }.toSet().size)
        assertTrue(foods.all { food -> food.hundred.kcal?.let { it in 0.0..900.0 } == true })
        listOf("白飯", "地瓜", "雞蛋", "香蕉", "吐司", "無糖 豆漿", "雞胸").forEach { name ->
            assertTrue(name, searchFoods(foods, name).isNotEmpty())
        }
        assertEquals("白皮甘藷", searchFoods(foods, "地瓜").first().name)
        assertEquals("豆漿(無糖)", searchFoods(foods, "無糖豆漿").first().name)
        assertEquals(listOf("雞蛋", "雞水煮蛋"), searchFoods(foods, "蛋").map { it.name }.take(2))
        assertEquals(listOf("雞蛋", "雞水煮蛋"), searchFoods(foods, "雞蛋").map { it.name }.take(2))
        assertEquals("白皮甘藷", searchFoods(foods, "煮地瓜").first().name)
        assertEquals(150, searchFoods(foods, "白飯").first().measure?.grams)
        assertEquals(183, searchFoods(foods, "白飯").first().hundred.kcal?.toInt())
    }
}
