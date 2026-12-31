package io.github.jyunlion.healthhub.journal

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.named
import io.github.jyunlion.healthhub.core.journal.savedMealAfter
import io.github.jyunlion.healthhub.weight.WeightDao
import io.github.jyunlion.healthhub.weight.WeightRow
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class KindCountRow(
    @ColumnInfo(name = "local_date") val localDate: String,
    val kind: String,
    val count: Int,
)

@Dao
interface EntryDao {
    @Query("SELECT * FROM entries WHERE local_date = :date ORDER BY occurred_at DESC, created_at DESC")
    fun onDate(date: String): Flow<List<EntryRow>>

    @Query(
        "SELECT * FROM entries WHERE local_date IN " +
            "(SELECT DISTINCT local_date FROM entries ORDER BY local_date DESC LIMIT :days) " +
            "ORDER BY local_date DESC, occurred_at DESC, created_at DESC",
    )
    fun recentDays(days: Int): Flow<List<EntryRow>>

    @Query(
        "SELECT * FROM entries WHERE kind = :kind AND local_date IN " +
            "(SELECT DISTINCT local_date FROM entries WHERE kind = :kind ORDER BY local_date DESC LIMIT :days) " +
            "ORDER BY local_date DESC, occurred_at DESC, created_at DESC",
    )
    fun recentDaysOf(kind: String, days: Int): Flow<List<EntryRow>>

    @Query("SELECT * FROM entries WHERE kind = 'MEAL' AND meal_name != '' AND local_date >= :from")
    fun namedMealsSince(from: String): Flow<List<EntryRow>>

    @Query("SELECT * FROM entries WHERE local_date BETWEEN :from AND :to")
    fun entriesBetween(from: String, to: String): Flow<List<EntryRow>>

    @Query(
        "SELECT local_date, kind, COUNT(*) AS count FROM entries WHERE local_date BETWEEN :from AND :to " +
            "GROUP BY local_date, kind",
    )
    fun countsBetween(from: String, to: String): Flow<List<KindCountRow>>

    @Upsert
    suspend fun upsert(row: EntryRow)

    @Query("SELECT * FROM meals ORDER BY last_eaten_at DESC")
    fun meals(): Flow<List<MealRow>>

    @Query("SELECT * FROM meals ORDER BY last_eaten_at DESC")
    suspend fun mealList(): List<MealRow>

    @Upsert
    suspend fun upsertMeal(row: MealRow)

    @Query("DELETE FROM meals WHERE name = :name")
    suspend fun deleteMeal(name: String)

    @Transaction
    suspend fun replaceMeal(name: String?, meal: MealRow) {
        if (name != null) deleteMeal(name)
        upsertMeal(meal)
    }

    @Transaction
    suspend fun save(entry: Entry, serving: EntryDetail.Meal? = null): MealsBefore {
        upsert(entry.toRow())
        val name = (entry.detail as? EntryDetail.Meal)?.name?.trim().orEmpty()
        if (name.isEmpty()) return emptyMap()
        val known = mealList().map(MealRow::toSavedMeal).named(name)
        val meal = savedMealAfter(known, entry, serving) ?: return emptyMap()
        upsertMeal(meal.toRow())
        return mapOf(meal.name to known)
    }

    @Query("SELECT * FROM meals WHERE barcode = :barcode ORDER BY last_eaten_at DESC LIMIT 1")
    suspend fun mealWithBarcode(barcode: String): MealRow?

    @Query("UPDATE meals SET barcode = CASE WHEN name = :name THEN :barcode END WHERE name = :name OR barcode = :barcode")
    suspend fun linkBarcode(name: String, barcode: String)

    @Transaction
    suspend fun saveProduct(entry: Entry, barcode: String, serving: EntryDetail.Meal?): MealsBefore {
        val linked = mealWithBarcode(barcode)?.toSavedMeal()
        val before = save(entry, serving)
        linkBarcode(before.keys.single(), barcode)
        return listOfNotNull(linked).associateBy(SavedMeal::name) + before
    }

