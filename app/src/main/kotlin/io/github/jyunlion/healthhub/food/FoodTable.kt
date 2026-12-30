package io.github.jyunlion.healthhub.food

import android.content.Context
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.food.Food
import io.github.jyunlion.healthhub.core.food.parseFoods
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun interface FoodTable {
    suspend fun read(): List<Food>
}

class BuiltInFoodTable(private val context: Context) : FoodTable {
    private var foods: List<Food>? = null

    override suspend fun read(): List<Food> = foods ?: withContext(Dispatchers.IO) {
        context.resources.openRawResource(R.raw.foods).bufferedReader().useLines(::parseFoods)
    }.also { foods = it }
}
