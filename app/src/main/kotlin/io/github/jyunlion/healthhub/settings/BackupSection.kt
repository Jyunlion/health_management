package io.github.jyunlion.healthhub.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.backup.BackupProblem
import io.github.jyunlion.healthhub.backup.BackupStep
import io.github.jyunlion.healthhub.backup.BackupViewModel
import io.github.jyunlion.healthhub.backup.BackupWork
import io.github.jyunlion.healthhub.journal.momentText
import java.time.LocalDate

private const val MIN_PASSWORD_LENGTH = 8

@get:StringRes
private val BackupProblem.label: Int
    get() = when (this) {
        BackupProblem.NOT_A_BACKUP -> R.string.backup_not_a_backup
        BackupProblem.WRONG_PASSWORD_OR_DAMAGED -> R.string.backup_wrong_password
        BackupProblem.NEWER_VERSION -> R.string.backup_newer
        BackupProblem.DAMAGED -> R.string.backup_damaged
        BackupProblem.UNREADABLE -> R.string.backup_unreadable
        BackupProblem.NOT_WRITTEN -> R.string.backup_not_written
        BackupProblem.NOT_DELETED -> R.string.delete_failed
    }

@get:StringRes
private val BackupWork.label: Int
    get() = when (this) {
        BackupWork.EXPORTING -> R.string.backup_exporting
        BackupWork.CHECKING -> R.string.backup_checking
        BackupWork.DELETING -> R.string.backup_deleting
    }

@Composable
fun BackupSection(backup: BackupViewModel, onPickBackup: () -> Unit) {
    val step by backup.step.collectAsStateWithLifecycle()
    val lastExport by backup.lastExport.collectAsStateWithLifecycle()
    val idle = step is BackupStep.Idle || step is BackupStep.Exported || step is BackupStep.Failed

    SectionTitle(R.string.backup_title)
    Secondary(stringResource(R.string.backup_detail))
    Secondary(
        lastExport?.let { stringResource(R.string.backup_last, it.momentText(LocalDate.now()).trim()) }
            ?: stringResource(R.string.backup_never),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = backup::startExport, enabled = idle) { Text(stringResource(R.string.backup_export)) }
        OutlinedButton(onClick = onPickBackup, enabled = idle) { Text(stringResource(R.string.backup_restore)) }
    }
    when (val shown = step) {
        is BackupStep.Working -> Status(shown.work.label)
        BackupStep.Exported -> Status(R.string.backup_exported)
        is BackupStep.Failed -> ErrorText(shown.problem.label)
        else -> Unit
    }
    SectionTitle(R.string.delete_title)
    Secondary(stringResource(R.string.delete_detail))
    OutlinedButton(onClick = backup::startDelete, enabled = idle) {
        Text(stringResource(R.string.delete_all), color = MaterialTheme.colorScheme.error)
    }

    when (val shown = step) {
        BackupStep.ChoosingPassword -> NewPasswordDialog(backup::choosePassword, backup::close)
        is BackupStep.EnteringPassword -> PasswordDialog(shown.problem, backup::enterPassword, backup::close)
        is BackupStep.ConfirmingRestore -> ConfirmDialog(
            title = stringResource(R.string.restore_title),
            text = stringResource(R.string.restore_text, shown.createdAt.momentText(LocalDate.now()).trim()),
            check = null,
            action = R.string.restore_confirm,
            onConfirm = backup::confirmRestore,
            onCancel = backup::close,
        )
        BackupStep.ConfirmingDelete -> ConfirmDialog(
            title = stringResource(R.string.delete_confirm_title),
            text = stringResource(R.string.delete_confirm_text),
            check = R.string.delete_confirm_check,
            action = R.string.delete_all,
            onConfirm = backup::confirmDelete,
            onCancel = backup::close,
        )
        else -> Unit
    }
}

@Composable
private fun Status(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun NewPasswordDialog(onDone: (String) -> Unit, onCancel: () -> Unit) {
    val first = remember { TextFieldState() }
    val second = remember { TextFieldState() }
    val longEnough = first.text.length >= MIN_PASSWORD_LENGTH
    val same = first.text.toString() == second.text.toString()
    BackupDialog(
        title = stringResource(R.string.password_new_title),
        action = R.string.password_new_confirm,
        enabled = longEnough && same,
        onConfirm = { onDone(first.text.toString()) },
        onCancel = onCancel,
    ) {
        Text(stringResource(R.string.password_new_text))
        PasswordField(first, R.string.password_field, stringResource(R.string.password_rule, MIN_PASSWORD_LENGTH), false)
        val differs = second.text.isNotEmpty() && !same
        PasswordField(
            state = second,
            label = R.string.password_repeat,
            support = if (differs) stringResource(R.string.password_differs) else null,
            isError = differs,
        )
    }
}

@Composable
private fun PasswordDialog(problem: BackupProblem?, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val password = remember { TextFieldState() }
    BackupDialog(
        title = stringResource(R.string.password_enter_title),
        action = R.string.password_enter_confirm,
        enabled = password.text.isNotEmpty(),
        onConfirm = { onDone(password.text.toString()) },
        onCancel = onCancel,
    ) {
        PasswordField(
            state = password,
            label = R.string.password_field,
            support = problem?.let { stringResource(it.label) },
            isError = problem != null,
        )
    }
}

@Composable
private fun PasswordField(state: TextFieldState, @StringRes label: Int, support: String?, isError: Boolean) {
    OutlinedSecureTextField(
        state = state,
        label = { Text(stringResource(label)) },
        supportingText = support?.let { { Text(it) } },
        isError = isError,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    @StringRes check: Int?,
    @StringRes action: Int,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    var checked by remember { mutableStateOf(check == null) }
    BackupDialog(title, action, checked, onConfirm, onCancel) {
        Text(text)
        if (check != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = checked, role = Role.Checkbox) { checked = it },
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Text(stringResource(check))
            }
        }
    }
}

@Composable
private fun BackupDialog(
    title: String,
    @StringRes action: Int,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) { content() }
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = enabled) { Text(stringResource(action)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}
