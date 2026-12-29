package io.github.jyunlion.healthhub.core.weight

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Weight(
    val id: String,
    val measuredAt: Instant,
    val zone: ZoneId,
    val kilograms: Double,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val date: LocalDate get() = measuredAt.atZone(zone).toLocalDate()
}

enum class WeightProblem { TIME_IN_FUTURE, INVALID_VALUE }

object WeightRules {
    const val MIN_KILOGRAMS = 20
    const val MAX_KILOGRAMS = 400
    private val clockTolerance: Duration = Duration.ofMinutes(1)

    fun parse(text: String): Double? {
        val value = text.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
        val rounded = value.setScale(1, RoundingMode.HALF_UP)
        val range = BigDecimal(MIN_KILOGRAMS)..BigDecimal(MAX_KILOGRAMS)
        return if (rounded in range) rounded.toDouble() else null
    }

    fun problems(text: String, measuredAt: Instant, now: Instant): Set<WeightProblem> = buildSet {
        if (parse(text) == null) add(WeightProblem.INVALID_VALUE)
        if (measuredAt > now + clockTolerance) add(WeightProblem.TIME_IN_FUTURE)
    }
}
