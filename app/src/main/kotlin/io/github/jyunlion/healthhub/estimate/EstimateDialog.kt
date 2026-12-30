package io.github.jyunlion.healthhub.estimate

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R

@StringRes
fun EstimateError.label(): Int = when (this) {
    EstimateError.OFFLINE -> R.string.estimate_error_offline
    EstimateError.KEY_REJECTED -> R.string.estimate_error_key
    EstimateError.NO_CREDIT -> R.string.estimate_error_credit
    EstimateError.NOT_ALLOWED -> R.string.estimate_error_not_allowed
    EstimateError.RATE_LIMITED -> R.string.estimate_error_rate
    EstimateError.SERVER -> R.string.estimate_error_server
    EstimateError.REFUSED -> R.string.estimate_error_refused
    EstimateError.NOT_FOOD -> R.string.estimate_error_not_food
    EstimateError.NOT_LABEL -> R.string.estimate_error_not_label
    EstimateError.UNREADABLE_ANSWER -> R.string.estimate_error_answer
    EstimateError.UNREADABLE_PHOTO -> R.string.estimate_error_photo
    EstimateError.NOT_STORED -> R.string.error_not_stored
}

@Composable
fun EstimateDialog(
    step: EstimateStep,
    onEstimate: (String) -> Unit,
    onTakePhoto: (String) -> Unit,
    onPickPhoto: (String) -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    when (step) {
        is EstimateStep.Describing -> DescribeDialog(step, onEstimate, onTakePhoto, onPickPhoto, onCancel)
        is EstimateStep.Working -> AlertDialog(
            onDismissRequest = {},
            title = {
                Text(stringResource(if (step.readsLabel) R.string.estimate_reading_label else R.string.estimate_working))
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(stringResource(R.string.estimate_working_text))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
        )
        is EstimateStep.Failed -> AlertDialog(
            onDismissRequest = onCancel,
            title = { Text(stringResource(R.string.estimate_failed)) },
            text = { Text(stringResource(step.error.label())) },
            confirmButton = {
                if (step.canRetry) {
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.estimate_retry)) }
                }
            },
            dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_close)) } },
        )
        is EstimateStep.Done, is EstimateStep.LabelRead -> Unit
    }
}

@Composable
private fun DescribeDialog(
    step: EstimateStep.Describing,
    onEstimate: (String) -> Unit,
    onTakePhoto: (String) -> Unit,
    onPickPhoto: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val text = rememberTextFieldState(step.text)
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(if (step.hasPhoto) R.string.estimate_refine_title else R.string.estimate_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    state = text,
                    inputTransformation = InputTransformation.maxLengthTrim(MAX_TEXT_LENGTH),
                    label = { Text(stringResource(R.string.estimate_text)) },
                    supportingText = { Text(stringResource(R.string.estimate_text_example)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!step.hasPhoto) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onTakePhoto(text.text.toString()) }) {
                            Text(stringResource(R.string.estimate_take_photo))
                        }
                        OutlinedButton(onClick = { onPickPhoto(text.text.toString()) }) {
                            Text(stringResource(R.string.estimate_pick_photo))
                        }
                    }
                }
                Text(
                    text = stringResource(if (step.hasPhoto) R.string.estimate_sent_again else R.string.estimate_sent),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onEstimate(text.text.toString()) }, enabled = text.text.isNotBlank()) {
                Text(stringResource(R.string.estimate_run))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private const val MAX_TEXT_LENGTH = 500
