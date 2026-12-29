package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import java.time.LocalDate

@Composable
fun HistoryScreen(
    state: HistoryState?,
    today: LocalDate?,
    onOpen: (Entry) -> Unit,
    onOpenWeight: (Weight) -> Unit,
    onFilter: (EntryKind?) -> Unit,
    onMore: () -> Unit,
    onTrends: () -> Unit,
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
                TextButton(onClick = onTrends) { Text(stringResource(R.string.trend_open)) }
            }
        }
        if (state != null && (state.filter != null || state.days.isNotEmpty())) {
            item { KindFilter(state.filter, onFilter) }
        }
        if (state != null && state.days.isEmpty()) {
            item {
                Text(
                    text = state.filter?.let { stringResource(R.string.history_empty_kind, stringResource(it.label)) }
                        ?: stringResource(R.string.history_empty),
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
            if (synced != null) {
                item(key = "synced-$date") { SyncedDayLines(synced, Modifier.padding(horizontal = 20.dp)) }
            }
            items(weights, key = Weight::id) { ManualWeightLine(it, onOpenWeight) }
            items(entries, key = Entry::id) { EntryLine(it, onOpen) }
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

@Composable
private fun KindFilter(selected: EntryKind?, onFilter: (EntryKind?) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        (listOf(null) + EntryKind.entries).forEach { kind ->
            FilterChip(
                selected = kind == selected,
                onClick = { onFilter(kind) },
                label = { Text(stringResource(kind?.label ?: R.string.history_all)) },
            )
        }
    }
}
