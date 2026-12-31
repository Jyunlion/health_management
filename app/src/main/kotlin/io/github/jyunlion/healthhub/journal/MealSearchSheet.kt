package io.github.jyunlion.healthhub.journal

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.food.Food
import io.github.jyunlion.healthhub.core.food.FoodState
import io.github.jyunlion.healthhub.core.food.searchFoods
import io.github.jyunlion.healthhub.core.journal.MealSet
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.named
import io.github.jyunlion.healthhub.core.journal.searchMeals
import io.github.jyunlion.healthhub.core.journal.totalEnergy
import io.github.jyunlion.healthhub.core.journal.withKeywords
import io.github.jyunlion.healthhub.food.FoodDialog
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterIsInstance

private const val FIRST_FOODS = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealSearchSheet(
    meals: List<SavedMeal>,
    foods: List<Food>,
    sets: List<MealSet>,
    now: ZonedDateTime,
    onLog: (SavedMeal, Instant?) -> Unit,
    onLogSeveral: (List<SavedMeal>, Instant?) -> Unit,
    onLogFood: (Food, String, Int, Instant?) -> Unit,
    onLogNamed: (String, Instant?) -> Unit,
    onEstimate: ((String) -> Unit)?,
    preview: TotalPreview,
    onAdd: (String) -> Unit,
    onEdit: (SavedMeal) -> Unit,
    onDismiss: () -> Unit,
) {
    val keyword = rememberTextFieldState()
    var chosenNames by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var weighedFoods by rememberSaveable(stateSaver = weighedFoodsSaver) { mutableStateOf(emptyList<WeighedFood>()) }
    var eatenAt by rememberSaveable { mutableStateOf<Instant?>(null) }
    val inFuture = eatenAt?.isAfter(now.toInstant()) == true
    var weighing by remember { mutableStateOf<Food?>(null) }
    var showsAllFoods by remember { mutableStateOf(false) }
    val chosen = chosenNames.mapNotNull { name ->
        weighedFoods.firstOrNull { it.name == name }?.toMeal(foods, now.toInstant()) ?: meals.named(name)
    }
    val list = rememberLazyListState()
    weighing?.let { food ->
        val called = food.calledBy(keyword.text.toString())
        val add = { name: String, grams: Int ->
            weighedFoods = weighedFoods.filterNot { it.name == name } + WeighedFood(food.name, name, grams)
            chosenNames = chosenNames - name + name
            keyword.clearText()
            weighing = null
        }
        FoodDialog(
            food = food,
            called = called,
            confirm = if (chosen.isEmpty()) R.string.food_log else R.string.food_add,
            onConfirm = if (chosen.isEmpty()) ({ name, grams -> onLogFood(food, name, grams, eatenAt) }) else add,
            onClose = { weighing = null },
            canConfirm = chosen.isNotEmpty() || !inFuture,
            onAdd = add.takeIf { chosen.isEmpty() },
            preview = { name, energy ->
                preview(PlannedMeals(chosen.filterNot { it.name == name }.map(SavedMeal::energy) + energy, eatenAt))
            },
        )
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        val typed = keyword.text.toString().trim()
        val found = searchMeals(meals, typed)
        val common = remember(foods, typed) { searchFoods(foods, typed) }
        LaunchedEffect(typed) { showsAllFoods = false }
        HideKeyboardWhenDragged(list)
        Column(Modifier.imePadding()) {
            LazyColumn(Modifier.weight(1f, fill = false), state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.meals_find_title),
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { heading() },
                            )
                            if (eatenAt == null) {
                                OutlinedButton(onClick = { eatenAt = now.toInstant() }) {
                                    Text(stringResource(R.string.meals_time_now))
                                }
                            }
                        }
                        OutlinedTextField(
                            state = keyword,
                            label = { Text(stringResource(R.string.meals_keyword)) },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        eatenAt?.let { at -> TimeField(at, now.zone, inFuture) { eatenAt = it } }
                        if (chosen.isNotEmpty() && typed.isEmpty()) {
                            ChosenMeals(chosen) { chosenNames = chosenNames - it.name }
                        }
                        if (found.isEmpty() && common.isEmpty()) {
                            Text(
                                text = stringResource(
                                    if (meals.isEmpty() && typed.isEmpty()) R.string.meals_library_empty else R.string.meals_no_match,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (chosen.isEmpty()) {
                    val usual = sets.withKeywords(typed)
                    if (usual.isNotEmpty()) item { SetsHeading() }
                    items(usual, key = MealSet::names) { set -> MealSetLine(set, canLog = !inFuture) { onLogSeveral(set.meals, eatenAt) } }
                }
                items(found, key = SavedMeal::name) { meal ->
                    SavedMealLine(
                        meal = meal,
                        isChosen = meal.name in chosenNames,
                        onChoose = { chosenNames = if (it) chosenNames + meal.name else chosenNames - meal.name },
                        canLog = !inFuture,
                        onLog = { onLog(it, eatenAt) },
                        onEdit = onEdit,
                    )
                }
                if (common.isNotEmpty()) {
                    item { FoodsHeading() }
                    val shown = if (showsAllFoods) common else common.take(FIRST_FOODS)
                    items(shown, key = { "food ${it.name}" }) { food -> FoodLine(food, typed) { weighing = food } }
                    if (shown.size < common.size) {
                        item {
                            TextButton(onClick = { showsAllFoods = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(stringResource(R.string.foods_more, common.size - shown.size))
                            }
                        }
                    }
                }
                item { NewMealButtons(typed, meals.named(typed) != null, !inFuture, { onLogNamed(it, eatenAt) }, onEstimate, onAdd) }
            }
            if (chosen.isNotEmpty()) {
                LogChosen(
                    chosen = chosen,
                    canLog = !inFuture,
                    preview = { preview(PlannedMeals(chosen.map(SavedMeal::energy), eatenAt)) },
                    onLog = { onLogSeveral(chosen, eatenAt) },
                )
            }
        }
    }
}

private data class WeighedFood(val food: String, val name: String, val grams: Int) {
    fun toMeal(foods: List<Food>, at: Instant): SavedMeal? {
        val eaten = foods.firstOrNull { it.name == food }?.eaten(grams, MealSlot.SNACK, name) ?: return null
        return SavedMeal(name, eaten.energy, eaten.nutrients, at)
    }
}

private val weighedFoodsSaver = listSaver<List<WeighedFood>, String>(
    save = { foods -> foods.flatMap { listOf(it.food, it.name, it.grams.toString()) } },
    restore = { saved -> saved.chunked(3) { (food, name, grams) -> WeighedFood(food, name, grams.toInt()) } },
)

@Composable
private fun HideKeyboardWhenDragged(list: LazyListState) {
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(list, keyboard) {
        list.interactionSource.interactions.filterIsInstance<DragInteraction.Start>().collect { keyboard?.hide() }
    }
}

@Composable
private fun ChosenMeals(chosen: List<SavedMeal>, onRemove: (SavedMeal) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chosen.forEach { meal ->
            val remove = stringResource(R.string.meals_remove_named, meal.name)
            InputChip(
                selected = true,
                onClick = { onRemove(meal) },
                label = { Text(meal.name) },
                trailingIcon = { Text("✕", Modifier.semantics { contentDescription = remove }) },
            )
        }
    }
}

@Composable
private fun LogChosen(chosen: List<SavedMeal>, canLog: Boolean, preview: @Composable () -> Unit, onLog: () -> Unit) {
    val total = totalEnergy(chosen.map(SavedMeal::energy))
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        preview()
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = listOfNotNull(
                    total.kcal?.let { stringResource(R.string.meals_this_time, energyText(it, total.includesEstimate)) },
                    total.mealsWithoutEnergy.takeIf { it > 0 }?.let { stringResource(R.string.energy_missing, it) },
                ).joinToString("、"),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            Button(onClick = onLog, enabled = canLog) { Text(stringResource(R.string.meals_log_chosen, chosen.size)) }
        }
    }
}

