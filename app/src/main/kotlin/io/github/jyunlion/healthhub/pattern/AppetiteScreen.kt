package io.github.jyunlion.healthhub.pattern

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.pattern.Appetite
import io.github.jyunlion.healthhub.core.pattern.AppetitePatterns
import io.github.jyunlion.healthhub.core.pattern.DayPart
import io.github.jyunlion.healthhub.core.pattern.MEAL_WINDOW
import io.github.jyunlion.healthhub.core.pattern.MIN_COMPARED_DAYS
import io.github.jyunlion.healthhub.core.pattern.MealGap
import io.github.jyunlion.healthhub.core.pattern.NightAverage
import io.github.jyunlion.healthhub.core.trend.TrendPeriod
import io.github.jyunlion.healthhub.journal.label
import io.github.jyunlion.healthhub.journal.text
import io.github.jyunlion.healthhub.trend.label
import io.github.jyunlion.healthhub.ui.Fact
import io.github.jyunlion.healthhub.ui.FactLine
import io.github.jyunlion.healthhub.ui.Muted
import io.github.jyunlion.healthhub.ui.PageTitle
import io.github.jyunlion.healthhub.ui.SectionTitle
import io.github.jyunlion.healthhub.ui.Segments
import java.time.LocalDate

private const val COUNT_LABEL = 8.4f

@get:StringRes
private val DayPart.label: Int
    get() = when (this) {
        DayPart.NIGHT -> R.string.part_night
        DayPart.MORNING -> R.string.part_morning
        DayPart.NOON -> R.string.part_noon
        DayPart.AFTERNOON -> R.string.part_afternoon
        DayPart.EVENING -> R.string.part_evening
        DayPart.LATE -> R.string.part_late
    }

@get:StringRes
private val MealGap.label: Int
    get() = when (this) {
        MealGap.SHORT -> R.string.gap_short
        MealGap.MEDIUM -> R.string.gap_medium
        MealGap.LONG -> R.string.gap_long
        MealGap.NONE -> R.string.gap_none
    }

@Composable
fun AppetiteScreen(
    viewModel: PatternViewModel,
    onBack: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.appetites.collectAsStateWithLifecycle()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)) {
        item { PageTitle(stringResource(R.string.appetite_title), onBack) }
        val (today, period, patterns) = state ?: return@LazyColumn
        item {
            Choices(Appetite.entries, patterns.appetite, { it.kind.label }, viewModel::choose)
            Segments(patternPeriods, period, { it.label }, viewModel::choose, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            Intro(period, patterns)
        }
        if (patterns.episodes.isEmpty()) return@LazyColumn
        item {
            Counts(
                title = R.string.appetite_parts,
                counts = patterns.parts.map { (part, times) ->
                    stringResource(R.string.appetite_part, stringResource(part.label), part.from, part.until) to times
                },
            )
        }
        item { Counts(R.string.appetite_gaps, patterns.gaps.map { (gap, times) -> stringResource(gap.label) to times }) }
        item { SleepBefore(patterns) }
        item { SectionTitle(stringResource(R.string.pattern_episodes, MEAL_WINDOW.toHours().toInt())) }
        items(patterns.episodes, key = { it.entry.id }) { episode ->
            val slept = episode.sleepBefore?.let { stringResource(R.string.appetite_slept, it.text()) }
                ?: stringResource(R.string.appetite_no_sleep)
            EpisodeLine(episode.entry, episode.mealsBefore, slept, today, onOpenDay)
        }
    }
}

@Composable
private fun Intro(period: TrendPeriod, patterns: AppetitePatterns) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (patterns.episodes.isEmpty()) {
            Text(
                text = stringResource(R.string.appetite_empty, period.span(), stringResource(patterns.appetite.kind.label)),
                style = MaterialTheme.typography.bodyLarge,
            )
            return@Column
        }
        Text(
            text = stringResource(R.string.pattern_count, period.span(), patterns.episodes.size),
            style = MaterialTheme.typography.titleMedium,
        )
        Muted(stringResource(R.string.appetite_caution))
    }
}

@Composable
private fun Counts(@StringRes title: Int, counts: List<Pair<String, Int>>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(title))
        counts.forEach { (label, times) ->
            FactLine(Fact(label, stringResource(R.string.appetite_times, times)), Modifier.padding(horizontal = 20.dp), COUNT_LABEL)
        }
    }
}

@Composable
private fun NightAverage.beforeText(): String = stringResource(R.string.appetite_nights, asleep.text(), nights)

@Composable
private fun SleepBefore(patterns: AppetitePatterns) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.appetite_sleep))
        val with = patterns.nightsWith
        val without = patterns.nightsWithout
        val lines = Modifier.padding(horizontal = 20.dp)
        if (with == null || without == null) {
            Muted(stringResource(R.string.pattern_sleep_few, MIN_COMPARED_DAYS), lines)
            return@Column
        }
        Muted(stringResource(R.string.appetite_sleep_rule), lines)
        FactLine(Fact(stringResource(patterns.appetite.kind.label), with.beforeText()), lines)
        FactLine(Fact(stringResource(R.string.pattern_without), without.beforeText()), lines)
    }
}
