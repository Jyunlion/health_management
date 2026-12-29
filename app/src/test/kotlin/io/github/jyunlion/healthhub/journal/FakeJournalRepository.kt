package io.github.jyunlion.healthhub.journal

import android.database.sqlite.SQLiteException
import io.github.jyunlion.healthhub.core.journal.Entry
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeJournalRepository : JournalRepository {
    val stored = MutableStateFlow<Map<String, Entry>>(emptyMap())
    var failing = false

    override fun entriesOn(date: LocalDate): Flow<List<Entry>> = stored.map { all ->
        all.values.filter { it.date == date }.sortedByDescending(Entry::occurredAt)
    }

    override fun recentDays(days: Int): Flow<List<Entry>> = stored.map { all ->
        val dates = all.values.map(Entry::date).distinct().sortedDescending().take(days)
        all.values.filter { it.date in dates }.sortedByDescending(Entry::occurredAt)
    }

    override fun countsBetween(dates: ClosedRange<LocalDate>): Flow<List<KindCount>> = stored.map { all ->
        all.values.filter { it.date in dates }.groupingBy { it.date to it.detail.kind }.eachCount()
            .map { (key, count) -> KindCount(key.first, key.second, count) }
    }

    override suspend fun save(entry: Entry) {
        if (failing) throw SQLiteException("disk full")
        stored.update { it + (entry.id to entry) }
    }

    override suspend fun delete(id: String) {
        if (failing) throw SQLiteException("disk full")
        stored.update { it - id }
    }
}
