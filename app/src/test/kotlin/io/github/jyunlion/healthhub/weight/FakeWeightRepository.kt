package io.github.jyunlion.healthhub.weight

import android.database.sqlite.SQLiteException
import io.github.jyunlion.healthhub.core.weight.Weight
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

fun weightAt(at: Instant, kilograms: Double, id: String = "weight-$at") =
    Weight(id, at, ZoneId.of("Asia/Taipei"), kilograms, at, at)

class FakeWeightRepository : WeightRepository {
    val stored = MutableStateFlow<Map<String, Weight>>(emptyMap())
    var failing = false

    override fun latest(): Flow<Weight?> = stored.map { all -> all.values.maxByOrNull(Weight::measuredAt) }

    override fun recentDays(days: Int): Flow<List<Weight>> = stored.map { all ->
        val dates = all.values.map(Weight::date).distinct().sortedDescending().take(days)
        all.values.filter { it.date in dates }.sortedByDescending(Weight::measuredAt)
    }

    override fun between(dates: ClosedRange<LocalDate>): Flow<List<Weight>> =
        stored.map { all -> all.values.filter { it.date in dates } }

    override suspend fun save(weight: Weight) {
        if (failing) throw SQLiteException("disk full")
        stored.update { it + (weight.id to weight) }
    }

    override suspend fun delete(id: String) {
        if (failing) throw SQLiteException("disk full")
        stored.update { it - id }
    }
}
