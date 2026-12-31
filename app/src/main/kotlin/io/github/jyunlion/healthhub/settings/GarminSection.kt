package io.github.jyunlion.healthhub.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.garmin.ConnectForm
import io.github.jyunlion.healthhub.garmin.GarminViewModel
import io.github.jyunlion.healthhub.garmin.KEY_VALID_DAYS
import io.github.jyunlion.healthhub.journal.ChipField
import io.github.jyunlion.healthhub.journal.dateText
import io.github.jyunlion.healthhub.synced.Connection
import io.github.jyunlion.healthhub.synced.SyncError

private const val KEY_PAGE = "https://connect.garmin.com/app/settings/personalApiToken"

@StringRes
private fun errorLabel(error: SyncError): Int = when (error) {
    SyncError.OFFLINE -> R.string.error_offline
    SyncError.KEY_REJECTED -> R.string.error_key_rejected
    SyncError.RATE_LIMITED -> R.string.error_rate_limited
    SyncError.NOT_ALLOWED -> R.string.error_not_allowed
    SyncError.SERVER -> R.string.error_server
    SyncError.UNEXPECTED_RESPONSE -> R.string.error_unexpected_response
    SyncError.NOT_STORED -> R.string.error_not_stored
}

fun UriHandler.open(address: String) {
    try {
        openUri(address)
    } catch (_: IllegalArgumentException) {
        return
    }
}

@Composable
fun GarminSection(garmin: GarminViewModel) {
    val state by garmin.state.collectAsStateWithLifecycle()
    val form by garmin.form.collectAsStateWithLifecycle()
    var disconnecting by rememberSaveable { mutableStateOf(false) }

    SectionTitle(R.string.garmin_name)
    state?.let { shown ->
        if (shown.connection == Connection.CONNECTED) {
            SourceStatus(Source.GARMIN, shown.statuses, shown.syncing, shown.storageFailed, ::errorLabel)
            shown.keyEnds?.takeUnless { shown.keyRejected }?.let {
                Secondary(stringResource(if (shown.keyEndsSoon) R.string.garmin_key_ends_soon else R.string.garmin_key_ends, it.dateText(shown.today)))
            }
            if (shown.keyRejected || shown.keyEndsSoon) GarminForm(form, garmin::connect)
            SyncButtons(
                syncing = shown.syncing,
                onSync = garmin::syncNow.takeUnless { shown.keyRejected },
                onDisconnect = { disconnecting = true },
                name = stringResource(R.string.garmin_name),
            )
        }
        if (shown.connection == Connection.DISCONNECTED) {
            Secondary(stringResource(R.string.garmin_intro))
            GarminForm(form, garmin::connect)
        }
    }

    if (disconnecting) {
        DisconnectDialog(
            title = R.string.garmin_disconnect_title,
            text = R.string.garmin_disconnect_text,
            onDisconnect = { deleteData ->
                disconnecting = false
                garmin.disconnect(deleteData)
            },
            onCancel = { disconnecting = false },
        )
    }
}

@Composable
private fun GarminForm(form: ConnectForm, onConnect: (String, Int?) -> Unit) {
    val links = LocalUriHandler.current
    val key = remember { TextFieldState() }
    var validDays by rememberSaveable { mutableStateOf<Int?>(null) }
    OutlinedButton(onClick = { links.open(KEY_PAGE) }) {
        Text(stringResource(R.string.garmin_open_page))
    }
    OutlinedSecureTextField(
        state = key,
        label = { Text(stringResource(R.string.garmin_key)) },
        supportingText = {
            Text(stringResource(form.error?.let(::errorLabel) ?: R.string.garmin_key_storage))
        },
        isError = form.error != null,
        enabled = !form.connecting,
        modifier = Modifier.fillMaxWidth(),
    )
    ChipField(
        label = R.string.garmin_key_valid,
        options = KEY_VALID_DAYS,
        text = { stringResource(R.string.garmin_key_valid_days, it) },
        isSelected = { it == validDays },
        onSelect = { validDays = it.takeIf { chosen -> chosen != validDays } },
    )
    Button(onClick = { onConnect(key.text.toString(), validDays) }, enabled = key.text.isNotBlank() && !form.connecting) {
        Text(stringResource(if (form.connecting) R.string.garmin_connecting else R.string.garmin_connect))
    }
}
