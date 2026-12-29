package io.github.jyunlion.healthhub.trend

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.MealAmounts
import io.github.jyunlion.healthhub.core.trend.TrendMetric
import io.github.jyunlion.healthhub.core.trend.TrendPeriod
import io.github.jyunlion.healthhub.core.trend.TrendPoint
import io.github.jyunlion.healthhub.journal.color
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.label
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private const val MINUTES_PER_HOUR = 60
private val shortDate = DateTimeFormatter.ofPattern("M/d")

private val TrendMetric.kind: EntryKind?
    get() = when (this) {
        TrendMetric.MEAL -> EntryKind.MEAL
        TrendMetric.HUNGER -> EntryKind.HUNGER
        TrendMetric.CRAVING -> EntryKind.CRAVING
        TrendMetric.DISCOMFORT -> EntryKind.DISCOMFORT
        else -> null
    }

@get:StringRes
private val TrendMetric.label: Int
    get() = when (this) {
        TrendMetric.SLEEP -> R.string.sleep_label
        TrendMetric.STEPS -> R.string.steps_label
        TrendMetric.WEIGHT -> R.string.weight_label
        TrendMetric.WORKOUT -> R.string.workout_label
        TrendMetric.MEAL -> R.string.kind_meal
        TrendMetric.ENERGY -> R.string.energy_label
        TrendMetric.PROTEIN -> R.string.nutrient_protein
        TrendMetric.HUNGER -> R.string.kind_hunger
        TrendMetric.CRAVING -> R.string.kind_craving
        TrendMetric.DISCOMFORT -> R.string.kind_discomfort
    }

@get:StringRes
private val TrendPeriod.label: Int
    get() = when (this) {
        TrendPeriod.MONTH -> R.string.trend_month
        TrendPeriod.QUARTER -> R.string.trend_quarter
        TrendPeriod.YEAR -> R.string.trend_year
    }

@Composable
private fun TrendMetric.valueText(value: Double): String = when (this) {
    TrendMetric.SLEEP, TrendMetric.WORKOUT -> {
        val minutes = value.roundToInt()
        if (minutes >= MINUTES_PER_HOUR) {
            stringResource(R.string.duration_hours, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
        } else {
            stringResource(R.string.duration_minutes, minutes)
        }
    }
    TrendMetric.STEPS -> stringResource(R.string.steps_value, value.roundToInt())
    TrendMetric.WEIGHT -> stringResource(R.string.weight_value, value)
    TrendMetric.ENERGY -> stringResource(R.string.energy_value, value.roundToInt())
    TrendMetric.PROTEIN -> stringResource(R.string.grams_value, value.roundToInt())
    else -> stringResource(R.string.trend_times, value.roundToInt())
}

@Composable
private fun TrendPoint.dateText(today: LocalDate): String =
    if (dates.start == dates.endInclusive) {
        dates.start.dateText(today)
    } else {
        stringResource(R.string.trend_week, shortDate.format(dates.start), shortDate.format(dates.endInclusive))
    }

@Composable
fun TrendScreen(viewModel: TrendViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val choice by viewModel.choice.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron),
                        contentDescription = stringResource(R.string.action_back),
                        modifier = Modifier.rotate(180f),
                    )
                }
                Text(
                    text = stringResource(R.string.trend_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Chips(TrendMetric.entries, choice.metric, { it.label }, viewModel::choose)
            Chips(TrendPeriod.entries, choice.period, { it.label }, viewModel::choose)
        }
        val shown = state
        if (shown != null && shown.trend.metric == choice.metric && shown.trend.period == choice.period) {
            item { Summary(shown, choice.today) }
            if (shown.trend.daysWithData > 0) {
                items(shown.trend.points.reversed(), key = { it.dates.start.toString() }) { point ->
                    PointLine(shown.trend.metric, point, choice.today)
                }
            }
        }
    }
}

@Composable
private fun <T> Chips(options: List<T>, selected: T, label: (T) -> Int, onSelect: (T) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(stringResource(label(option))) },
            )
        }
    }
}

@Composable
private fun Summary(state: TrendState, today: LocalDate) {
    val trend = state.trend
    val metric = trend.metric
    var selected by remember(trend) { mutableStateOf<Int?>(null) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        val total = trend.summary
        if (total == null) {
            Text(stringResource(R.string.trend_empty), style = MaterialTheme.typography.bodyLarge)
            return@Column
        }
        val value = metric.valueText(total)
        val summaryText = when {
            metric.isTotal -> R.string.trend_total
            state.amounts != null -> R.string.trend_average_day
            else -> R.string.trend_average
        }
        val summary = stringResource(summaryText, value)
        val coverage = listOfNotNull(
            stringResource(
                if (metric.kind == null) R.string.trend_coverage else R.string.trend_coverage_entries,
                trend.period.days.toInt(),
                trend.daysWithData,
            ),
            state.amounts?.let { stringResource(R.string.trend_coverage_meals, it.meals, it.mealsWithAmount) },
            state.amounts?.takeIf(MealAmounts::includesEstimate)?.let { stringResource(R.string.trend_estimated) },
        ).joinToString("。")
        Text(summary, style = MaterialTheme.typography.titleMedium)
        Muted(coverage)
        val point = selected?.let(trend.points::getOrNull)
        Text(
            text = point?.let { "${it.dateText(today)}　${it.valueText(metric)}" }
                ?: stringResource(R.string.trend_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = if (point == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )
        val color: Color = (if (state.amounts == null) metric.kind else EntryKind.MEAL)?.color ?: MaterialTheme.colorScheme.primary
        TrendChart(
            trend = trend,
            color = color,
            low = metric.valueText(trend.axis.low),
            high = metric.valueText(trend.axis.high),
            description = stringResource(R.string.trend_chart, stringResource(metric.label), summary, coverage),
            selected = selected,
            onSelect = { selected = it },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Muted(shortDate.format(trend.points.first().dates.start))
            Muted(shortDate.format(trend.points.last().dates.endInclusive))
        }
        val sources = state.sources.sorted().map { stringResource(it.label) } +
            listOfNotNull(if (state.hasManual) stringResource(R.string.source_manual) else null)
        if (sources.isNotEmpty()) {
            Muted(stringResource(R.string.trend_source, sources.joinToString("、")), Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun TrendPoint.valueText(metric: TrendMetric): String =
    value?.let { metric.valueText(it) } ?: stringResource(R.string.no_data)

@Composable
private fun PointLine(metric: TrendMetric, point: TrendPoint, today: LocalDate) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(point.dateText(today), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            text = point.valueText(metric),
            style = MaterialTheme.typography.bodyLarge,
            color = if (point.value == null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
