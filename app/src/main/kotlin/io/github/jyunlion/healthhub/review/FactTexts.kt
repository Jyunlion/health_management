package io.github.jyunlion.healthhub.review

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.review.DayAverage
import io.github.jyunlion.healthhub.core.review.PeriodFacts
import io.github.jyunlion.healthhub.core.review.UsualWeek
import io.github.jyunlion.healthhub.core.review.difference
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.energyText
import io.github.jyunlion.healthhub.journal.text
import java.time.Duration
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
internal fun PeriodFacts.loggedDaysText(): String =
    if (loggedDays == 0) stringResource(R.string.week_nothing) else stringResource(R.string.week_days, loggedDays)

@Composable
internal fun PeriodFacts.countText(kind: EntryKind): String =
    counts[kind]?.let { stringResource(R.string.trend_times, it) } ?: stringResource(R.string.week_nothing)

@Composable
internal fun UsualWeek.countText(kind: EntryKind): String =
    count(kind).takeIf { it > 0 }?.let { stringResource(R.string.week_usual_times, it) } ?: stringResource(R.string.week_nothing)

internal data class Headline(val value: String, val basis: String? = null)

@Composable
private fun sleepValue(minutes: Double): String = Duration.ofMinutes(minutes.roundToLong()).text()

@Composable
private fun stepsValue(steps: Double): String = stringResource(R.string.steps_value, steps.roundToInt())

@Composable
private fun burnedValue(kcal: Double): String = stringResource(R.string.energy_value_estimate, kcal.roundToInt())

@Composable
internal fun PeriodFacts.sleepText(): String = sleepMinutes.averageText { sleepValue(it) }

@Composable
internal fun PeriodFacts.stepsText(): String = steps.averageText { stepsValue(it) }

@Composable
internal fun PeriodFacts.burnedText(): String = burned.averageText { burnedValue(it) }

@Composable
internal fun PeriodFacts.sleepHeadline(): Headline? = sleepMinutes.headline { sleepValue(it) }

@Composable
internal fun PeriodFacts.stepsHeadline(): Headline? = steps.headline { stepsValue(it) }

@Composable
internal fun PeriodFacts.burnedHeadline(): Headline? = burned.headline { burnedValue(it) }

@Composable
internal fun PeriodFacts.energyHeadline(): Headline? = energy?.let {
    val basis = stringResource(R.string.week_basis_energy, it.days)
    Headline(
        value = energyText(it.value.roundToInt(), energyIsEstimate),
        basis = if (mealsWithoutEnergy == 0) {
            basis
        } else {
            stringResource(R.string.week_with_missing, basis, stringResource(R.string.trend_missing, mealsWithoutEnergy))
        },
    )
}

@Composable
internal fun PeriodFacts.weightHeadline(today: LocalDate): Headline? = lastWeight?.let {
    Headline(stringResource(R.string.weight_value, it.kilograms), it.date.dateText(today))
}

@Composable
private fun DayAverage?.headline(value: @Composable (Double) -> String): Headline? =
    this?.let { Headline(value(it.value), stringResource(R.string.week_basis, it.days)) }

@Composable
internal fun PeriodFacts.energyAverageText(): String {
    val average = energy?.let {
        stringResource(R.string.week_energy, energyText(it.value.roundToInt(), energyIsEstimate), it.days)
    } ?: stringResource(if (mealsWithoutEnergy == 0) R.string.no_data else R.string.week_energy_incomplete)
    return if (mealsWithoutEnergy == 0) {
        average
    } else {
        stringResource(R.string.week_with_missing, average, stringResource(R.string.trend_missing, mealsWithoutEnergy))
    }
}

@Composable
internal fun PeriodFacts.lastWeightText(today: LocalDate): String = lastWeight?.let {
    stringResource(R.string.week_weight, stringResource(R.string.weight_value, it.kilograms), it.date.dateText(today))
} ?: stringResource(R.string.no_data)

@Composable
private fun DayAverage?.averageText(value: @Composable (Double) -> String): String =
    if (this == null) stringResource(R.string.no_data) else stringResource(R.string.week_average, value(this.value), days)

@Composable
internal fun WeekState.sleepDifference(): String? =
    differenceText(week.sleepMinutes, usual?.facts?.sleepMinutes, SLEEP_STEP) { Duration.ofMinutes(it.toLong()).text() }

@Composable
internal fun WeekState.stepsDifference(): String? =
    differenceText(week.steps, usual?.facts?.steps, STEPS_STEP) { stringResource(R.string.steps_value, it) }

@Composable
internal fun WeekState.energyDifference(): String? =
    differenceText(week.energy, usual?.facts?.energy, ENERGY_STEP) { stringResource(R.string.energy_value, it) }

@Composable
private fun differenceText(week: DayAverage?, usual: DayAverage?, step: Int, value: @Composable (Int) -> String): String? {
    val difference = difference(week, usual, step) ?: return null
    return when {
        difference == 0 -> stringResource(R.string.week_same)
        difference > 0 -> stringResource(R.string.week_more, value(difference))
        else -> stringResource(R.string.week_less, value(-difference))
    }
}

private const val SLEEP_STEP = 5
private const val STEPS_STEP = 100
private const val ENERGY_STEP = 10
