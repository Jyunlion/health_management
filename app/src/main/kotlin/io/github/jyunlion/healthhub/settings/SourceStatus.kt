package io.github.jyunlion.healthhub.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.momentText
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.DatasetStatus
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.datasets
import io.github.jyunlion.healthhub.ui.FOUR_CHARACTERS
import io.github.jyunlion.healthhub.ui.Fact
import io.github.jyunlion.healthhub.ui.FactLine
import java.time.LocalDate

@get:StringRes
val Dataset.label: Int
    get() = when (this) {
        Dataset.SLEEP -> R.string.sleep_label
        Dataset.ACTIVITY -> R.string.steps_label
        Dataset.WORKOUT -> R.string.workout_label
        Dataset.WEIGHT -> R.string.weight_label
        Dataset.ENERGY_GOAL -> R.string.energy_goal_label
    }

@Composable
fun SectionTitle(@StringRes text: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyLarge,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
fun Secondary(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun ErrorText(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
fun SourceStatus(
    source: Source,
    statuses: Map<Dataset, DatasetStatus>,
    syncing: Boolean,
    storageFailed: Boolean,
    errorLabel: (SyncError) -> Int,
) {
    val today = LocalDate.now()
    val updatedAt = statuses.values.mapNotNull(DatasetStatus::lastSuccessAt).maxOrNull()
    Secondary(
        when {
            updatedAt != null -> stringResource(R.string.garmin_updated, updatedAt.momentText(today))
            syncing -> stringResource(R.string.garmin_syncing)
            else -> stringResource(R.string.garmin_never_updated)
        },
    )
    val shared = source.datasets.map { statuses[it]?.error }.distinct().singleOrNull()
    if (storageFailed) ErrorText(R.string.error_not_stored)
    if (shared != null) ErrorText(errorLabel(shared))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        source.datasets.forEach { dataset ->
            val status = statuses[dataset]
            FactLine(
                Fact(
                    label = stringResource(dataset.label),
                    value = status?.latestDate?.let { stringResource(R.string.garmin_latest, it.dateText(today)) }
                        ?: stringResource(R.string.no_data),
                    note = if (shared == null) status?.error?.let { stringResource(errorLabel(it)) } else null,
                ),
                labelCharacters = FOUR_CHARACTERS,
            )
        }
    }
}

@Composable
fun SyncButtons(syncing: Boolean, onSync: (() -> Unit)?, onDisconnect: () -> Unit, name: String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onSync != null) {
            val label = stringResource(if (syncing) R.string.garmin_syncing else R.string.garmin_sync)
            val action = stringResource(R.string.action_for_source, label, name)
            Button(
                onClick = onSync,
                enabled = !syncing,
                modifier = Modifier.semantics { contentDescription = action },
            ) { Text(label) }
        }
        val label = stringResource(R.string.garmin_disconnect)
        val action = stringResource(R.string.action_for_source, label, name)
        OutlinedButton(onClick = onDisconnect, modifier = Modifier.semantics { contentDescription = action }) {
            Text(label)
        }
    }
}

@Composable
fun DisconnectDialog(@StringRes title: Int, @StringRes text: Int, onDisconnect: (Boolean) -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = {
            TextButton(onClick = { onDisconnect(false) }) { Text(stringResource(R.string.garmin_keep_data)) }
        },
        dismissButton = {
            FlowRow {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                TextButton(onClick = { onDisconnect(true) }) {
                    Text(stringResource(R.string.garmin_delete_data), color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}
