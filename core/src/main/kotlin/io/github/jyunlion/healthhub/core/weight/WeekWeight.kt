package io.github.jyunlion.healthhub.core.weight

import java.time.LocalDate
import kotlin.math.roundToInt

private const val WEEK = 7L
private const val MIN_AVERAGED_DAYS = 2
private const val MIN_COMPARED_DAYS = 3
private const val TENTHS = 10

data class WeekWeight(val kilograms: Double, val days: Int, val before: Double?) {
    val change: Double? get() = before?.let { ((kilograms - it) * TENTHS).roundToInt() / TENTHS.toDouble() }
}

fun weightDates(today: LocalDate): ClosedRange<LocalDate> = today.minusDays(WEEK * 2 - 1)..today

fun weekWeight(today: LocalDate, weights: List<DailyWeight>): WeekWeight? {
    val (recent, earlier) = weights
        .filter { it.date in weightDates(today) }
        .partition { it.date > today.minusDays(WEEK) }
    if (recent.size < MIN_AVERAGED_DAYS) return null
    val isComparable = recent.size >= MIN_COMPARED_DAYS && earlier.size >= MIN_COMPARED_DAYS
    return WeekWeight(average(recent), recent.size, if (isComparable) average(earlier) else null)
}

private fun average(weights: List<DailyWeight>): Double =
    (weights.map(DailyWeight::kilograms).average() * TENTHS).roundToInt() / TENTHS.toDouble()
