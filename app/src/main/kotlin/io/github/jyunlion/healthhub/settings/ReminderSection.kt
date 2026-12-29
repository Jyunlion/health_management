package io.github.jyunlion.healthhub.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.reminder.EveningReminder
import io.github.jyunlion.healthhub.reminder.canNotify
import io.github.jyunlion.healthhub.ui.ClockDialog
import java.time.format.DateTimeFormatter

private val clock = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun ReminderSection(reminder: EveningReminder) {
    val context = LocalContext.current
    val time by reminder.time.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(canNotify(context)) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(RequestPermission()) { allowed = canNotify(context) }
    LifecycleResumeEffect(context) {
        allowed = canNotify(context)
        onPauseOrDispose {}
    }
    SwitchRow(R.string.reminder_setting, time != null) { wanted ->
        reminder.setTime(if (wanted) EveningReminder.DEFAULT_TIME else null)
        if (wanted && !allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    Secondary(stringResource(R.string.reminder_detail))
    val chosen = time ?: return
    OutlinedButton(onClick = { picking = true }) {
        Text(stringResource(R.string.reminder_time, clock.format(chosen)))
    }
    if (!allowed) {
        Secondary(stringResource(R.string.reminder_blocked))
        OutlinedButton(onClick = { openNotificationSettings(context) }) {
            Text(stringResource(R.string.reminder_open_settings))
        }
    }
    if (picking) {
        ClockDialog(
            time = chosen,
            onPick = {
                picking = false
                reminder.setTime(it)
            },
            onCancel = { picking = false },
        )
    }
}

private fun openNotificationSettings(context: Context) {
    val settings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    try {
        context.startActivity(settings)
    } catch (_: ActivityNotFoundException) {
        return
    }
}
