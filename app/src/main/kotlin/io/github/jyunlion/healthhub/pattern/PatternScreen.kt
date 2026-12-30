package io.github.jyunlion.healthhub.pattern

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.pattern.DayGroup
import io.github.jyunlion.healthhub.core.pattern.DiscomfortPatterns
import io.github.jyunlion.healthhub.core.pattern.EnergyAverage
import io.github.jyunlion.healthhub.core.pattern.Episode
import io.github.jyunlion.healthhub.core.pattern.MEAL_WINDOW
import io.github.jyunlion.healthhub.core.pattern.MIN_COMPARED_DAYS
import io.github.jyunlion.healthhub.core.pattern.MealPattern
import io.github.jyunlion.healthhub.core.pattern.NightAverage
import io.github.jyunlion.healthhub.core.trend.TrendPeriod
import io.github.jyunlion.healthhub.journal.FactLine
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.energyText
import io.github.jyunlion.healthhub.journal.label
import io.github.jyunlion.healthhub.journal.summary
import io.github.jyunlion.healthhub.journal.text
import io.github.jyunlion.healthhub.journal.timeText
import io.github.jyunlion.healthhub.journal.title
import io.github.jyunlion.healthhub.trend.label
import io.github.jyunlion.healthhub.ui.Muted
import io.github.jyunlion.healthhub.ui.PageTitle
import io.github.jyunlion.healthhub.ui.SectionTitle
import java.time.LocalDate

private val periods = listOf(TrendPeriod.QUARTER, TrendPeriod.YEAR)

@Composable
fun PatternScreen(
    viewModel: PatternViewModel,
    onBack: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)) {
        item { PageTitle(stringResource(R.string.pattern_title), onBack) }
        val (today, period, patterns) = state ?: return@LazyColumn
        item {
            PeriodFilter(period, viewModel::choose)
            if (patterns.symptoms.size > 1) SymptomFilter(patterns, viewModel::choose)
            Intro(period, patterns)
        }
        if (patterns.episodes.isEmpty()) return@LazyColumn
        item { SectionTitle(stringResource(R.string.pattern_meals)) }
        item {
            Muted(
                if (patterns.meals.isEmpty()) {
                    stringResource(R.string.pattern_meals_few, MIN_COMPARED_DAYS)
                } else {
                    stringResource(R.string.pattern_meals_rule)
                },
                Modifier.padding(horizontal = 20.dp),
            )
        }
        items(patterns.meals, key = { "meal-${it.name}" }) { MealComparison(it) }
        item { SleepComparison(patterns) }
        item { EnergyComparison(patterns) }
        item { SectionTitle(stringResource(R.string.pattern_episodes, MEAL_WINDOW.toHours().toInt())) }
        items(patterns.episodes, key = { it.entry.id }) { EpisodeLine(it, today, onOpenDay) }
    }
}

@Composable
private fun PeriodFilter(chosen: TrendPeriod, onChoose: (TrendPeriod) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        periods.forEach { period ->
            FilterChip(
                selected = period == chosen,
                onClick = { onChoose(period) },
                label = { Text(stringResource(period.label)) },
            )
        }
    }
}

@Composable
private fun SymptomFilter(patterns: DiscomfortPatterns, onChoose: (Symptom?) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        (listOf(null) + patterns.symptoms).forEach { symptom ->
            FilterChip(
                selected = symptom == patterns.symptom,
                onClick = { onChoose(symptom) },
                label = { Text(stringResource(symptom?.label ?: R.string.history_all)) },
            )
        }
    }
}

@Composable
private fun Intro(period: TrendPeriod, patterns: DiscomfortPatterns) {
    val span = stringResource(if (period == TrendPeriod.YEAR) R.string.pattern_year else R.string.pattern_quarter)
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (patterns.episodes.isEmpty()) {
            Text(stringResource(R.string.pattern_empty, span), style = MaterialTheme.typography.bodyLarge)
            return@Column
        }
        Text(
            text = stringResource(R.string.pattern_count, span, patterns.episodes.size),
            style = MaterialTheme.typography.titleMedium,
        )
        Muted(stringResource(R.string.pattern_caution))
    }
}

@Composable
private fun MealComparison(meal: MealPattern) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(meal.name, style = MaterialTheme.typography.titleMedium)
        FactLine(stringResource(R.string.pattern_eaten), meal.eaten.text(), meal.eaten.nights?.text())
        FactLine(stringResource(R.string.pattern_not_eaten), meal.notEaten.text(), meal.notEaten.nights?.text())
    }
}

@Composable
private fun DayGroup.text(): String = stringResource(R.string.pattern_days, days, withDiscomfort)

@Composable
private fun NightAverage.text(): String = stringResource(R.string.pattern_nights, asleep.text(), nights)

@Composable
private fun SleepComparison(patterns: DiscomfortPatterns) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.pattern_sleep))
        val with = patterns.nightsWith
        val without = patterns.nightsWithout
        val lines = Modifier.padding(horizontal = 20.dp)
        if (with == null || without == null) {
            Muted(stringResource(R.string.pattern_sleep_few, MIN_COMPARED_DAYS), lines)
        } else {
            FactLine(stringResource(R.string.pattern_with), with.text(), null, lines)
            FactLine(stringResource(R.string.pattern_without), without.text(), null, lines)
        }
    }
}

@Composable
private fun EnergyAverage.text(): String =
    stringResource(R.string.pattern_energy_average, energyText(kcal, isEstimate), days)

@Composable
private fun EnergyComparison(patterns: DiscomfortPatterns) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.pattern_energy))
        val with = patterns.energyWith
        val without = patterns.energyWithout
        val lines = Modifier.padding(horizontal = 20.dp)
        if (with == null || without == null) {
            Muted(stringResource(R.string.pattern_energy_few, MIN_COMPARED_DAYS), lines)
        } else {
            FactLine(stringResource(R.string.pattern_with), with.text(), null, lines)
            FactLine(stringResource(R.string.pattern_without), without.text(), null, lines)
        }
    }
}

@Composable
private fun EpisodeLine(episode: Episode, today: LocalDate, onOpenDay: (LocalDate) -> Unit) {
    val entry = episode.entry
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpenDay(entry.date) }
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "${entry.date.dateText(today)} ${entry.occurredAt.timeText(entry.zone)}",
                style = MaterialTheme.typography.bodyLarge,
            )
            entry.summary().takeIf(String::isNotEmpty)?.let { Muted(it) }
            Muted(
                if (episode.mealsBefore.isEmpty()) {
                    stringResource(R.string.pattern_no_meals)
                } else {
                    stringResource(R.string.pattern_ate, episode.mealsBefore.map { it.withTime() }.joinToString("、"))
                },
            )
            Muted(
                episode.sleepAfter?.let { stringResource(R.string.pattern_slept, it.text()) }
                    ?: stringResource(R.string.pattern_no_sleep),
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun Entry.withTime(): String = "${title()} ${occurredAt.timeText(zone)}"
