package io.github.jyunlion.healthhub.core.trend

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TrendTest {
    private val today = LocalDate.of(2026, 3, 10)

    @Test
    fun `days without data stay empty and do not lower the average`() {
        val trend = trend(
            TrendMetric.STEPS, TrendPeriod.MONTH, today,
            mapOf(today.minusDays(1) to 6_000.0, today.minusDays(3) to 8_000.0, today.minusDays(30) to 99_999.0),
        )
        assertEquals(30, trend.points.size)
        assertEquals(today..today, trend.points.last().dates)
        assertEquals(listOf(8_000.0, null, 6_000.0, null), trend.points.takeLast(4).map { it.value })
        assertEquals(7_000.0, trend.summary)
        assertEquals(2, trend.daysWithData)
    }

    @Test
    fun `longer periods use whole weeks ending today`() {
        TrendPeriod.entries.drop(1).forEach { period ->
            val trend = trend(TrendMetric.SLEEP, period, today, emptyMap())
            assertEquals(today, trend.points.last().dates.endInclusive)
            assertEquals(period.days / 7, trend.points.size.toLong())
            assertNull(trend.summary)
        }
    }

    @Test
    fun `weeks average measurements and add up counts`() {
        val daily = mapOf(today to 3.0, today.minusDays(6) to 1.0, today.minusDays(7) to 5.0)
        val sleep = trend(TrendMetric.SLEEP, TrendPeriod.QUARTER, today, daily).points.takeLast(2)
        assertEquals(listOf(5.0, 2.0), sleep.map { it.value })
        assertEquals(listOf(1, 2), sleep.map { it.daysWithData })
        val hunger = trend(TrendMetric.HUNGER, TrendPeriod.QUARTER, today, daily)
        assertEquals(listOf(5.0, 4.0), hunger.points.takeLast(2).map { it.value })
        assertEquals(9.0, hunger.summary)
    }

    @Test
    fun `bars start at zero and weight shows a close range`() {
        fun axis(metric: TrendMetric, vararg values: Double) =
            trend(metric, TrendPeriod.MONTH, today, values.withIndex().associate { today.minusDays(it.index.toLong()) to it.value }).axis
        assertEquals(TrendAxis(0.0, 10_000.0), axis(TrendMetric.STEPS, 8_123.0, 2_000.0))
        assertEquals(TrendAxis(0.0, 1.0), axis(TrendMetric.HUNGER, 0.0))
        assertEquals(TrendAxis(0.0, 1.0), axis(TrendMetric.STEPS))
        assertEquals(TrendAxis(59.0, 61.0), axis(TrendMetric.WEIGHT, 60.4, 59.9))
    }

    @Test
    fun `today is shown but does not pull down averages that grow during the day`() {
        val daily = mapOf(today to 100.0, today.minusDays(1) to 2_000.0, today.minusDays(2) to 1_000.0)
        val month = trend(TrendMetric.ENERGY, TrendPeriod.MONTH, today, daily)
        assertEquals(1_500.0, month.summary)
        assertEquals(2, month.daysWithData)
        assertEquals(100.0, month.points.last().value)
        assertEquals(1_500.0, trend(TrendMetric.ENERGY, TrendPeriod.QUARTER, today, daily).points.last().value)
        assertEquals(3_100.0, trend(TrendMetric.MEAL, TrendPeriod.MONTH, today, daily).summary)
        assertNull(trend(TrendMetric.STEPS, TrendPeriod.MONTH, today, mapOf(today to 5.0)).summary)
    }

    @Test
    fun `weight tells the first and last value of the period`() {
        val daily = mapOf(today to 60.0, today.minusDays(3) to 61.0, today.minusDays(40) to 70.0)
        assertEquals(
            TrendChange(today.minusDays(3), 61.0, today, 60.0),
            trend(TrendMetric.WEIGHT, TrendPeriod.MONTH, today, daily).change,
        )
        assertNull(trend(TrendMetric.WEIGHT, TrendPeriod.MONTH, today, mapOf(today to 60.0)).change)
        assertNull(trend(TrendMetric.SLEEP, TrendPeriod.MONTH, today, daily).change)
    }
}
