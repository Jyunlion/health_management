package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.food.weighed
import io.github.jyunlion.healthhub.core.food.weighedName
import io.github.jyunlion.healthhub.core.food.withGrams
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryProblem
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.SavedMeal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedMealEditor(
    state: MealEditorState,
    saveFailed: Boolean,
    onChange: (SavedMeal) -> Unit,
    onSave: () -> Unit,
    onForget: (SavedMeal) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        val meal = state.draft
        Column(
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Text(
                text = stringResource(if (state.original == null) R.string.meals_add else R.string.meals_edit_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.meals_edit_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val problem = nameProblem(state.problems)
            OutlinedTextField(
                value = meal.name,
                onValueChange = { onChange(meal.copy(name = it)) },
                label = { Text(stringResource(R.string.field_name)) },
                singleLine = true,
                isError = problem != null,
                supportingText = problem?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
            )
            val eaten = meal.toDetail(MealSlot.SNACK)
            if (eaten.weighed() != null) {
                weighedName(meal.name)?.let { known ->
                    WeightField(known.grams) { onChange(meal.copy(name = eaten.withGrams(it).name)) }
                }
            }
            MealNumberFields(
                energy = meal.energy,
                nutrients = meal.nutrients,
                problems = state.problems,
                typedBasis = if (state.original?.energy?.basis == EnergyBasis.LABEL) EnergyBasis.LABEL else EnergyBasis.ESTIMATE,
                onEnergy = { onChange(meal.copy(energy = it)) },
                onNutrients = { onChange(meal.copy(nutrients = it)) },
            )
            if (saveFailed) {
                Text(stringResource(R.string.message_failed), color = MaterialTheme.colorScheme.error)
            }
            Column {
                Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_save))
                }
                state.original?.let { original ->
                    TextButton(
                        onClick = { onForget(original) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.meals_forget))
                    }
                }
            }
        }
    }
}

@Composable
internal fun nameProblem(problems: Set<EntryProblem>): String? = when {
    EntryProblem.NAME_MISSING in problems -> stringResource(R.string.problem_name_missing)
    EntryProblem.NAME_TAKEN in problems -> stringResource(R.string.problem_name_taken)
    EntryProblem.NAME_TOO_LONG in problems -> stringResource(R.string.problem_name, EntryRules.MAX_NAME_LENGTH)
    else -> null
}
