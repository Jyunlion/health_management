package io.github.jyunlion.healthhub.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.ENERGY_REFERENCE_RANGE
import io.github.jyunlion.healthhub.core.journal.energyReference
import io.github.jyunlion.healthhub.journal.HomeDisplay

@Composable
fun HomeSection(home: HomeDisplay) {
    val numbers by home.numbers.collectAsStateWithLifecycle()
    SwitchRow(R.string.home_show_weight, numbers.weight, home::showWeight)
    SwitchRow(R.string.home_show_energy, numbers.energy, home::showEnergy)
    if (numbers.energy) SwitchRow(R.string.home_show_comparison, numbers.comparison, home::showComparison)
    Secondary(stringResource(R.string.home_detail))
    if (numbers.energy && numbers.comparison) ReferenceField(numbers.reference, home::setReference)
}

@Composable
private fun ReferenceField(reference: Int?, onChange: (Int?) -> Unit) {
    var typed by rememberSaveable(reference) { mutableStateOf(reference?.toString().orEmpty()) }
    var rejected by rememberSaveable(reference) { mutableStateOf(false) }
    OutlinedTextField(
        value = typed,
        onValueChange = {
            typed = it.filter(Char::isDigit).take(REFERENCE_DIGITS)
            rejected = false
        },
        label = { Text(stringResource(R.string.energy_reference_field)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = rejected,
        supportingText = {
            Text(
                if (rejected) {
                    stringResource(R.string.problem_reference, ENERGY_REFERENCE_RANGE.first, ENERGY_REFERENCE_RANGE.last)
                } else {
                    stringResource(R.string.energy_reference_detail)
                },
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
    if (typed != reference?.toString().orEmpty()) {
        OutlinedButton(
            onClick = {
                val kcal = energyReference(typed)
                if (kcal == null && typed.isNotEmpty()) rejected = true else onChange(kcal)
            },
        ) { Text(stringResource(R.string.energy_reference_save)) }
    }
}

private const val REFERENCE_DIGITS = 5

@Composable
internal fun SwitchRow(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
