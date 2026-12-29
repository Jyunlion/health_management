package io.github.jyunlion.healthhub.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.garmin.ConnectForm
import io.github.jyunlion.healthhub.garmin.Connection
import io.github.jyunlion.healthhub.garmin.GarminState
import io.github.jyunlion.healthhub.garmin.GarminViewModel
import io.github.jyunlion.healthhub.journal.FactLine
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.journal.momentText
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.DatasetStatus
import io.github.jyunlion.healthhub.synced.SyncError
import java.time.LocalDate

private const val KEY_PAGE = "https://connect.garmin.com/app/settings/personalApiToken"

@get:StringRes
private val Dataset.label: Int
    get() = when (this) {
        Dataset.SLEEP -> R.string.sleep_label
        Dataset.ACTIVITY -> R.string.steps_label
        Dataset.WORKOUT -> R.string.workout_label
        Dataset.WEIGHT -> R.string.weight_label
    }

@get:StringRes
private val SyncError.label: Int
    get() = when (this) {
        SyncError.OFFLINE -> R.string.error_offline
        SyncError.KEY_REJECTED -> R.string.error_key_rejected
        SyncError.RATE_LIMITED -> R.string.error_rate_limited
        SyncError.NOT_ALLOWED -> R.string.error_not_allowed
        SyncError.SERVER -> R.string.error_server
        SyncError.UNEXPECTED_RESPONSE -> R.string.error_unexpected_response
        SyncError.NOT_STORED -> R.string.error_not_stored
    }

@Composable
fun SettingsScreen(garmin: GarminViewModel, modifier: Modifier = Modifier) {
    val state by garmin.state.collectAsStateWithLifecycle()
    val form by garmin.form.collectAsStateWithLifecycle()
    var disconnecting by rememberSaveable { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Heading(R.string.tab_settings, MaterialTheme.typography.headlineSmall)
        Heading(R.string.sources_title, MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.garmin_name), style = MaterialTheme.typography.bodyLarge)
        state?.let { shown ->
            if (shown.connection == Connection.CONNECTED) {
                GarminStatus(shown)
                if (shown.keyRejected) GarminForm(form, garmin::connect)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!shown.keyRejected) {
                        Button(onClick = garmin::syncNow, enabled = !shown.syncing) {
                            Text(
                                stringResource(if (shown.syncing) R.string.garmin_syncing else R.string.garmin_sync),
                            )
                        }
                    }
                    OutlinedButton(onClick = { disconnecting = true }) {
                        Text(stringResource(R.string.garmin_disconnect))
                    }
                }
            }
            if (shown.connection == Connection.DISCONNECTED) {
                Secondary(stringResource(R.string.garmin_intro))
                GarminForm(form, garmin::connect)
            }
        }
    }

    if (disconnecting) {
        DisconnectDialog(
            onDisconnect = { deleteData ->
                disconnecting = false
                garmin.disconnect(deleteData)
            },
            onCancel = { disconnecting = false },
        )
    }
}

@Composable
private fun Heading(@StringRes text: Int, style: TextStyle) {
    Text(stringResource(text), style = style, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Secondary(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ErrorText(error: SyncError) {
    Text(
        text = stringResource(error.label),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun GarminStatus(state: GarminState) {
    val today = LocalDate.now()
    val updatedAt = state.statuses.values.mapNotNull(DatasetStatus::lastSuccessAt).maxOrNull()
    Secondary(
        when {
            updatedAt != null -> stringResource(R.string.garmin_updated, updatedAt.momentText(today))
            state.syncing -> stringResource(R.string.garmin_syncing)
            else -> stringResource(R.string.garmin_never_updated)
        },
    )
    val shared = Dataset.entries.map { state.statuses[it]?.error }.distinct().singleOrNull()
    if (state.storageFailed) ErrorText(SyncError.NOT_STORED)
    if (shared != null) ErrorText(shared)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Dataset.entries.forEach { dataset ->
            val status = state.statuses[dataset]
            FactLine(
                label = stringResource(dataset.label),
                value = status?.latestDate?.let { stringResource(R.string.garmin_latest, it.dateText(today)) }
                    ?: stringResource(R.string.no_data),
                note = if (shared == null) status?.error?.let { stringResource(it.label) } else null,
            )
        }
    }
}

@Composable
private fun GarminForm(form: ConnectForm, onConnect: (String) -> Unit) {
    val links = LocalUriHandler.current
    val key = remember { TextFieldState() }
    OutlinedButton(
        onClick = {
            try {
                links.openUri(KEY_PAGE)
            } catch (_: IllegalArgumentException) {
                return@OutlinedButton
            }
        },
    ) {
        Text(stringResource(R.string.garmin_open_page))
    }
    OutlinedSecureTextField(
        state = key,
        label = { Text(stringResource(R.string.garmin_key)) },
        supportingText = {
            Text(stringResource(form.error?.label ?: R.string.garmin_key_storage))
        },
        isError = form.error != null,
        enabled = !form.connecting,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = { onConnect(key.text.toString()) }, enabled = key.text.isNotBlank() && !form.connecting) {
        Text(stringResource(if (form.connecting) R.string.garmin_connecting else R.string.garmin_connect))
    }
}

@Composable
private fun DisconnectDialog(onDisconnect: (Boolean) -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.garmin_disconnect_title)) },
        text = { Text(stringResource(R.string.garmin_disconnect_text)) },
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
