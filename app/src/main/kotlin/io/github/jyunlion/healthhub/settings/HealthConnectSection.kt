package io.github.jyunlion.healthhub.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.StringRes
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.healthconnect.Availability
import io.github.jyunlion.healthhub.healthconnect.HealthConnectPermissions
import io.github.jyunlion.healthhub.healthconnect.HealthConnectViewModel
import io.github.jyunlion.healthhub.synced.Connection
import io.github.jyunlion.healthhub.synced.SyncError

private const val STORE_PAGE = "https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata"

@StringRes
private fun errorLabel(error: SyncError): Int = when (error) {
    SyncError.NOT_ALLOWED -> R.string.health_connect_not_allowed
    SyncError.NOT_STORED -> R.string.error_not_stored
    else -> R.string.health_connect_failed
}

@Composable
fun HealthConnectSection(healthConnect: HealthConnectViewModel) {
    val state by healthConnect.state.collectAsStateWithLifecycle()
    val links = LocalUriHandler.current
    var disconnecting by rememberSaveable { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { healthConnect.permissionsAnswered() }

    SectionTitle(R.string.health_connect_name, Modifier.padding(top = 16.dp))
    val shown = state ?: return
    when (shown.availability) {
        Availability.UNSUPPORTED -> Secondary(stringResource(R.string.health_connect_unsupported))
        Availability.NEEDS_UPDATE -> {
            Secondary(stringResource(R.string.health_connect_needs_update))
            OutlinedButton(onClick = { links.open(STORE_PAGE) }) {
                Text(stringResource(R.string.health_connect_update))
            }
        }
        Availability.AVAILABLE -> Unit
    }
    if (shown.connection == Connection.CONNECTED) {
        val available = shown.availability == Availability.AVAILABLE
        SourceStatus(Source.HEALTH_CONNECT, shown.statuses, shown.syncing, shown.storageFailed, ::errorLabel)
        if (available && shown.statuses.values.any { it.error == SyncError.NOT_ALLOWED }) {
            OutlinedButton(onClick = { permissions.launch(HealthConnectPermissions.all) }) {
                Text(stringResource(R.string.health_connect_allow))
            }
        }
        SyncButtons(
            syncing = shown.syncing,
            onSync = healthConnect::syncNow.takeIf { available },
            onDisconnect = { disconnecting = true },
            name = stringResource(R.string.health_connect_name),
        )
    }
    if (shown.connection == Connection.DISCONNECTED && shown.availability == Availability.AVAILABLE) {
        Secondary(stringResource(R.string.health_connect_intro))
        Button(onClick = { permissions.launch(HealthConnectPermissions.all) }) {
            Text(stringResource(R.string.health_connect_connect))
        }
    }

    if (disconnecting) {
        DisconnectDialog(
            title = R.string.health_connect_disconnect_title,
            text = R.string.health_connect_disconnect_text,
            onDisconnect = { deleteData ->
                disconnecting = false
                healthConnect.disconnect(deleteData)
            },
            onCancel = { disconnecting = false },
        )
    }
}
