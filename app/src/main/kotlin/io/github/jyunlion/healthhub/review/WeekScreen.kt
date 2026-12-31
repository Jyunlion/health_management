package io.github.jyunlion.healthhub.review

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.review.MIN_USUAL_WEEKS
import io.github.jyunlion.healthhub.core.review.PeriodFacts
import io.github.jyunlion.healthhub.core.review.USUAL_WEEKS
import io.github.jyunlion.healthhub.journal.color
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.icon
import io.github.jyunlion.healthhub.journal.label
import io.github.jyunlion.healthhub.ui.Fact
import io.github.jyunlion.healthhub.ui.FactCards
import io.github.jyunlion.healthhub.ui.FactMark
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
        val sides = Modifier.padding(horizontal = 20.dp)
        item { WeekChoice(shown, viewModel::moveWeek) }
        item { WeekBands(shown, sides.padding(top = 4.dp)) }
        item { SectionTitle(stringResource(R.string.week_entries)) }
        item { FactCards(shown.entryFacts(), sides.padding(top = 6.dp)) }
        item { SectionTitle(stringResource(R.string.week_numbers)) }
        item { FactCards(shown.numberFacts(), sides.padding(top = 6.dp)) }
    }
}

@Composable
private fun WeekState.entryFacts(): List<Fact> {
    val logged = compared(
        label = stringResource(R.string.week_logged_days),
        usual = usual?.let { stringResource(R.string.week_usual_days, it.loggedDays) },
    ) { loggedDaysText() }
    return EntryKind.entries.map { kind ->
        compared(stringResource(kind.label), usual?.countText(kind)) { countText(kind) }
            .copy(mark = FactMark(kind.icon, kind.color))
    } + logged.copy(isWide = true)
}

@Composable
private fun WeekState.numberFacts(): List<Fact> = listOf(
    compared(stringResource(R.string.sleep_label), usual?.facts?.sleepText(), sleepDifference()) { sleepText() }.led(week.sleepHeadline()),
    compared(stringResource(R.string.steps_label), usual?.facts?.stepsText(), stepsDifference()) { stepsText() }.led(week.stepsHeadline()),
    compared(stringResource(R.string.energy_label), usual?.facts?.energyAverageText(), energyDifference()) { energyAverageText() }.led(week.energyHeadline()),
    compared(stringResource(R.string.burned_label), usual?.facts?.burnedText()) { burnedText() }.led(week.burnedHeadline()),
    compared(stringResource(R.string.weight_label), null) { lastWeightText(today) }.led(week.weightHeadline(today)),
).map { it.copy(isWide = true) }

private fun Fact.led(headline: Headline?): Fact =
    if (headline == null) this else copy(value = headline.value, note = listOfNotNull(headline.basis, note).joinToString("\n"))

@Composable
private fun WeekState.compared(
    label: String,
    usual: String?,
    difference: String? = null,
    text: @Composable PeriodFacts.() -> String,
): Fact = Fact(
    label = label,
    value = week.text(),
    note = listOfNotNull(
        stringResource(R.string.week_before, before.text()),
        usual?.let { stringResource(R.string.week_usual, it) },
        difference,
    ).joinToString("\n"),
)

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
internal fun ClosedRange<LocalDate>.text(today: LocalDate): String =
    stringResource(R.string.trend_week, start.dateText(today), endInclusive.dateText(today))
