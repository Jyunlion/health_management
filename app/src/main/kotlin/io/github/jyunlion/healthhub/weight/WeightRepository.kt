package io.github.jyunlion.healthhub.weight

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import io.github.jyunlion.healthhub.core.weight.Weight
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface WeightRepository {
    fun latest(): Flow<Weight?>

    fun recentDays(days: Int): Flow<List<Weight>>

    fun between(dates: ClosedRange<LocalDate>): Flow<List<Weight>>

    suspend fun save(weight: Weight)

    suspend fun delete(id: String)
}

@Entity(tableName = "weights", indices = [Index("local_date", "measured_at")])
data class WeightRow(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "measured_at") val measuredAt: Long,
    @ColumnInfo(name = "zone_id") val zoneId: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    val kilograms: Double,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Dao
interface WeightDao {
    @Query("SELECT * FROM weights ORDER BY measured_at DESC, created_at DESC LIMIT 1")
    fun latest(): Flow<WeightRow?>

    @Query(
        "SELECT * FROM weights WHERE local_date IN " +
            "(SELECT DISTINCT local_date FROM weights ORDER BY local_date DESC LIMIT :days) " +
            "ORDER BY local_date DESC, measured_at DESC, created_at DESC",
    )
    fun recentDays(days: Int): Flow<List<WeightRow>>

    @Query("SELECT * FROM weights WHERE local_date BETWEEN :from AND :to")
    fun between(from: String, to: String): Flow<List<WeightRow>>

    @Upsert
    suspend fun upsert(row: WeightRow)

    @Query("DELETE FROM weights WHERE id = :id")
    suspend fun delete(id: String)
}

class RoomWeightRepository(private val dao: WeightDao) : WeightRepository {
    override fun latest(): Flow<Weight?> = dao.latest().map { it?.toWeight() }

    override fun recentDays(days: Int): Flow<List<Weight>> =
        dao.recentDays(days).map { rows -> rows.map { it.toWeight() } }

    override fun between(dates: ClosedRange<LocalDate>): Flow<List<Weight>> =
        dao.between(dates.start.toString(), dates.endInclusive.toString()).map { rows -> rows.map { it.toWeight() } }

    override suspend fun save(weight: Weight) = dao.upsert(weight.toRow())

    override suspend fun delete(id: String) = dao.delete(id)

    private fun Weight.toRow() = WeightRow(
        id, measuredAt.toEpochMilli(), zone.id, date.toString(), kilograms,
        createdAt.toEpochMilli(), updatedAt.toEpochMilli(),
    )

    private fun WeightRow.toWeight() = Weight(
        id, Instant.ofEpochMilli(measuredAt), ZoneId.of(zoneId), kilograms,
        Instant.ofEpochMilli(createdAt), Instant.ofEpochMilli(updatedAt),
    )
}
