package io.github.jyunlion.healthhub.core.trend

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

enum class TrendMetric(val isTotal: Boolean) {
    SLEEP(false),
    STEPS(false),
    WEIGHT(false),
    WORKOUT(true),
    MEAL(true),
    ENERGY(false),
    PROTEIN(false),
    HUNGER(true),
    CRAVING(true),
    DISCOMFORT(true),
}

enum class TrendPeriod(val days: Long, val daysPerPoint: Long) {
    MONTH(30, 1),
    QUARTER(91, 7),
    YEAR(364, 7),
}

data class TrendPoint(val dates: ClosedRange<LocalDate>, val value: Double?, val daysWithData: Int)

data class TrendAxis(val low: Double, val high: Double)

data class Trend(
    val metric: TrendMetric,
    val period: TrendPeriod,
    val points: List<TrendPoint>,
    val summary: Double?,
    val daysWithData: Int,
) {
    val axis: TrendAxis get() = trendAxis(metric, points.mapNotNull(TrendPoint::value))
}

fun trendDates(period: TrendPeriod, today: LocalDate): ClosedRange<LocalDate> =
    today.minusDays(period.days - 1)..today

fun trend(metric: TrendMetric, period: TrendPeriod, today: LocalDate, daily: Map<LocalDate, Double>): Trend {
    val dates = trendDates(period, today)
    val points = generateSequence(dates.start) { it.plusDays(period.daysPerPoint) }
        .takeWhile { it <= dates.endInclusive }
        .map { start ->
            val end = start.plusDays(period.daysPerPoint - 1)
            val values = daily.filterKeys { it in start..end }.values
            TrendPoint(start..end, combine(metric, values), values.size)
        }
        .toList()
    val all = daily.filterKeys { it in dates }.values
    return Trend(metric, period, points, combine(metric, all), all.size)
}

private fun combine(metric: TrendMetric, values: Collection<Double>): Double? = when {
    values.isEmpty() -> null
    metric.isTotal -> values.sum()
    else -> values.average()
}

private fun trendAxis(metric: TrendMetric, values: List<Double>): TrendAxis {
    if (metric == TrendMetric.WEIGHT) {
        val low = floor((values.minOrNull() ?: 0.0) - WEIGHT_MARGIN)
        return TrendAxis(low, ceil((values.maxOrNull() ?: 1.0) + WEIGHT_MARGIN))
    }
    return TrendAxis(0.0, roundUp(values.maxOrNull() ?: 0.0))
}

private fun roundUp(value: Double): Double {
    if (value <= 1) return 1.0
    val magnitude = 10.0.pow(floor(log10(value)))
    return niceSteps.map { it * magnitude }.first { it >= value }
}

private const val WEIGHT_MARGIN = 0.5
private val niceSteps = listOf(1.0, 1.5, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0)
