package io.github.jyunlion.healthhub.review

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.review.PeriodFacts
import io.github.jyunlion.healthhub.core.trend.TrendPeriod
import io.github.jyunlion.healthhub.core.weight.DailyWeight
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.label
import io.github.jyunlion.healthhub.journal.summary
import io.github.jyunlion.healthhub.journal.timeText
import io.github.jyunlion.healthhub.ui.Muted
import io.github.jyunlion.healthhub.ui.PageTitle
import java.time.LocalDate

private enum class Topic(@get:StringRes val label: Int) {
    DISCOMFORT(R.string.kind_discomfort),
    WEIGHT(R.string.weight_label),
    SLEEP(R.string.sleep_label),
    ENERGY(R.string.energy_label),
}

@Composable
fun SummaryScreen(viewModel: ReviewViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.summary.collectAsStateWithLifecycle()
    var topics by rememberSaveable { mutableStateOf(Topic.entries.toList()) }
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 16.dp, bottom = 24.dp),
    ) {
        PageTitle(stringResource(R.string.summary_title), onBack)
        val shown = state ?: return@Column
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Muted(stringResource(R.string.summary_intro))
            PeriodChoice(shown.period, viewModel::choose)
            TopicChoice(topics) { topic -> topics = if (topic in topics) topics - topic else topics + topic }
            if (topics.isEmpty()) {
                Muted(stringResource(R.string.summary_no_topic))
                return@Column
            }
            val text = shown.facts.text(shown.today, topics)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer { Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
            }
            Muted(stringResource(R.string.summary_caution))
            Button(onClick = { share(context, text) }) { Text(stringResource(R.string.summary_share)) }
        }
    }
}

@Composable
private fun PeriodChoice(chosen: TrendPeriod, onChoose: (TrendPeriod) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(TrendPeriod.MONTH to R.string.trend_month, TrendPeriod.QUARTER to R.string.trend_quarter).forEach { (period, label) ->
            FilterChip(period == chosen, { onChoose(period) }, { Text(stringResource(label)) })
        }
    }
}

@Composable
private fun TopicChoice(chosen: List<Topic>, onToggle: (Topic) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Topic.entries.forEach { topic ->
            FilterChip(topic in chosen, { onToggle(topic) }, { Text(stringResource(topic.label)) })
        }
    }
}

@Composable
private fun PeriodFacts.text(today: LocalDate, topics: List<Topic>): String {
    val parts = Topic.entries.filter { it in topics }.map { topic ->
        when (topic) {
            Topic.DISCOMFORT -> discomfortText(today)
            Topic.WEIGHT -> stringResource(R.string.summary_weight, weightText(today))
            Topic.SLEEP -> stringResource(R.string.summary_sleep, sleepText())
            Topic.ENERGY -> stringResource(R.string.summary_energy, energyAverageText())
        }
    }
    return (listOf(stringResource(R.string.summary_header, dates.text(today))) + parts).joinToString("\n\n")
}

@Composable
private fun PeriodFacts.discomfortText(today: LocalDate): String {
    val total = stringResource(R.string.summary_discomfort, countText(EntryKind.DISCOMFORT))
    val symptomLines = symptoms.entries
        .sortedWith(compareByDescending<Map.Entry<*, Int>> { it.value })
        .map { stringResource(R.string.summary_symptom, stringResource(it.key.label), it.value) }
    val each = discomforts.map { stringResource(R.string.summary_line, it.lineText(today)) }
    val details = discomforts.map { it.detail as EntryDetail.Discomfort }
    val unnamed = details.count { it.symptoms.isEmpty() }
    val notes = listOfNotNull(
        if (unnamed > 0) stringResource(R.string.summary_no_symptom, unnamed) else null,
        if (details.any { it.level != null }) stringResource(R.string.summary_levels) else null,
    )
    return (listOf(total) + symptomLines + notes + each).joinToString("\n")
}

@Composable
private fun Entry.lineText(today: LocalDate): String {
    val details = summary().ifEmpty { stringResource(R.string.summary_no_detail) }
    return "${date.dateText(today)} ${occurredAt.timeText(zone)} $details"
}

@Composable
private fun PeriodFacts.weightText(today: LocalDate): String {
    val first = firstWeight ?: return stringResource(R.string.no_data)
    val last = lastWeight?.takeIf { it.date != first.date } ?: return first.text(today)
    return stringResource(R.string.summary_change, first.text(today), last.text(today))
}

@Composable
private fun DailyWeight.text(today: LocalDate): String = stringResource(
    R.string.summary_measured,
    date.dateText(today),
    stringResource(R.string.weight_value, kilograms),
    stringResource(source?.label ?: R.string.source_manual),
)

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}
