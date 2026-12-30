package io.github.jyunlion.healthhub.journal

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.food.Food
import io.github.jyunlion.healthhub.core.food.FoodState
import io.github.jyunlion.healthhub.core.food.searchFoods
import io.github.jyunlion.healthhub.core.journal.MealSet
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.named
import io.github.jyunlion.healthhub.core.journal.searchMeals
import io.github.jyunlion.healthhub.core.journal.withKeywords
import io.github.jyunlion.healthhub.food.FoodDialog
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.roundToInt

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
    onAdd: (String) -> Unit,
    onEdit: (SavedMeal) -> Unit,
    onDismiss: () -> Unit,
) {
    val keyword = rememberTextFieldState()
    var chosenNames by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var eatenAt by rememberSaveable { mutableStateOf<Instant?>(null) }
    val inFuture = eatenAt?.isAfter(now.toInstant()) == true
    var weighing by remember { mutableStateOf<Food?>(null) }
    var showsAllFoods by remember { mutableStateOf(false) }
    val chosen = chosenNames.mapNotNull(meals::named)
    weighing?.let { food ->
        val called = food.calledBy(keyword.text.toString())
        FoodDialog(food, called, canLog = !inFuture, onLog = { name, grams -> onLogFood(food, name, grams, eatenAt) }) { weighing = null }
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
        LazyColumn(Modifier.imePadding().padding(bottom = 24.dp)) {
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.meals_find_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    OutlinedTextField(
                        state = keyword,
                        label = { Text(stringResource(R.string.meals_keyword)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val at = eatenAt
                    if (at == null) {
                        OutlinedButton(onClick = { eatenAt = now.toInstant() }) {
                            Text(stringResource(R.string.meals_time_now))
                        }
                    } else {
                        TimeField(at, now.zone, inFuture) { eatenAt = it }
                    }
                    if (chosen.isNotEmpty()) {
                        Text(chosen.joinToString("、", transform = SavedMeal::name))
                        Button(onClick = { onLogSeveral(chosen, eatenAt) }, enabled = !inFuture) {
                            Text(stringResource(R.string.meals_log_chosen, chosen.size))
                        }
                    }
                    if (found.isEmpty()) {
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
            if (common.isNotEmpty() && chosen.isEmpty()) {
                item { FoodsHeading() }
                val shown = if (showsAllFoods) common else common.take(FIRST_FOODS)
                items(shown, key = { "food ${it.name}" }) { food -> FoodLine(food, food.calledBy(typed)) { weighing = food } }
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
    }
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
private fun FoodLine(food: Food, called: String, onOpen: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = if (called == food.name) called else stringResource(R.string.foods_also, called, food.name),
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
                    ).joinToString("、"),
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
