package io.github.jyunlion.healthhub.core.weight

import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WeightRulesTest {
    private val now = Instant.parse("2026-03-10T04:00:00Z")

    @Test
    fun `accepts both decimal signs and rounds to one decimal`() {
        assertEquals(60.5, WeightRules.parse(" 60.5 "))
        assertEquals(60.5, WeightRules.parse("60,45"))
        assertEquals(20.0, WeightRules.parse("20"))
        assertEquals(400.0, WeightRules.parse("400"))
    }

    @Test
    fun `rejects text and values outside the range`() {
        listOf("", "abc", "6.0.5", "19.9", "400.1", "-60", "1e9").forEach { assertNull(WeightRules.parse(it), it) }
    }

    @Test
    fun `reports every problem at once`() {
        assertEquals(emptySet<WeightProblem>(), WeightRules.problems("60", now.plusSeconds(30), now))
        assertEquals(WeightProblem.entries.toSet(), WeightRules.problems("", now.plusSeconds(3600), now))
    }
}
