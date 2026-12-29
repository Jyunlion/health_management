package io.github.jyunlion.healthhub.journal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryProblem
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.journal.Trigger
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private const val ENERGY_DIGITS = 6

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditor(
    state: EditorState,
    saveFailed: Boolean,
    onChange: (Entry) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        EntryForm(state, saveFailed, onChange, onSave, onDelete)
    }
}

@Composable
fun EntryForm(
    state: EditorState,
    saveFailed: Boolean,
    onChange: (Entry) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val draft = state.draft
    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
    ) {
        Text(
            text = stringResource(draft.detail.kind.label),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        TimeField(draft.occurredAt, draft.zone, EntryProblem.TIME_IN_FUTURE in state.problems) {
            onChange(draft.copy(occurredAt = it))
        }
        when (val detail = draft.detail) {
            is EntryDetail.Meal -> MealFields(detail, state.problems) { onChange(draft.copy(detail = it)) }
            is EntryDetail.Hunger -> LevelField(detail.level) {
                onChange(draft.copy(detail = detail.copy(level = it)))
            }
            is EntryDetail.Craving -> {
                ChipField(
                    label = R.string.field_triggers,
                    options = Trigger.entries,
                    text = { stringResource(it.label) },
                    isSelected = { it in detail.triggers },
                    onSelect = { onChange(draft.copy(detail = detail.copy(triggers = detail.triggers.toggle(it)))) },
                )
                LevelField(detail.level) { onChange(draft.copy(detail = detail.copy(level = it))) }
            }
            is EntryDetail.Discomfort -> {
                ChipField(
                    label = R.string.field_symptoms,
                    options = Symptom.entries,
                    text = { stringResource(it.label) },
                    isSelected = { it in detail.symptoms },
                    onSelect = { onChange(draft.copy(detail = detail.copy(symptoms = detail.symptoms.toggle(it)))) },
                )
                LevelField(detail.level) { onChange(draft.copy(detail = detail.copy(level = it))) }
            }
        }
        val noteTooLong = EntryProblem.NOTE_TOO_LONG in state.problems
        OutlinedTextField(
            value = draft.note,
            onValueChange = { onChange(draft.copy(note = it)) },
            label = { Text(stringResource(R.string.field_note)) },
            isError = noteTooLong,
            supportingText = errorText(noteTooLong) {
                stringResource(R.string.problem_note, EntryRules.MAX_NOTE_LENGTH)
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (saveFailed) {
            Text(stringResource(R.string.message_failed), color = MaterialTheme.colorScheme.error)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.action_delete))
            }
            Button(onClick = onSave, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun MealFields(
    meal: EntryDetail.Meal,
    problems: Set<EntryProblem>,
    onChange: (EntryDetail.Meal) -> Unit,
) {
    ChipField(
        label = R.string.field_slot,
        options = MealSlot.entries,
        text = { stringResource(it.label) },
        isSelected = { it == meal.slot },
        onSelect = { onChange(meal.copy(slot = it)) },
    )
    val nameTooLong = EntryProblem.NAME_TOO_LONG in problems
    OutlinedTextField(
        value = meal.name,
        onValueChange = { onChange(meal.copy(name = it)) },
        label = { Text(stringResource(R.string.field_name)) },
        singleLine = true,
        isError = nameTooLong,
        supportingText = errorText(nameTooLong) {
            stringResource(R.string.problem_name, EntryRules.MAX_NAME_LENGTH)
        },
        modifier = Modifier.fillMaxWidth(),
    )
    val energyInvalid = EntryProblem.ENERGY_OUT_OF_RANGE in problems
    OutlinedTextField(
        value = meal.energy?.kcal?.toString().orEmpty(),
        onValueChange = { text ->
            val kcal = text.filter(Char::isDigit).take(ENERGY_DIGITS).toIntOrNull()
            onChange(meal.copy(energy = kcal?.let { Energy(it, meal.energy?.basis ?: EnergyBasis.ESTIMATE) }))
        },
        label = { Text(stringResource(R.string.field_energy)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = energyInvalid,
        supportingText = errorText(energyInvalid) {
            stringResource(R.string.problem_energy, EntryRules.ENERGY_RANGE.first, EntryRules.ENERGY_RANGE.last)
        },
        modifier = Modifier.fillMaxWidth(),
    )
    meal.energy?.let { energy ->
        ChipField(
            label = R.string.field_energy_basis,
            options = EnergyBasis.entries,
            text = { stringResource(it.label) },
            isSelected = { it == energy.basis },
            onSelect = { onChange(meal.copy(energy = energy.copy(basis = it))) },
        )
    }
}

@Composable
private fun LevelField(level: Int?, onChange: (Int?) -> Unit) {
    ChipField(
        label = R.string.field_level,
        options = EntryRules.LEVEL_RANGE.toList(),
        text = {
            when (it) {
                EntryRules.LEVEL_RANGE.first -> "$it ${stringResource(R.string.level_low)}"
                EntryRules.LEVEL_RANGE.last -> "$it ${stringResource(R.string.level_high)}"
                else -> it.toString()
            }
        },
        isSelected = { it == level },
        onSelect = { onChange(if (it == level) null else it) },
    )
}

@Composable
private fun <T> ChipField(
    @StringRes label: Int,
    options: List<T>,
    text: @Composable (T) -> String,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
) {
    Column {
        FieldLabel(label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = isSelected(option),
                    onClick = { onSelect(option) },
                    label = { Text(text(option)) },
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(@StringRes label: Int) {
    Text(
        text = stringResource(label),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(at: Instant, zone: ZoneId, inFuture: Boolean, onChange: (Instant) -> Unit) {
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    val local = at.atZone(zone)

    fun update(date: LocalDate, time: LocalTime) {
        onChange(date.atTime(time).atZone(zone).toInstant())
    }

    Column {
        FieldLabel(R.string.field_time)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickingDate = true }) { Text(local.toLocalDate().dateText()) }
            OutlinedButton(onClick = { pickingTime = true }) { Text(at.timeText(zone)) }
        }
        if (inFuture) {
            Text(
                text = stringResource(R.string.problem_future),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    if (pickingDate) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickingDate = false
                    picker.selectedDateMillis?.let {
                        update(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(), local.toLocalTime())
                    }
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            DatePicker(picker)
        }
    }
    if (pickingTime) {
        val picker = rememberTimePickerState(local.hour, local.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            confirmButton = {
                TextButton(onClick = {
                    pickingTime = false
                    update(local.toLocalDate(), LocalTime.of(picker.hour, picker.minute))
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            text = { TimePicker(picker) },
        )
    }
}

private fun errorText(visible: Boolean, text: @Composable () -> String): (@Composable () -> Unit)? =
    if (visible) ({ Text(text()) }) else null

private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item
