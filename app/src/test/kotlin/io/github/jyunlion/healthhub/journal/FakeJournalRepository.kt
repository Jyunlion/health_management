package io.github.jyunlion.healthhub.journal

import android.database.sqlite.SQLiteException
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.savedMealAfter
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeJournalRepository : JournalRepository {
    val stored = MutableStateFlow<Map<String, Entry>>(emptyMap())
    val meals = MutableStateFlow<Map<String, SavedMeal>>(emptyMap())
    var failing = false

    override fun entriesOn(date: LocalDate): Flow<List<Entry>> = stored.map { all ->
        all.values.filter { it.date == date }.sortedByDescending(Entry::occurredAt)
    }

    override fun recentDays(days: Int): Flow<List<Entry>> = stored.map { recent(it.values, days) }

    override fun recentDaysOf(kind: EntryKind, days: Int): Flow<List<Entry>> = stored.map { all ->
        recent(all.values.filter { it.detail.kind == kind }, days)
    }

    private fun recent(entries: Collection<Entry>, days: Int): List<Entry> {
        val dates = entries.map(Entry::date).distinct().sortedDescending().take(days)
        return entries.filter { it.date in dates }.sortedByDescending(Entry::occurredAt)
    }

    override fun namedMealsSince(from: LocalDate): Flow<List<Entry>> = stored.map { all ->
        all.values.filter { it.date >= from && (it.detail as? EntryDetail.Meal)?.name.orEmpty().isNotBlank() }
    }

    override fun entriesBetween(dates: ClosedRange<LocalDate>): Flow<List<Entry>> = stored.map { all ->
        all.values.filter { it.date in dates }
    }

    override fun countsBetween(dates: ClosedRange<LocalDate>): Flow<List<KindCount>> = stored.map { all ->
        all.values.filter { it.date in dates }.groupingBy { it.date to it.detail.kind }.eachCount()
            .map { (key, count) -> KindCount(key.first, key.second, count) }
    }

    override fun savedMeals(): Flow<List<SavedMeal>> = meals.map { all ->
        all.values.sortedByDescending(SavedMeal::lastEatenAt)
    }

    override suspend fun mealWithBarcode(barcode: String): SavedMeal? = meals.value.values.find { it.barcode == barcode }

    override suspend fun saveProduct(entry: Entry, barcode: String, serving: EntryDetail.Meal?) {
        save(entry, serving)
        val name = (entry.detail as EntryDetail.Meal).name.trim()
        meals.update { all ->
            all.mapValues { (key, meal) ->
                if (key == name) meal.copy(barcode = barcode) else if (meal.barcode == barcode) meal.copy(barcode = null) else meal
            }
        }
    }

    override suspend fun keepMeal(meal: SavedMeal) = meals.update { it + (meal.name to meal) }

    override suspend fun replaceMeal(name: String?, meal: SavedMeal) {
        if (failing) throw SQLiteException("disk full")
        meals.update { it - name.orEmpty() + (meal.name to meal) }
    }

    override suspend fun forgetMeal(name: String) = meals.update { it - name }

    override suspend fun save(entry: Entry, serving: EntryDetail.Meal?) {
        if (failing) throw SQLiteException("disk full")
        stored.update { it + (entry.id to entry) }
        val name = (entry.detail as? EntryDetail.Meal)?.name.orEmpty().trim()
        savedMealAfter(meals.value[name], entry, serving)?.let { keepMeal(it) }
    }

    override suspend fun delete(id: String) {
        if (failing) throw SQLiteException("disk full")
        stored.update { it - id }
    }

    override suspend fun saveAll(entries: List<Entry>) = entries.forEach { save(it) }

    override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
}
