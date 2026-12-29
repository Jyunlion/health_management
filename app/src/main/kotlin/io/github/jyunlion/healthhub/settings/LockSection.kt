package io.github.jyunlion.healthhub.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.lock.AppLock
import io.github.jyunlion.healthhub.lock.DeviceAuthenticator

@Composable
fun LockSection(lock: AppLock, authenticator: DeviceAuthenticator) {
    val enabled by lock.enabled.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var available by remember { mutableStateOf(authenticator.isAvailable()) }
    LifecycleResumeEffect(authenticator) {
        available = authenticator.isAvailable()
        onPauseOrDispose {}
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = enabled, enabled = enabled || available, role = Role.Switch) { wanted ->
                if (available) authenticator.authenticate { lock.setEnabled(wanted) } else lock.setEnabled(false)
            },
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.lock_setting), style = MaterialTheme.typography.bodyLarge)
            Secondary(stringResource(R.string.lock_setting_detail))
        }
        Switch(checked = enabled, onCheckedChange = null, enabled = enabled || available)
    }
    if (!available) {
        Secondary(stringResource(R.string.lock_needs_screen_lock))
        OutlinedButton(
            onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    return@OutlinedButton
                }
            },
        ) { Text(stringResource(R.string.lock_open_settings)) }
    }
}
