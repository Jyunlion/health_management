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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.food.Food
import io.github.jyunlion.healthhub.core.food.searchFoods
import io.github.jyunlion.healthhub.core.food.weighed
import io.github.jyunlion.healthhub.core.food.weighedName
import io.github.jyunlion.healthhub.core.food.withGrams
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryProblem
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.PORTIONS
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.journal.Trigger
import io.github.jyunlion.healthhub.core.journal.searchMeals
import io.github.jyunlion.healthhub.core.product.ScannedProduct
import io.github.jyunlion.healthhub.estimate.MealEstimate
import io.github.jyunlion.healthhub.food.FoodDialog
import io.github.jyunlion.healthhub.product.label
import io.github.jyunlion.healthhub.product.note
import io.github.jyunlion.healthhub.ui.ClockDialog
import io.github.jyunlion.healthhub.ui.columnsForFont
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private const val MAX_SUGGESTIONS = 6
private const val MAX_FOODS = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditor(
    state: EditorState,
    meals: List<EntryDetail.Meal>,
    savedMeals: List<SavedMeal>,
    foods: List<Food>,
    saveFailed: Boolean,
    onEstimate: ((String) -> Unit)?,
    onRefine: ((String) -> Unit)?,
    preview: TotalPreview,
    onChange: (Entry) -> Unit,
    onServing: (EntryDetail.Meal) -> Unit,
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
        EntryForm(state, meals, savedMeals, foods, saveFailed, onEstimate, onRefine, preview, onChange, onServing, onSave, onDelete)
    }
}

@Composable
fun EntryForm(
    state: EditorState,
    meals: List<EntryDetail.Meal>,
    savedMeals: List<SavedMeal>,
    foods: List<Food>,
    saveFailed: Boolean,
    onEstimate: ((String) -> Unit)?,
    onRefine: ((String) -> Unit)?,
    preview: TotalPreview,
    onChange: (Entry) -> Unit,
    onServing: (EntryDetail.Meal) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val draft = state.draft
    val focus = remember { ProblemFocus() }
    SideEffect { focus.problems = state.problems }
    val pinsTotal = columnsForFont() > 1
    val total: @Composable () -> Unit = {
        val meal = draft.detail as? EntryDetail.Meal
        val canSave = meal?.energy?.let { it.kcal in EntryRules.ENERGY_RANGE } != false
        if (meal != null && canSave) {
            preview(PlannedMeals(listOf(meal.energy), draft.occurredAt, draft.id.takeUnless { state.isNew }))
        }
    }
    Column(Modifier.imePadding()) {
        CompositionLocalProvider(LocalProblemFocus provides focus) {
            Column(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            ) {
                EntryFields(state, meals, savedMeals, foods, onEstimate, onRefine, onChange, onServing)
                if (!pinsTotal) total()
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
        ) {
            if (pinsTotal) total()
            if (saveFailed) {
                Text(stringResource(R.string.message_failed), color = MaterialTheme.colorScheme.error)
            }
            SaveButtons(state.isNew, onDelete) {
                focus.isWaiting = true
                onSave()
            }
        }
    }
}

@Composable
private fun EntryFields(
    state: EditorState,
    meals: List<EntryDetail.Meal>,
    savedMeals: List<SavedMeal>,
    foods: List<Food>,
    onEstimate: ((String) -> Unit)?,
    onRefine: ((String) -> Unit)?,
    onChange: (Entry) -> Unit,
    onServing: (EntryDetail.Meal) -> Unit,
) {
    val draft = state.draft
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
            state.estimate?.let { EstimateNote(it, onRefine?.let { refine -> { refine(detail.name) } }) }
            val serving = state.serving ?: detail
            state.product?.let { product -> ProductNote(product, serving, onServing) }
            MealFields(state, serving, detail, meals, savedMeals, foods, onEstimate, onServing)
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
        modifier = Modifier.fillMaxWidth().shownWhenWrong(EntryProblem.NOTE_TOO_LONG),
    )
}

@Composable
private fun SaveButtons(isNew: Boolean, onDelete: () -> Unit, onSave: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Text(stringResource(if (isNew) R.string.action_discard else R.string.action_delete))
        }
        Button(onClick = onSave, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_save))
        }
    }
}

@Composable
private fun EstimateNote(estimate: MealEstimate, onRefine: (() -> Unit)?) {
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
            if (onRefine != null) {
                OutlinedButton(onClick = onRefine) { Text(stringResource(R.string.estimate_refine)) }
            }
        }
    }
}

@Composable
private fun ProductNote(product: ScannedProduct, meal: EntryDetail.Meal, onChange: (EntryDetail.Meal) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(product.origin.note), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
    if (product.amounts.size > 1) {
        ChipField(
            label = R.string.product_amount,
            options = product.amounts,
            text = { it.label() },
            isSelected = { it.energy == meal.energy && it.nutrients == meal.nutrients },
            onSelect = { onChange(meal.copy(energy = it.energy, nutrients = it.nutrients, portion = 1.0)) },
        )
    }
}

