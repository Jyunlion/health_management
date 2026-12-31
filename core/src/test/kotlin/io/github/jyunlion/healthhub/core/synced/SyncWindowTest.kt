package io.github.jyunlion.healthhub.core.synced

import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SyncWindowTest {
    private val today = LocalDate.of(2026, 3, 10)

    @Test
    fun `first sync covers ninety days including today`() {
        assertEquals(LocalDate.of(2025, 12, 11)..today, SyncWindow.dates(null, today))
    }

    @Test
    fun `later syncs re-read the last week and any gap`() {
        assertEquals(LocalDate.of(2026, 3, 2)..today, SyncWindow.dates(LocalDate.of(2026, 3, 9), today))
        assertEquals(LocalDate.of(2026, 1, 1)..today, SyncWindow.dates(LocalDate.of(2026, 1, 8), today))
    }

    @Test
    fun `a sync date ahead of today does not produce an empty range`() {
        assertEquals(LocalDate.of(2026, 3, 3)..today, SyncWindow.dates(LocalDate.of(2026, 3, 11), today))
    }

    @Test
    fun `chunks cover every day once`() {
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 1)..LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 1)..LocalDate.of(2026, 2, 2),
            ),
            SyncWindow.chunks(LocalDate.of(2026, 1, 1)..LocalDate.of(2026, 2, 2), 31),
        )
        assertEquals(listOf(today..today), SyncWindow.chunks(today..today, 31))
    }

    @Test
    fun `data is stale after an hour or when never synced`() {
        val now = Instant.parse("2026-03-10T04:00:00Z")
        assertEquals(true, SyncWindow.isStale(null, now))
        assertEquals(false, SyncWindow.isStale(now.minusSeconds(3599), now))
        assertEquals(true, SyncWindow.isStale(now.minusSeconds(3600), now))
    }
}
