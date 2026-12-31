package io.github.jyunlion.healthhub.journal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.food.GRAMS_RANGE
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryProblem
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.unlikelyEnergy
import java.math.BigDecimal

private const val ENERGY_DIGITS = 6
private const val WEIGHT_DIGITS = 4
private const val STACKED_FONT_SCALE = 1.5f
private val gramsPattern = Regex("""\d{0,4}(\.\d?)?""")

private val typeable = setOf(EnergyBasis.ESTIMATE, EnergyBasis.LABEL)

@Composable
internal fun MealNumberFields(
    energy: Energy?,
    nutrients: Nutrients,
    problems: Set<EntryProblem>,
    typedBasis: EnergyBasis = EnergyBasis.ESTIMATE,
    onEnergy: (Energy?) -> Unit,
    onNutrients: (Nutrients) -> Unit,
) {
    val energyInvalid = EntryProblem.ENERGY_OUT_OF_RANGE in problems
    OutlinedTextField(
        value = energy?.kcal?.toString().orEmpty(),
        onValueChange = { text ->
            val kcal = text.filter(Char::isDigit).take(ENERGY_DIGITS).toIntOrNull()
            onEnergy(kcal?.let { Energy(it, energy?.basis?.takeIf(typeable::contains) ?: typedBasis) })
        },
        label = { Text(stringResource(R.string.field_energy)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = energyInvalid,
        supportingText = errorText(energyInvalid) {
            stringResource(R.string.problem_energy, EntryRules.ENERGY_RANGE.first, EntryRules.ENERGY_RANGE.last)
        },
        modifier = Modifier.fillMaxWidth().shownWhenWrong(EntryProblem.ENERGY_OUT_OF_RANGE),
    )
    energy?.let { known ->
        ChipField(
            label = R.string.field_energy_basis,
            options = EnergyBasis.entries.filter { it in typeable || known.basis == it },
            text = { stringResource(it.label) },
            isSelected = { it == known.basis },
            onSelect = { onEnergy(known.copy(basis = it)) },
        )
    }
    NutrientFields(nutrients, EntryProblem.NUTRIENT_OUT_OF_RANGE in problems, onNutrients)
    unlikelyEnergy(energy, nutrients)?.let { expected ->
        Text(
            text = stringResource(R.string.energy_unlikely, expected),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
internal fun WeightField(grams: Int, onChange: (Int) -> Unit) {
    var typed by rememberSaveable(grams) { mutableStateOf(grams.toString()) }
    val isValid = typed.toIntOrNull() == grams
    OutlinedTextField(
        value = typed,
        onValueChange = { text ->
            typed = text.filter(Char::isDigit).take(WEIGHT_DIGITS)
            typed.toIntOrNull()?.takeIf { it in GRAMS_RANGE }?.let(onChange)
        },
        label = { Text(stringResource(R.string.food_grams)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = !isValid,
        supportingText = {
            Text(if (isValid) stringResource(R.string.food_grams_follow) else stringResource(R.string.problem_grams, grams))
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NutrientFields(nutrients: Nutrients, outOfRange: Boolean, onChange: (Nutrients) -> Unit) {
    var opened by rememberSaveable { mutableStateOf(false) }
    if (nutrients.isEmpty && !opened) {
        TextButton(onClick = { opened = true }) { Text(stringResource(R.string.nutrients_add)) }
        return
    }
    Column(Modifier.shownWhenWrong(EntryProblem.NUTRIENT_OUT_OF_RANGE)) {
        FieldLabel(R.string.nutrients_label)
        val fields: List<@Composable (Modifier) -> Unit> = listOf(
            { GramsField(R.string.nutrient_protein, nutrients.protein, outOfRange, it) { value ->
                onChange(nutrients.copy(protein = value))
            } },
            { GramsField(R.string.nutrient_fat, nutrients.fat, outOfRange, it) { value ->
                onChange(nutrients.copy(fat = value))
            } },
            { GramsField(R.string.nutrient_carbs, nutrients.carbs, outOfRange, it) { value ->
                onChange(nutrients.copy(carbs = value))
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
