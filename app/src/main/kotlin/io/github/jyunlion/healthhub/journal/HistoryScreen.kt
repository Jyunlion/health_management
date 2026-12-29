package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.weight.Weight
import io.github.jyunlion.healthhub.ui.PageTitle
import java.time.LocalDate
import kotlinx.coroutines.flow.drop

@Composable
fun HistoryScreen(
    state: HistoryState?,
    today: LocalDate?,
    onOpen: (Entry) -> Unit,
    onOpenWeight: (Weight) -> Unit,
    onFilter: (HistoryFilter?) -> Unit,
    onSearch: (MealSearch) -> Unit,
    onMore: () -> Unit,
    onTrends: () -> Unit,
    onPatterns: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 24.dp),
    ) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.tab_history),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Row {
                    TextButton(onClick = onPatterns) { Text(stringResource(R.string.pattern_title)) }
                    TextButton(onClick = onTrends) { Text(stringResource(R.string.trend_title)) }
                }
            }
        }
        if (state != null && (state.filter != null || state.days.isNotEmpty())) {
            item(key = "filter") { KindFilter(state.filter, onFilter) }
        }
        if (state?.filter == HistoryFilter.Kind(EntryKind.MEAL)) {
            item(key = "search") { MealSearchFields(state.search, onSearch) }
        }
        if (state != null && state.days.isEmpty()) {
            item {
                Text(
                    text = when {
                        state.search.withoutEnergy -> stringResource(R.string.history_none_without_energy)
                        state.search.keywords.isNotEmpty() ->
                            stringResource(R.string.history_no_match, state.search.keywords)
                        else -> state.filter?.let { stringResource(R.string.history_empty_kind, it.text()) }
                            ?: stringResource(R.string.history_empty)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
        state?.days?.forEach { (date, entries, weights, synced) ->
            item(key = date.toString()) {
                Text(
                    text = date.dateText(today ?: date),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 4.dp)
                        .semantics { heading() },
                )
            }
            historyDay(HistoryDay(date, entries, weights, synced), state.filter == HistoryFilter.Weight, onOpen, onOpenWeight)
        }
        if (state?.hasMore == true) {
            item {
                TextButton(onClick = onMore, modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp)) {
                    Text(stringResource(R.string.history_more))
                }
            }
        }
    }
}

private fun LazyListScope.historyDay(
    day: HistoryDay,
    onlyWeight: Boolean,
    onOpen: (Entry) -> Unit,
    onOpenWeight: (Weight) -> Unit,
) {
    if (day.synced != null) {
        item(key = "synced-${day.date}") {
            val lines = Modifier.padding(horizontal = 20.dp)
            if (onlyWeight) SyncedWeightLine(day.synced, lines) else SyncedDayLines(day.synced, lines)
        }
    }
    items(day.weights, key = Weight::id) { ManualWeightLine(it, onOpenWeight) }
    items(day.entries, key = Entry::id) { EntryLine(it, onOpen) }
}

@Composable
fun DayScreen(
    date: LocalDate,
    day: HistoryDay?,
    today: LocalDate?,
    onOpen: (Entry) -> Unit,
    onOpenWeight: (Weight) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)) {
        item { PageTitle(date.dateText(today ?: date), onBack) }
        if (day == null || day.date != date) return@LazyColumn
        if (day.entries.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.day_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
        historyDay(day, false, onOpen, onOpenWeight)
    }
}

@Composable
private fun MealSearchFields(search: MealSearch, onSearch: (MealSearch) -> Unit) {
    val typed = rememberTextFieldState(search.keywords)
    val current by rememberUpdatedState(search)
    val change by rememberUpdatedState(onSearch)
    LaunchedEffect(typed) {
        snapshotFlow { typed.text.toString() }.drop(1).collect { change(current.copy(keywords = it)) }
    }
    Column(Modifier.padding(horizontal = 20.dp)) {
        OutlinedTextField(
            state = typed,
            label = { Text(stringResource(R.string.history_search)) },
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.fillMaxWidth(),
        )
        FilterChip(
            selected = search.withoutEnergy,
            onClick = { onSearch(MealSearch(typed.text.toString(), !search.withoutEnergy)) },
            label = { Text(stringResource(R.string.history_without_energy)) },
        )
    }
}

@Composable
private fun KindFilter(selected: HistoryFilter?, onFilter: (HistoryFilter?) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        (listOf(null) + EntryKind.entries.map(HistoryFilter::Kind) + HistoryFilter.Weight).forEach { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onFilter(filter) },
                label = { Text(filter?.text() ?: stringResource(R.string.history_all)) },
            )
        }
    }
}

@Composable
private fun HistoryFilter.text(): String = when (this) {
    is HistoryFilter.Kind -> stringResource(kind.label)
    HistoryFilter.Weight -> stringResource(R.string.weight_label)
}