@Composable
private fun MealFields(
    state: EditorState,
    meal: EntryDetail.Meal,
    eaten: EntryDetail.Meal,
    meals: List<EntryDetail.Meal>,
    savedMeals: List<SavedMeal>,
    foods: List<Food>,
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
    val nameProblem = nameProblem(state.problems)
    OutlinedTextField(
        value = meal.name,
        onValueChange = { onChange(meal.copy(name = it)) },
        label = { Text(stringResource(R.string.field_name)) },
        singleLine = true,
        isError = nameProblem != null,
        supportingText = nameProblem?.let { { Text(it) } },
        modifier = Modifier
            .fillMaxWidth()
            .shownWhenWrong(EntryProblem.NAME_MISSING, EntryProblem.NAME_TAKEN, EntryProblem.NAME_TOO_LONG),
    )
    val suggestions = if (meal.name.isBlank()) {
        meals
    } else {
        searchMeals(savedMeals, meal.name).map { it.toDetail(meal.slot) }
            .filter { it.copy(portion = meal.portion) != meal }.take(MAX_SUGGESTIONS)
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
    val hasNumbers = meal.energy != null || !meal.nutrients.isEmpty
    if (state.product == null && !hasNumbers) CommonFoods(meal, foods, onChange)
    if (onEstimate != null) {
        OutlinedButton(onClick = { onEstimate(meal.name) }) { Text(stringResource(R.string.estimate_from_editor)) }
    }
    if (meal.weighed() != null) {
        weighedName(meal.name)?.let { known -> WeightField(known.grams) { onChange(meal.withGrams(it)) } }
    }
    if (state.product != null || hasNumbers) {
        ChipField(
            label = R.string.field_portion,
            options = PORTIONS,
            text = { portionText(it) },
            isSelected = { it == meal.portion },
            onSelect = { onChange(meal.copy(portion = it)) },
        )
        if (meal.portion != 1.0) EatenTotal(eaten)
    }
    MealNumberFields(
        energy = meal.energy,
        nutrients = meal.nutrients,
        problems = state.problems,
        typedBasis = state.typedBasis,
        onEnergy = { onChange(meal.copy(energy = it)) },
        onNutrients = { onChange(meal.copy(nutrients = it)) },
    )
}

@Composable
private fun CommonFoods(meal: EntryDetail.Meal, foods: List<Food>, onChange: (EntryDetail.Meal) -> Unit) {
    val common = remember(foods, meal.name) { searchFoods(foods, meal.name).take(MAX_FOODS) }
    var weighing by remember { mutableStateOf<Food?>(null) }
    if (common.isNotEmpty()) {
        Column {
            FieldLabel(R.string.foods_heading)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                common.forEach { food ->
                    AssistChip(onClick = { weighing = food }, label = { Text(food.calledText(meal.name)) })
                }
            }
        }
    }
    weighing?.let { food ->
        FoodDialog(
            food = food,
            called = food.calledBy(meal.name),
            confirm = R.string.food_fill,
            onConfirm = { name, grams ->
                weighing = null
                onChange(food.eaten(grams, meal.slot, name))
            },
            onClose = { weighing = null },
        )
    }
}

private val EditorState.typedBasis: EnergyBasis
    get() {
        val before = (original.detail as? EntryDetail.Meal)?.energy?.basis
        return if (product != null || before == EnergyBasis.LABEL) EnergyBasis.LABEL else EnergyBasis.ESTIMATE
    }

@Composable
private fun EatenTotal(eaten: EntryDetail.Meal) {
    val amounts = eaten.amountsText()
    if (amounts.isEmpty()) return
    Text(
        text = stringResource(R.string.portion_total, portionText(eaten.portion), amounts),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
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
internal fun <T> ChipField(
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
internal fun FieldLabel(@StringRes label: Int) {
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

    Column(Modifier.shownWhenWrong(EntryProblem.TIME_IN_FUTURE)) {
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
        ClockDialog(
            time = local.toLocalTime(),
            onPick = {
                pickingTime = false
                update(local.toLocalDate(), it)
            },
            onCancel = { pickingTime = false },
        )
    }
}

internal fun errorText(visible: Boolean, text: @Composable () -> String): (@Composable () -> Unit)? =
    if (visible) ({ Text(text()) }) else null

private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

@OptIn(ExperimentalMaterial3Api::class)
private class UntilToday(zone: ZoneId) : SelectableDates {
    private val today = LocalDate.now(zone)

    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
        Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= today

    override fun isSelectableYear(year: Int): Boolean = year <= today.year
}
