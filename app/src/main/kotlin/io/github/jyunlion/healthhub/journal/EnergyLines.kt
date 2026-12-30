package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.DayEnergy
import io.github.jyunlion.healthhub.core.journal.DayNutrients
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.review.PeriodFacts
import io.github.jyunlion.healthhub.core.synced.EnergyBurned
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Sourced
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun EnergyLines(state: TodayState, numbers: HomeNumbers, modifier: Modifier = Modifier) {
    val line = Modifier.padding(vertical = 8.dp)
    val hasMeals = state.entries.any { it.detail is EntryDetail.Meal }
    val hasReference = numbers.reference != null || state.energyGoal != null
    Column(modifier) {
        if (hasMeals || (numbers.comparison && hasReference)) {
            LoggedLine(state.energy, state.nutrients, hasMeals, line)
        }
        if (numbers.comparison) {
            ReferenceLine(numbers.reference, state.energyGoal, state.date, line)
            state.synced?.day?.burned?.let { BurnedLine(it, line, R.string.burned_so_far) }
            state.recent?.let { RecentLine(it, line) }
        }
    }
}

@Composable
private fun LoggedLine(energy: DayEnergy, nutrients: DayNutrients?, hasMeals: Boolean, modifier: Modifier) {
    FactLine(
        label = stringResource(R.string.energy_logged_label),
        value = energy.kcal?.let { energyText(it, energy.includesEstimate) }
            ?: stringResource(if (hasMeals) R.string.energy_unknown else R.string.week_nothing),
        note = listOfNotNull(
            if (energy.kcal != null && energy.mealsWithoutEnergy > 0) {
                stringResource(R.string.energy_missing_more, energy.mealsWithoutEnergy)
            } else {
                null
            },
            nutrients?.let { stringResource(R.string.nutrients_of_meals, it.meals, it.total.text()) },
        ).joinToString("\n").ifEmpty { null },
        modifier = modifier,
    )
}

@Composable
private fun ReferenceLine(own: Int?, goal: Sourced<EnergyGoal>?, today: LocalDate, modifier: Modifier) {
    val kcal = own ?: goal?.value?.kcal ?: return
    val note = if (own != null || goal == null) {
        stringResource(R.string.energy_reference_own)
    } else if (goal.value.date == today) {
        stringResource(R.string.energy_reference_goal, stringResource(goal.source.label))
    } else {
        stringResource(R.string.energy_reference_goal_on, stringResource(goal.source.label), goal.value.date.dateText(today))
    }
    FactLine(stringResource(R.string.energy_reference_label), stringResource(R.string.energy_value, kcal), note, modifier)
}

@Composable
fun BurnedLine(burned: Sourced<EnergyBurned>, modifier: Modifier = Modifier, moment: Int? = null) {
    val parts = listOfNotNull(
        burned.value.active?.let { stringResource(R.string.burned_active, it) },
        burned.value.resting?.let { stringResource(R.string.burned_resting, it) },
    ).joinToString("、").ifEmpty { null }
    val origin = stringResource(R.string.burned_origin, stringResource(burned.source.label))
    FactLine(
        label = stringResource(R.string.burned_label),
        value = stringResource(R.string.energy_value_estimate, burned.value.total),
        note = listOfNotNull(parts, moment?.let { stringResource(it, origin) } ?: origin).joinToString("\n"),
        modifier = modifier,
    )
}

@Composable
private fun RecentLine(recent: PeriodFacts, modifier: Modifier) {
    val logged = recent.energy?.let {
        stringResource(R.string.recent_logged, energyText(it.value.roundToInt(), recent.energyIsEstimate), it.days)
    }
    val burned = recent.burned?.let {
        stringResource(R.string.recent_burned, stringResource(R.string.energy_value_estimate, it.value.roundToInt()), it.days)
    }
    if (logged == null && burned == null) return
    FactLine(
        label = stringResource(R.string.recent_label),
        value = listOfNotNull(logged ?: stringResource(R.string.recent_logged_none), burned).joinToString("\n"),
        note = stringResource(R.string.recent_note),
        modifier = modifier,
    )
}
