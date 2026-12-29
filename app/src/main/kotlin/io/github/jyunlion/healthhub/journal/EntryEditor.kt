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
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryProblem
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.PORTIONS
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.journal.Trigger
import io.github.jyunlion.healthhub.core.journal.searchMeals
import io.github.jyunlion.healthhub.core.journal.withPortion
import io.github.jyunlion.healthhub.estimate.MealEstimate
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private const val MAX_SUGGESTIONS = 6
private const val ENERGY_DIGITS = 6
private const val STACKED_FONT_SCALE = 1.5f
private val gramsPattern = Regex("""\d{0,4}(\.\d?)?""")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditor(
    state: EditorState,
    meals: List<EntryDetail.Meal>,
    savedMeals: List<SavedMeal>,
    saveFailed: Boolean,
    onEstimate: ((String) -> Unit)?,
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
        EntryForm(state, meals, savedMeals, saveFailed, onEstimate, onChange, onSave, onDelete)
    }
}

@Composable
fun EntryForm(
    state: EditorState,
    meals: List<EntryDetail.Meal>,
    savedMeals: List<SavedMeal>,
    saveFailed: Boolean,
    onEstimate: ((String) -> Unit)?,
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
            onChange(EntryRules.moved(draft, it))
        }
        when (val detail = draft.detail) {
            is EntryDetail.Meal -> {
                state.estimate?.let { EstimateNote(it) }
                MealFields(detail, meals, savedMeals, state.problems, onEstimate) { onChange(draft.copy(detail = it)) }
            }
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
                Text(stringResource(if (state.isNew) R.string.action_discard else R.string.action_delete))
            }
            Button(onClick = onSave, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun EstimateNote(estimate: MealEstimate) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(16.dp)) {
            Text(
                text = estimate.range?.let { stringResource(R.string.estimate_range, it.first, it.last) }
                    ?: stringResource(R.string.estimate_no_range),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (estimate.assumptions.isNotEmpty()) {
                Text(estimate.assumptions, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = stringResource(R.string.estimate_check),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MealFields(
    meal: EntryDetail.Meal,
    meals: List<EntryDetail.Meal>,
    savedMeals: List<SavedMeal>,
    problems: Set<EntryProblem>,
    onEstimate: ((String) -> Unit)?,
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
    val suggestions = if (meal.name.isBlank()) {
        meals
    } else {
        searchMeals(savedMeals, meal.name).map { it.toDetail(meal.slot) }
            .filter { it.withPortion(meal.portion) != meal }.take(MAX_SUGGESTIONS)
    }
    if (suggestions.isNotEmpty()) {
        Column {
            FieldLabel(if (meal.name.isBlank()) R.string.meals_recent else R.string.meals_saved)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { known ->
                    AssistChip(
                        onClick = { onChange(known.copy(slot = meal.slot)) },
                        label = { Text(known.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
    }
    if (onEstimate != null) {
        OutlinedButton(onClick = { onEstimate(meal.name) }) { Text(stringResource(R.string.estimate_from_editor)) }
    }
    if (meal.energy != null || !meal.nutrients.isEmpty) {
        ChipField(
            label = R.string.field_portion,
            options = PORTIONS,
            text = { portionText(it) },
            isSelected = { it == meal.portion },
            onSelect = { onChange(meal.withPortion(it)) },
        )
    }
    val energyInvalid = EntryProblem.ENERGY_OUT_OF_RANGE in problems
    OutlinedTextField(
        value = meal.energy?.kcal?.toString().orEmpty(),
        onValueChange = { text ->
            val kcal = text.filter(Char::isDigit).take(ENERGY_DIGITS).toIntOrNull()
            onChange(meal.copy(energy = kcal?.let { Energy(it, meal.energy?.basis.typedBasis()) }))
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
            options = EnergyBasis.entries.filter { it != EnergyBasis.AI || energy.basis == it },
            text = { stringResource(it.label) },
            isSelected = { it == energy.basis },
            onSelect = { onChange(meal.copy(energy = energy.copy(basis = it))) },
        )
    }
    NutrientFields(meal.nutrients, EntryProblem.NUTRIENT_OUT_OF_RANGE in problems) {
        onChange(meal.copy(nutrients = it))
    }
}

private fun EnergyBasis?.typedBasis(): EnergyBasis =
    if (this == null || this == EnergyBasis.AI) EnergyBasis.ESTIMATE else this

@Composable
private fun NutrientFields(nutrients: Nutrients, outOfRange: Boolean, onChange: (Nutrients) -> Unit) {
    var opened by rememberSaveable { mutableStateOf(false) }
    if (nutrients.isEmpty && !opened) {
        TextButton(onClick = { opened = true }) { Text(stringResource(R.string.nutrients_add)) }
        return
    }
    Column {
        FieldLabel(R.string.nutrients_label)
        val fields: List<@Composable (Modifier) -> Unit> = listOf(
            { GramsField(R.string.nutrient_protein, nutrients.protein, outOfRange, it) { value ->
                onChange(nutrients.copy(protein = value))
            } },
            { GramsField(R.string.nutrient_carbs, nutrients.carbs, outOfRange, it) { value ->
                onChange(nutrients.copy(carbs = value))
            } },
            { GramsField(R.string.nutrient_fat, nutrients.fat, outOfRange, it) { value ->
                onChange(nutrients.copy(fat = value))
            } },
        )
        if (LocalDensity.current.fontScale >= STACKED_FONT_SCALE) {
            fields.forEach { it(Modifier.fillMaxWidth()) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEach { it(Modifier.weight(1f)) }
            }
        }
        if (outOfRange) {
            Text(
                text = stringResource(R.string.problem_nutrient, EntryRules.NUTRIENT_RANGE.endInclusive.toInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun GramsField(
    @StringRes label: Int,
    grams: Double?,
    outOfRange: Boolean,
    modifier: Modifier,
    onChange: (Double?) -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf(grams.asTyped()) }
    val text = if (typed.toDoubleOrNull() == grams) typed else grams.asTyped()
    OutlinedTextField(
        value = text,
        onValueChange = { entered ->
            val accepted = entered.replace(',', '.')
            if (accepted.matches(gramsPattern)) {
                typed = accepted
                onChange(accepted.toDoubleOrNull())
            }
        },
        label = { Text(stringResource(label), maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        isError = outOfRange && grams != null && grams !in EntryRules.NUTRIENT_RANGE,
        modifier = modifier,
    )
}

private fun Double?.asTyped(): String = this?.let { BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() }.orEmpty()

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
            selectableDates = remember(zone) { UntilToday(zone) },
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

@OptIn(ExperimentalMaterial3Api::class)
private class UntilToday(zone: ZoneId) : SelectableDates {
    private val today = LocalDate.now(zone)

    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
        Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= today

    override fun isSelectableYear(year: Int): Boolean = year <= today.year
}
