package io.github.jyunlion.healthhub.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import io.github.jyunlion.healthhub.core.food.Food
import io.github.jyunlion.healthhub.core.food.GRAMS_RANGE
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.journal.amountsText

private const val GRAM_DIGITS = 4

@Composable
fun FoodDialog(food: Food, called: String, canLog: Boolean, onLog: (String, Int) -> Unit, onClose: () -> Unit) {
    val typed = rememberTextFieldState(food.unitGrams?.toString().orEmpty())
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val grams = typed.text.toString().toIntOrNull()?.takeIf { it in GRAMS_RANGE }
    val name = grams?.let { stringResource(R.string.food_name_weight, called, it) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(called) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    state = typed,
                    inputTransformation = InputTransformation.maxLengthTrim(GRAM_DIGITS),
                    label = { Text(stringResource(R.string.food_grams)) },
                    supportingText = {
                        Text(food.unitGrams?.let { stringResource(R.string.food_unit, it) } ?: stringResource(R.string.food_no_unit))
                    },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                )
                Text(
                    text = grams?.let { food.eaten(it, MealSlot.SNACK).amountsText() }.orEmpty(),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Text(stringResource(R.string.food_source))
            }
        },
        confirmButton = {
            Button(onClick = { if (name != null) onLog(name, grams) }, enabled = canLog && name != null) {
                Text(stringResource(R.string.food_log))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } },
    )
}
