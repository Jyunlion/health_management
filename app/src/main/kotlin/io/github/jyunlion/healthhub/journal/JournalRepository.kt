package io.github.jyunlion.healthhub.journal

import io.github.jyunlion.healthhub.core.journal.Entry
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface JournalRepository {
    fun entriesOn(date: LocalDate): Flow<List<Entry>>

    fun recentDays(days: Int): Flow<List<Entry>>

    suspend fun save(entry: Entry)

    suspend fun delete(id: String)
}
