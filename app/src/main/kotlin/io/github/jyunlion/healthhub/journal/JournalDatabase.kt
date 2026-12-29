package io.github.jyunlion.healthhub.journal

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryKind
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

    @Query(
        "SELECT local_date, kind, COUNT(*) AS count FROM entries WHERE local_date BETWEEN :from AND :to " +
            "GROUP BY local_date, kind",
    )
    fun countsBetween(from: String, to: String): Flow<List<KindCountRow>>

    @Upsert
    suspend fun upsert(row: EntryRow)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(
    entities = [EntryRow::class, WeightRow::class],
    version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao

    abstract fun weights(): WeightDao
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

    override fun countsBetween(dates: ClosedRange<LocalDate>): Flow<List<KindCount>> =
        dao.countsBetween(dates.start.toString(), dates.endInclusive.toString()).map { rows ->
            rows.map { KindCount(LocalDate.parse(it.localDate), EntryKind.valueOf(it.kind), it.count) }
        }

    override suspend fun save(entry: Entry) = dao.upsert(entry.toRow())

    override suspend fun delete(id: String) = dao.delete(id)
}
