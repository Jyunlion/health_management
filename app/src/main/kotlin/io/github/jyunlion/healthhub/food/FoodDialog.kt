package io.github.jyunlion.healthhub.food

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import io.github.jyunlion.healthhub.core.food.FoodState
import io.github.jyunlion.healthhub.core.food.GRAMS_RANGE
import io.github.jyunlion.healthhub.core.food.Measure
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.journal.amountsText
import kotlin.math.roundToInt

private const val GRAM_DIGITS = 4
private const val MAX_USUAL_GRAMS = 150
private const val HALF = 0.5
private val AMOUNTS = listOf(HALF, 1.0, 2.0)

@Composable
fun FoodDialog(
    food: Food,
    called: String,
    @StringRes confirm: Int,
    onConfirm: (String, Int) -> Unit,
    onClose: () -> Unit,
    canConfirm: Boolean = true,
    onAdd: ((String, Int) -> Unit)? = null,
    preview: (@Composable (String, Energy?) -> Unit)? = null,
) {
    val measure = food.measure ?: food.unitGrams?.let { Measure(stringResource(R.string.food_piece), it) }
    val usual = food.unitGrams?.takeIf { food.measure == null && it <= MAX_USUAL_GRAMS }
    val typed = rememberTextFieldState(usual?.toString().orEmpty())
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
                        Text(measure?.let { stringResource(R.string.food_unit, it.word, it.grams) } ?: stringResource(R.string.food_no_unit))
                    },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                )
                if (measure != null) Measures(measure, grams) { typed.setTextAndPlaceCursorAtEnd(it.toString()) }
                Text(
                    text = grams?.let { food.eaten(it, MealSlot.SNACK).amountsText() }.orEmpty(),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (preview != null && name != null) preview(name, food.eaten(grams, MealSlot.SNACK).energy)
                if (food.state == FoodState.RAW) Text(stringResource(R.string.food_raw))
                Text(
                    text = stringResource(R.string.food_source),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onAdd != null) {
                    OutlinedButton(onClick = { if (name != null) onAdd(name, grams) }, enabled = name != null) {
                        Text(stringResource(R.string.food_add_more))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (name != null) onConfirm(name, grams) }, enabled = canConfirm && name != null) {
                Text(stringResource(confirm))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun Measures(measure: Measure, grams: Int?, onChoose: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AMOUNTS.forEach { amount ->
            val weight = (measure.grams * amount).roundToInt()
            FilterChip(
                selected = weight == grams,
                onClick = { onChoose(weight) },
                label = {
                    Text(
                        if (amount == HALF) {
                            stringResource(R.string.food_half, measure.word)
                        } else {
                            stringResource(R.string.food_count, amount.roundToInt(), measure.word)
                        },
                    )
                },
            )
        }
    }
}