    @Transaction
    suspend fun saveAll(entries: List<Entry>): MealsBefore =
        entries.fold(emptyMap()) { before, entry -> save(entry) + before }

    @Transaction
    suspend fun undoSave(ids: List<String>, meals: MealsBefore) {
        deleteAll(ids)
        meals.forEach { (name, meal) -> if (meal == null) deleteMeal(name) else upsertMeal(meal.toRow()) }
    }

    @Query("DELETE FROM entries WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(
    entities = [EntryRow::class, WeightRow::class, MealRow::class],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = FillMeals::class),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao

    abstract fun weights(): WeightDao
}

class FillMeals : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT OR REPLACE INTO meals " +
                "(name, energy_kcal, energy_basis, protein_g, carbs_g, fat_g, last_eaten_at) " +
                "SELECT TRIM(meal_name), energy_kcal, energy_basis, protein_g, carbs_g, fat_g, " +
                "(SELECT MAX(same.occurred_at) FROM entries same WHERE TRIM(same.meal_name) = TRIM(entries.meal_name)) " +
                "FROM entries WHERE kind = 'MEAL' AND TRIM(meal_name) != '' " +
                "ORDER BY COALESCE(energy_kcal, protein_g, carbs_g, fat_g) IS NOT NULL, occurred_at",
        )
    }
}

class RoomJournalRepository(private val dao: EntryDao) : JournalRepository {
    override fun entriesOn(date: LocalDate): Flow<List<Entry>> =
        dao.onDate(date.toString()).map { rows -> rows.map(EntryRow::toEntry) }

    override fun recentDays(days: Int): Flow<List<Entry>> =
        dao.recentDays(days).map { rows -> rows.map(EntryRow::toEntry) }

    override fun recentDaysOf(kind: EntryKind, days: Int): Flow<List<Entry>> =
        dao.recentDaysOf(kind.name, days).map { rows -> rows.map(EntryRow::toEntry) }

    override fun namedMealsSince(from: LocalDate): Flow<List<Entry>> =
        dao.namedMealsSince(from.toString()).map { rows -> rows.map(EntryRow::toEntry) }

    override fun entriesBetween(dates: ClosedRange<LocalDate>): Flow<List<Entry>> =
        dao.entriesBetween(dates.start.toString(), dates.endInclusive.toString())
            .map { rows -> rows.map(EntryRow::toEntry) }

    override fun countsBetween(dates: ClosedRange<LocalDate>): Flow<List<KindCount>> =
        dao.countsBetween(dates.start.toString(), dates.endInclusive.toString()).map { rows ->
            rows.map { KindCount(LocalDate.parse(it.localDate), EntryKind.valueOf(it.kind), it.count) }
        }

    override fun savedMeals(): Flow<List<SavedMeal>> = dao.meals().map { rows -> rows.map(MealRow::toSavedMeal) }

    override suspend fun mealWithBarcode(barcode: String): SavedMeal? = dao.mealWithBarcode(barcode)?.toSavedMeal()

    override suspend fun keepMeal(meal: SavedMeal) = dao.upsertMeal(meal.toRow())

    override suspend fun replaceMeal(name: String?, meal: SavedMeal) = dao.replaceMeal(name, meal.toRow())

    override suspend fun forgetMeal(name: String) = dao.deleteMeal(name)

    override suspend fun save(entry: Entry, serving: EntryDetail.Meal?) = dao.save(entry, serving)

    override suspend fun saveProduct(entry: Entry, barcode: String, serving: EntryDetail.Meal?) =
        dao.saveProduct(entry, barcode, serving)

    override suspend fun saveAll(entries: List<Entry>) = dao.saveAll(entries)

    override suspend fun delete(id: String) = dao.delete(id)

    override suspend fun undoSave(ids: List<String>, meals: MealsBefore) = dao.undoSave(ids, meals)
}
