package io.github.jyunlion.healthhub.journal

import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

data class KindCount(val date: LocalDate, val kind: EntryKind, val count: Int)

interface JournalRepository {
    fun entriesOn(date: LocalDate): Flow<List<Entry>>

    fun recentDays(days: Int): Flow<List<Entry>>

    fun recentDaysOf(kind: EntryKind, days: Int): Flow<List<Entry>>

    fun namedMealsSince(from: LocalDate): Flow<List<Entry>>

    fun entriesBetween(dates: ClosedRange<LocalDate>): Flow<List<Entry>>

    fun countsBetween(dates: ClosedRange<LocalDate>): Flow<List<KindCount>>

    fun savedMeals(): Flow<List<SavedMeal>>

    suspend fun mealWithBarcode(barcode: String): SavedMeal?

    suspend fun keepMeal(meal: SavedMeal)

    suspend fun replaceMeal(name: String?, meal: SavedMeal)

    suspend fun forgetMeal(name: String)

    suspend fun save(entry: Entry)

    suspend fun saveProduct(entry: Entry, barcode: String)

    suspend fun saveAll(entries: List<Entry>)

    suspend fun delete(id: String)

    suspend fun deleteAll(ids: List<String>)
}