@Composable
internal fun Food.calledText(typed: String): String {
    val called = calledBy(typed)
    return if (called == name) called else stringResource(R.string.foods_also, called, name)
}

@Composable
private fun SetsHeading() {
    Text(
        text = stringResource(R.string.meals_together),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun MealSetLine(set: MealSet, canLog: Boolean, onLog: () -> Unit) {
    val label = stringResource(R.string.meals_log_chosen, set.meals.size)
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canLog, onClickLabel = label, role = Role.Button, onClick = onLog)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(set.names.joinToString("＋"), style = MaterialTheme.typography.bodyLarge)
        set.energy?.let {
            Text(
                text = stringResource(R.string.meals_total, energyText(it.kcal, it.isEstimate)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FoodsHeading() {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)) {
        Text(
            text = stringResource(R.string.foods_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.foods_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@get:StringRes
private val FoodState?.hundredText: Int
    get() = when (this) {
        FoodState.RAW -> R.string.foods_hundred_raw
        FoodState.COOKED -> R.string.foods_hundred_cooked
        null -> R.string.foods_hundred
    }

@Composable
private fun FoodLine(food: Food, typed: String, onOpen: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = food.calledText(typed),
            style = MaterialTheme.typography.bodyLarge,
        )
        food.hundred.kcal?.let {
            Text(
                text = stringResource(food.state.hundredText, it.roundToInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NewMealButtons(
    typed: String,
    isSaved: Boolean,
    canLog: Boolean,
    onLogNamed: (String) -> Unit,
    onEstimate: ((String) -> Unit)?,
    onAdd: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        if (onEstimate != null) {
            OutlinedButton(onClick = { onEstimate(typed) }) {
                Text(
                    if (typed.isEmpty()) {
                        stringResource(R.string.estimate_from_editor)
                    } else {
                        stringResource(R.string.meals_estimate_named, typed)
                    },
                )
            }
        }
        if (typed.isNotEmpty() && !isSaved) {
            OutlinedButton(onClick = { onLogNamed(typed) }, enabled = canLog) {
                Text(stringResource(R.string.meals_log_named, typed))
            }
        }
        TextButton(onClick = { onAdd(if (isSaved) "" else typed) }) { Text(stringResource(R.string.meals_add)) }
    }
}

@Composable
private fun SavedMealLine(
    meal: SavedMeal,
    isChosen: Boolean,
    canLog: Boolean,
    onChoose: (Boolean) -> Unit,
    onLog: (SavedMeal) -> Unit,
    onEdit: (SavedMeal) -> Unit,
) {
    val choose = stringResource(R.string.meals_choose_named, meal.name)
    val edit = stringResource(R.string.meals_edit_named, meal.name)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = isChosen,
            onCheckedChange = onChoose,
            modifier = Modifier
                .padding(start = 8.dp)
                .semantics { contentDescription = choose },
        )
        Surface(onClick = { onLog(meal) }, enabled = canLog, color = Color.Transparent, modifier = Modifier.weight(1f)) {
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Text(meal.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = listOfNotNull(
                        meal.energy?.let { energyText(it.kcal, it.isEstimate) } ?: stringResource(R.string.meals_no_numbers),
                        meal.nutrients.text().ifEmpty { null },
                    ).joinToString("\n"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(
            onClick = { onEdit(meal) },
            modifier = Modifier
                .padding(end = 8.dp)
                .semantics { contentDescription = edit },
        ) {
            Text(stringResource(R.string.meals_edit))
        }
    }
}
