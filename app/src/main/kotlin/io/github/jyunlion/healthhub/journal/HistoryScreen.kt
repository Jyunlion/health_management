package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Entry
import java.time.LocalDate

@Composable
fun HistoryScreen(
    state: HistoryState?,
    today: LocalDate?,
    onOpen: (Entry) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 24.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.tab_history),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .semantics { heading() },
            )
            if (state?.days?.any { it.synced != null } == true) {
                Text(
                    text = stringResource(R.string.history_source),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
                )
            }
        }
        if (state != null && state.days.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
        state?.days?.forEach { (date, entries, synced) ->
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
