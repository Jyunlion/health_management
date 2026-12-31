package io.github.jyunlion.healthhub.product

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.PORTIONS
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.eaten
import io.github.jyunlion.healthhub.journal.ChipField
import io.github.jyunlion.healthhub.journal.PlannedMeals
import io.github.jyunlion.healthhub.journal.TotalPreview
import io.github.jyunlion.healthhub.journal.amountsText
import io.github.jyunlion.healthhub.journal.portionText

@get:StringRes
private val MissingReason.text: Int
    get() = when (this) {
        MissingReason.UNKNOWN -> R.string.scan_missing_unknown
        MissingReason.NO_NUMBERS -> R.string.scan_missing_numbers
        MissingReason.OFFLINE -> R.string.scan_missing_offline
        MissingReason.UNAVAILABLE -> R.string.scan_missing_unavailable
        MissingReason.NOT_LOOKED_UP -> R.string.scan_missing_not_looked_up
    }

@Composable
fun ScanDialog(
    step: ScanStep,
    canReadLabel: Boolean,
    onType: (String) -> Unit,
    onAnswer: (String, Boolean) -> Unit,
    onRetry: (String) -> Unit,
    onTakeLabel: (ScanStep.Missing) -> Unit,
    onPickLabel: (ScanStep.Missing) -> Unit,
    onFillIn: (ScanStep.Missing) -> Unit,
    onLog: (SavedMeal, Double) -> Unit,
    preview: TotalPreview,
    onChange: (ScanStep.Known) -> Unit,
    onClose: () -> Unit,
) {
    when (step) {
        is ScanStep.Typing -> TypingDialog(step, onType, onClose)
        is ScanStep.Asking -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.scan_ask_title)) },
            text = { ScrollingText(stringResource(R.string.scan_ask_text)) },
            confirmButton = {
                TextButton(onClick = { onAnswer(step.barcode, true) }) { Text(stringResource(R.string.scan_ask_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { onAnswer(step.barcode, false) }) { Text(stringResource(R.string.scan_ask_no)) }
            },
        )
        ScanStep.Looking -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.scan_looking)) },
            text = {
                LinearProgressIndicator(
                    Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            },
            confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } },
        )
        is ScanStep.Missing -> MissingDialog(step, canReadLabel, onRetry, onTakeLabel, onPickLabel, onFillIn, onClose)
        is ScanStep.Known -> KnownDialog(step.meal, preview, onLog = { onLog(step.meal, it) }, onChange = { onChange(step) }, onClose)
        is ScanStep.Done -> Unit
    }
}

@Composable
private fun KnownDialog(
    meal: SavedMeal,
    preview: TotalPreview,
    onLog: (Double) -> Unit,
    onChange: () -> Unit,
    onClose: () -> Unit,
) {
    var portion by rememberSaveable { mutableDoubleStateOf(1.0) }
    val eaten = meal.toDetail(MealSlot.SNACK).copy(portion = portion).eaten()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(meal.name) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                ChipField(R.string.scan_known_portion, PORTIONS, { portionText(it) }, { it == portion }) { portion = it }
                Text(eaten.amountsText(), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                preview(PlannedMeals(listOf(eaten.energy)))
            }
        },
        confirmButton = { Button(onClick = { onLog(portion) }) { Text(stringResource(R.string.scan_log)) } },
        dismissButton = { TextButton(onClick = onChange) { Text(stringResource(R.string.scan_change)) } },
    )
}

@Composable
private fun TypingDialog(step: ScanStep.Typing, onType: (String) -> Unit, onClose: () -> Unit) {
    val text = rememberTextFieldState(step.text)
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.scan_type_title)) },
        text = {
            OutlinedTextField(
                state = text,
                label = { Text(stringResource(R.string.scan_type_label)) },
                supportingText = {
                    Text(stringResource(if (step.isWrong) R.string.scan_type_wrong else R.string.scan_type_detail))
                },
                isError = step.isWrong,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onType(text.text.toString()) }, enabled = text.text.isNotBlank()) {
                Text(stringResource(R.string.scan_type_find))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun MissingDialog(
    step: ScanStep.Missing,
    canReadLabel: Boolean,
    onRetry: (String) -> Unit,
    onTakeLabel: (ScanStep.Missing) -> Unit,
    onPickLabel: (ScanStep.Missing) -> Unit,
    onFillIn: (ScanStep.Missing) -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(step.name.ifEmpty { stringResource(R.string.scan_missing_title) }) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(stringResource(step.reason.text))
                Text(stringResource(if (canReadLabel) R.string.scan_label_detail else R.string.scan_fill_detail))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canReadLabel) {
                        OutlinedButton(onClick = { onTakeLabel(step) }) { Text(stringResource(R.string.scan_take_label)) }
                        OutlinedButton(onClick = { onPickLabel(step) }) { Text(stringResource(R.string.estimate_pick_photo)) }
                    }
                    if (step.reason == MissingReason.OFFLINE || step.reason == MissingReason.UNAVAILABLE) {
                        OutlinedButton(onClick = { onRetry(step.barcode) }) { Text(stringResource(R.string.estimate_retry)) }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onFillIn(step) }) { Text(stringResource(R.string.scan_fill_in)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun ScrollingText(text: String) {
    Text(text, Modifier.verticalScroll(rememberScrollState()))
}
