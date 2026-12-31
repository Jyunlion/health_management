package io.github.jyunlion.healthhub.core.weight

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WeekWeightTest {
    private val today = LocalDate.of(2026, 3, 10)

    private fun weights(vararg daysAgo: Pair<Long, Double>) =
        daysAgo.map { (days, kilograms) -> DailyWeight(today.minusDays(days), kilograms, null) }

    @Test
    fun `the last seven days include today and are compared with the seven before`() {
        val week = weekWeight(today, weights(0L to 60.0, 3L to 60.4, 6L to 60.5, 7L to 61.0, 10L to 61.0, 13L to 61.3, 14L to 90.0))
        assertEquals(WeekWeight(60.3, 3, 61.1), week)
        assertEquals(-0.8, week?.change)
    }

    @Test
    fun `too few days on either side are not compared`() {
        assertEquals(WeekWeight(60.2, 2, null), weekWeight(today, weights(0L to 60.0, 1L to 60.4, 7L to 61.0, 8L to 61.0, 9L to 61.0)))
        val shortBefore = weekWeight(today, weights(0L to 60.0, 1L to 60.0, 2L to 60.0, 7L to 61.0, 8L to 61.0))
        assertNull(shortBefore?.before)
        assertNull(shortBefore?.change)
    }

    @Test
    fun `one measurement or none is not an average`() {
        assertNull(weekWeight(today, weights(0L to 60.0, 8L to 61.0)))
        assertNull(weekWeight(today, emptyList()))
    }
}
