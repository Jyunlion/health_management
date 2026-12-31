package io.github.jyunlion.healthhub.core.pattern

import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.MealSlot
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AppetitePatternsTest {
    private val today = LocalDate.of(2026, 3, 20)
    private val zone = ZoneId.of("Asia/Taipei")

    private fun entry(daysAgo: Long, hour: Int, detail: EntryDetail, minute: Int = 0): Entry {
        val at = today.minusDays(daysAgo).atTime(hour, minute).atZone(zone).toInstant()
        return Entry("$daysAgo-$hour-$minute-${detail.kind}", at, zone, detail, "", at, at)
    }

    private fun meal(daysAgo: Long, hour: Int, minute: Int = 0) = entry(daysAgo, hour, EntryDetail.Meal(MealSlot.SNACK, "湯"), minute)

    private fun hunger(daysAgo: Long, hour: Int) = entry(daysAgo, hour, EntryDetail.Hunger())

    private fun craving(daysAgo: Long, hour: Int) = entry(daysAgo, hour, EntryDetail.Craving())

    private fun patterns(entries: List<Entry>, sleep: Map<LocalDate, Duration> = emptyMap(), appetite: Appetite = Appetite.HUNGER) =
        appetitePatterns(entries, sleep, today, appetite)

    @Test
    fun `times of day are counted, most frequent first, and the other kind is left out`() {
        val entries = listOf(hunger(1, 10), hunger(1, 15), hunger(2, 16), hunger(3, 23), craving(1, 15))
        val found = patterns(entries)
        assertEquals(
            listOf(PartCount(DayPart.AFTERNOON, 2), PartCount(DayPart.MORNING, 1), PartCount(DayPart.LATE, 1)),
            found.parts,
        )
        assertEquals(entries.take(4).map(Entry::id).toSet(), found.episodes.map { it.entry.id }.toSet())
        assertEquals(1, patterns(entries, appetite = Appetite.CRAVING).episodes.size)
    }

    @Test
    fun `every hour belongs to one part of the day`() {
        assertEquals((0..23).toList(), DayPart.entries.flatMap { it.from until it.until })
    }

    @Test
    fun `the gap is measured from the last meal and later meals do not count`() {
        val entries = listOf(
            meal(1, 8), meal(1, 13, 1), hunger(1, 15), meal(1, 16),
            meal(2, 12), hunger(2, 14),
            meal(3, 7), hunger(3, 15),
            meal(4, 6), hunger(4, 15),
        )
        val found = patterns(entries)
        assertEquals(MealGap.entries.map { GapCount(it, 1) }, found.gaps)
        assertEquals(listOf(8, 13), found.episodes.first().mealsBefore.map { it.occurredAt.atZone(zone).hour })
    }

    @Test
    fun `sleep of the night before is compared and today is left out`() {
        val entries = listOf(hunger(0, 9), hunger(1, 9), hunger(2, 9), hunger(3, 9)) + (4L..6).map { meal(it, 12) }
        val sleep = (0L..6).associate { today.minusDays(it) to Duration.ofHours(if (it <= 3) 5 else 7) }
        val found = patterns(entries, sleep)
        assertEquals(NightAverage(3, Duration.ofHours(5)), found.nightsWith)
        assertEquals(NightAverage(3, Duration.ofHours(7)), found.nightsWithout)
        assertEquals(Duration.ofHours(5), found.episodes.first().sleepBefore)
        assertNull(patterns(entries, sleep - today.minusDays(4)).nightsWithout)
    }

    @Test
    fun `an entry shortly after midnight belongs to the day before`() {
        val found = patterns(listOf(craving(1, 2)), mapOf(today.minusDays(2) to Duration.ofHours(6)), Appetite.CRAVING)
        assertEquals(Duration.ofHours(6), found.episodes.single().sleepBefore)
        assertEquals(DayPart.NIGHT, found.parts.single().part)
    }
}
