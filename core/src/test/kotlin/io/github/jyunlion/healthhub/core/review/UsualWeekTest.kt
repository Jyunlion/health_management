package io.github.jyunlion.healthhub.core.review

import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryRules
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class UsualWeekTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private val week = weekOf(LocalDate.of(2026, 3, 10))

    private fun usual(vararg dates: LocalDate): UsualWeek? {
        val entries = dates.map { EntryRules.entryNow("$it", EntryDetail.Craving(), it.atTime(12, 0).atZone(zone).toInstant(), zone) }
        val facts = periodFacts(usualDates(week), week.endInclusive, entries, emptyList(), emptyList())
        return usualWeek(facts, entries.map { it.date })
    }

    @Test
    fun `usual covers thirteen whole weeks before the shown one`() {
        assertEquals(LocalDate.of(2025, 12, 8)..LocalDate.of(2026, 3, 8), usualDates(week))
    }

    @Test
    fun `weeks without any entry do not lower the usual count`() {
        val mondays = listOf(1L, 2L, 5L, 13L).map(week.start::minusWeeks)
        val found = checkNotNull(usual(*mondays.toTypedArray(), mondays.first().plusDays(1), mondays.first().plusDays(2)))
        assertEquals(4, found.weeks)
        assertEquals(1.5, found.count(EntryKind.CRAVING))
        assertEquals(0.0, found.count(EntryKind.DISCOMFORT))
        assertEquals(1.5, found.loggedDays)
    }

    @Test
    fun `too few recorded weeks are not called usual`() {
        val mondays = listOf(0L, 1L, 2L, 3L, 14L).map(week.start::minusWeeks)
        assertNull(usual(*mondays.toTypedArray()))
    }

    @Test
    fun `differences are rounded and need enough days on both sides`() {
        fun average(value: Double, days: Int = 3) = DayAverage(value, days)
        assertEquals(700, difference(average(7_649.0), average(6_951.0, 80), 100))
        assertEquals(-25, difference(average(401.0), average(427.0), 5))
        assertEquals(0, difference(average(402.0), average(400.0), 5))
        assertNull(difference(average(402.0, 2), average(300.0), 5))
        assertNull(difference(average(402.0), null, 5))
    }
}
