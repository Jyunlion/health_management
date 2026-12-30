package io.github.jyunlion.healthhub.core.trend

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

enum class TrendMetric(val isTotal: Boolean, val growsAllDay: Boolean = false) {
    SLEEP(false),
    STEPS(false, growsAllDay = true),
    WEIGHT(false),
    WORKOUT(true),
    MEAL(true),
    ENERGY(false, growsAllDay = true),
    PROTEIN(false, growsAllDay = true),
    HUNGER(true),
    CRAVING(true),
    DISCOMFORT(true),
}

enum class TrendPeriod(val days: Long, val daysPerPoint: Long) {
    MONTH(30, 1),
    QUARTER(91, 7),
    YEAR(364, 7),
}

data class TrendPoint(
    val dates: ClosedRange<LocalDate>,
    val value: Double?,
    val daysWithData: Int,
    val days: List<TrendPoint> = emptyList(),
)

data class TrendChange(val from: LocalDate, val first: Double, val to: LocalDate, val last: Double)

data class TrendAxis(val low: Double, val high: Double)

data class Trend(
    val metric: TrendMetric,
    val period: TrendPeriod,
    val points: List<TrendPoint>,
    val summary: Double?,
    val daysWithData: Int,
    val change: TrendChange?,
) {
    val axis: TrendAxis get() = trendAxis(metric, points.mapNotNull(TrendPoint::value))
}

fun trendDates(period: TrendPeriod, today: LocalDate): ClosedRange<LocalDate> =
    today.minusDays(period.days - 1)..today

fun trend(metric: TrendMetric, period: TrendPeriod, today: LocalDate, daily: Map<LocalDate, Double>): Trend {
    val dates = trendDates(period, today)
    val whole = if (metric.growsAllDay) daily - today else daily
    val points = generateSequence(dates.start) { it.plusDays(period.daysPerPoint) }
        .takeWhile { it <= dates.endInclusive }
        .map { start ->
            val end = start.plusDays(period.daysPerPoint - 1)
            val values = whole.filterKeys { it in start..end }.values.ifEmpty { listOfNotNull(daily[start].takeIf { start == end }) }
            TrendPoint(start..end, combine(metric, values), values.size, if (start == end) emptyList() else dayPoints(start..end, daily))
        }
        .toList()
    val all = whole.filterKeys { it in dates }
    return Trend(metric, period, points, combine(metric, all.values), all.size, change(metric, all))
}

private fun dayPoints(dates: ClosedRange<LocalDate>, daily: Map<LocalDate, Double>): List<TrendPoint> =
    generateSequence(dates.start) { it.plusDays(1) }
        .takeWhile { it <= dates.endInclusive }
        .map { TrendPoint(it..it, daily[it], if (it in daily) 1 else 0) }
        .toList()

private fun change(metric: TrendMetric, daily: Map<LocalDate, Double>): TrendChange? {
    if (metric != TrendMetric.WEIGHT || daily.size < 2) return null
    val from = daily.keys.min()
    val to = daily.keys.max()
    return TrendChange(from, daily.getValue(from), to, daily.getValue(to))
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
