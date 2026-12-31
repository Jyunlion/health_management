package io.github.jyunlion.healthhub.core.synced

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

object SyncWindow {
    const val FIRST_SYNC_DAYS = 90L
    const val OVERLAP_DAYS = 7L
    val STALE_AFTER: Duration = Duration.ofHours(1)

    fun dates(syncedThrough: LocalDate?, today: LocalDate): ClosedRange<LocalDate> {
        val start = if (syncedThrough == null) {
            today.minusDays(FIRST_SYNC_DAYS - 1)
        } else {
            minOf(syncedThrough, today).minusDays(OVERLAP_DAYS)
        }
        return start..today
    }

    fun chunks(dates: ClosedRange<LocalDate>, maxDays: Long): List<ClosedRange<LocalDate>> =
        generateSequence(dates.start) { it.plusDays(maxDays) }
            .takeWhile { it <= dates.endInclusive }
            .map { it..minOf(it.plusDays(maxDays - 1), dates.endInclusive) }
            .toList()

    fun isStale(lastSuccess: Instant?, now: Instant): Boolean =
        lastSuccess == null || Duration.between(lastSuccess, now).abs() >= STALE_AFTER
}
