package io.github.jyunlion.healthhub.trend

import androidx.annotation.StringRes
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.MealAmounts
import io.github.jyunlion.healthhub.core.trend.TrendChange
import io.github.jyunlion.healthhub.core.trend.TrendMetric
import io.github.jyunlion.healthhub.core.trend.TrendPeriod
import io.github.jyunlion.healthhub.core.trend.TrendPoint
import io.github.jyunlion.healthhub.journal.color
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.energyText
import io.github.jyunlion.healthhub.journal.label
import io.github.jyunlion.healthhub.ui.Muted
import io.github.jyunlion.healthhub.ui.PageTitle
import io.github.jyunlion.healthhub.ui.Segments
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private const val MINUTES_PER_HOUR = 60
private const val TENTHS = 10
private const val TURN_DOWN = 90f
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
internal val TrendPeriod.label: Int
    get() = when (this) {
        TrendPeriod.MONTH -> R.string.trend_month
        TrendPeriod.QUARTER -> R.string.trend_quarter
        TrendPeriod.YEAR -> R.string.trend_year
    }

@Composable
private fun TrendMetric.valueText(value: Double, isEstimate: Boolean = false): String = when (this) {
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
    TrendMetric.ENERGY -> energyText(value.roundToInt(), isEstimate)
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
fun TrendScreen(
    viewModel: TrendViewModel,
    onBack: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val choice by viewModel.choice.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()

    var openWeek by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)) {
        item {
            PageTitle(stringResource(R.string.trend_title), onBack)
            Chips(TrendMetric.entries, choice.metric, { it.label }, viewModel::choose)
            Segments(TrendPeriod.entries, choice.period, { it.label }, viewModel::choose, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        val shown = state
        if (shown != null && shown.trend.metric == choice.metric && shown.trend.period == choice.period) {
            item { Summary(shown, choice.today) }
            if (shown.trend.points.any { it.value != null }) {
                items(shown.trend.points.reversed(), key = { it.dates.start.toString() }) { point ->
                    val key = point.dates.toString()
                    if (point.days.isEmpty()) {
                        PointLine(shown, point, choice.today) { onOpenDay(point.dates.start) }
                    } else {
                        WeekLines(shown, point, choice.today, key == openWeek, { openWeek = key.takeIf { it != openWeek } }, onOpenDay)
                    }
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
        if (total == null && trend.points.any { it.value != null }) {
            Text(stringResource(R.string.trend_only_today), style = MaterialTheme.typography.bodyLarge)
            return@Column
        }
        if (total == null) {
            Text(stringResource(R.string.trend_empty), style = MaterialTheme.typography.bodyLarge)
            return@Column
        }
        val isEstimate = state.finished?.includesEstimate == true
        val complete = state.complete?.takeIf { it.summary != null && it.daysWithData < trend.daysWithData }
        val value = metric.valueText(complete?.summary ?: total, isEstimate)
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
            state.finished?.takeIf { it.meals > 0 }?.let {
                stringResource(R.string.trend_coverage_meals, it.meals, it.mealsWithAmount)
            },
            state.amounts?.takeIf(MealAmounts::includesEstimate)?.let { stringResource(R.string.trend_estimated) },
        ).joinToString("。")
        Text(summary, style = MaterialTheme.typography.titleMedium)
        Muted(coverage)
        if (complete != null) {
            Muted(stringResource(R.string.trend_complete_days, complete.daysWithData, metric.valueText(total, isEstimate)))
        }
        trend.change?.let { Muted(it.text(today), Modifier.padding(top = 8.dp)) }
        val point = selected?.let(trend.points::getOrNull)
        Text(
            text = point?.let {
                listOfNotNull("${it.dateText(today)}　${it.valueText(state)}", it.note(state, today)).joinToString("\n")
            }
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
private fun TrendPoint.valueText(state: TrendState): String =
    value?.let { state.trend.metric.valueText(it, state.amounts?.estimated.orEmpty().any(dates::contains)) } ?: stringResource(R.string.no_data)

@Composable
private fun TrendPoint.note(state: TrendState, today: LocalDate): String? {
    val metric = state.trend.metric
    val missing = state.amounts?.missing.orEmpty().filterKeys { it in dates }.values.sum()
    return listOfNotNull(
        when {
            dates.start != dates.endInclusive && !metric.isTotal && daysWithData > 0 ->
                stringResource(R.string.trend_week_average, daysWithData)
            dates.start == today && metric.growsAllDay && value != null -> stringResource(R.string.trend_today)
            else -> null
        },
        if (missing > 0) stringResource(R.string.trend_missing, missing) else null,
    ).joinToString("、").ifEmpty { null }
}

@Composable
private fun TrendChange.text(today: LocalDate): String {
    val tenths = (last * TENTHS).roundToInt() - (first * TENTHS).roundToInt()
    val difference = if (tenths == 0) {
        stringResource(R.string.weight_unchanged)
    } else {
        stringResource(R.string.weight_change, tenths / TENTHS.toDouble())
    }
    return stringResource(
        R.string.trend_change,
        from.dateText(today),
        stringResource(R.string.weight_value, first),
        to.dateText(today),
        stringResource(R.string.weight_value, last),
        difference,
    )
}

@Composable
private fun WeekLines(
    state: TrendState,
    week: TrendPoint,
    today: LocalDate,
    isOpen: Boolean,
    onToggle: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    Column {
        PointLine(state, week, today, isOpen = isOpen, onClick = onToggle)
        if (isOpen) {
            week.days.reversed().forEach { day ->
                PointLine(state, day, today, Modifier.padding(start = 16.dp)) { onOpenDay(day.dates.start) }
            }
        }
    }
}

@Composable
private fun PointLine(
    state: TrendState,
    point: TrendPoint,
    today: LocalDate,
    modifier: Modifier = Modifier,
    isOpen: Boolean? = null,
    onClick: () -> Unit,
) {
    val note = point.note(state, today)
    val clickLabel = isOpen?.let { stringResource(if (it) R.string.trend_week_close else R.string.trend_week_open) }
    val turn = when (isOpen) {
        null -> 0f
        false -> TURN_DOWN
        true -> -TURN_DOWN
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = clickLabel, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(point.dateText(today), style = MaterialTheme.typography.bodyLarge)
            if (note != null) Muted(note)
        }
        Text(
            text = point.valueText(state),
            style = MaterialTheme.typography.bodyLarge,
            color = if (point.value == null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp).rotate(turn),
        )
    }
}
