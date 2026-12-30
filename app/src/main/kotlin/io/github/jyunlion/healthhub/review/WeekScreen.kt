package io.github.jyunlion.healthhub.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.review.MIN_USUAL_WEEKS
import io.github.jyunlion.healthhub.core.review.PeriodFacts
import io.github.jyunlion.healthhub.core.review.USUAL_WEEKS
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.label
import io.github.jyunlion.healthhub.ui.Muted
import io.github.jyunlion.healthhub.ui.PageTitle
import io.github.jyunlion.healthhub.ui.SectionTitle
import java.time.LocalDate

@Composable
fun WeekScreen(viewModel: ReviewViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.week.collectAsStateWithLifecycle()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)) {
        item { PageTitle(stringResource(R.string.week_title), onBack) }
        val shown = state ?: return@LazyColumn
        item { WeekChoice(shown, viewModel::moveWeek) }
        item { SectionTitle(stringResource(R.string.week_entries)) }
        item {
            val usual = shown.usual?.let { stringResource(R.string.week_usual_days, it.loggedDays) }
            Compared(stringResource(R.string.week_logged_days), shown, usual) { loggedDaysText() }
        }
        items(EntryKind.entries.size) { index ->
            val kind = EntryKind.entries[index]
            val usual = shown.usual?.countText(kind)
            Compared(stringResource(kind.label), shown, usual) { countText(kind) }
        }
        item { SectionTitle(stringResource(R.string.week_numbers)) }
        item { Compared(stringResource(R.string.sleep_label), shown, shown.usual?.facts?.sleepText(), shown.sleepDifference()) { sleepText() } }
        item { Compared(stringResource(R.string.steps_label), shown, shown.usual?.facts?.stepsText(), shown.stepsDifference()) { stepsText() } }
        item { Compared(stringResource(R.string.energy_label), shown, shown.usual?.facts?.energyAverageText(), shown.energyDifference()) { energyAverageText() } }
        item { Compared(stringResource(R.string.burned_label), shown, shown.usual?.facts?.burnedText()) { burnedText() } }
        item { Compared(stringResource(R.string.weight_label), shown, null) { lastWeightText(shown.today) } }
    }
}

@Composable
private fun WeekChoice(state: WeekState, onMove: (Long) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(state.week.dates.text(state.today), style = MaterialTheme.typography.titleMedium)
        if (state.isCurrent) Muted(stringResource(R.string.week_unfinished))
        Muted(
            state.usual?.let { stringResource(R.string.week_usual_rule, USUAL_WEEKS, it.weeks) }
                ?: stringResource(R.string.week_usual_few, MIN_USUAL_WEEKS),
        )
    }
    Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = { onMove(-1) }) { Text(stringResource(R.string.week_earlier)) }
        TextButton(onClick = { onMove(1) }, enabled = !state.isCurrent) { Text(stringResource(R.string.week_later)) }
    }
}

@Composable
private fun Compared(
    label: String,
    state: WeekState,
    usual: String?,
    difference: String? = null,
    text: @Composable PeriodFacts.() -> String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(LABEL_SHARE),
        )
        Column(Modifier.weight(1f)) {
            Text(state.week.text(), style = MaterialTheme.typography.bodyLarge)
            Muted(stringResource(R.string.week_before, state.before.text()))
            if (usual != null) Muted(stringResource(R.string.week_usual, usual))
            if (difference != null) Muted(difference)
        }
    }
}

@Composable
internal fun ClosedRange<LocalDate>.text(today: LocalDate): String =
    stringResource(R.string.trend_week, start.dateText(today), endInclusive.dateText(today))

private const val LABEL_SHARE = 0.4f
