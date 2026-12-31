package io.github.jyunlion.healthhub.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val SINGLE_COLUMN_FONT_SCALE = 1.5f

const val FOUR_CHARACTERS = 4.2f

data class Fact(
    val label: String,
    val value: String,
    val note: String? = null,
    val isWide: Boolean = false,
    val mark: FactMark? = null,
    val action: FactAction? = null,
)

data class FactMark(@get:DrawableRes val icon: Int, val color: Color)

data class FactAction(@get:StringRes val label: Int, val run: () -> Unit)

@Composable
fun columnsForFont(): Int = if (LocalDensity.current.fontScale >= SINGLE_COLUMN_FONT_SCALE) 1 else 2

@Composable
fun widthOf(characters: Float, style: TextStyle): Dp = with(LocalDensity.current) { style.fontSize.toDp() * characters }

@Composable
fun FactLine(fact: Fact, modifier: Modifier = Modifier, labelCharacters: Float = 0f) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = fact.label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = widthOf(labelCharacters, MaterialTheme.typography.bodyLarge)),
        )
        Column {
            Text(fact.value, style = MaterialTheme.typography.bodyLarge)
            if (fact.note != null) Muted(fact.note)
        }
    }
}

@Composable
fun FactCards(facts: List<Fact>, modifier: Modifier = Modifier) {
    val columns = columnsForFont()
    val rows = facts.fold(emptyList<List<Fact>>()) { rows, fact ->
        val last = rows.lastOrNull()
        if (last == null || fact.isWide || last.first().isWide || last.size == columns) {
            rows + listOf(listOf(fact))
        } else {
            rows.dropLast(1) + listOf(last + fact)
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                row.forEach { FactCard(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun FactCard(fact: Fact, modifier: Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(18.dp), modifier = modifier) {
        Column {
            Column(
                Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fact.mark?.let {
                        Icon(painterResource(it.icon), contentDescription = null, tint = it.color, modifier = Modifier.size(20.dp))
                    }
                    Muted(fact.label)
                }
                Text(fact.value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 2.dp))
                if (fact.note != null) Muted(fact.note)
            }
            fact.action?.let { action ->
                TextButton(onClick = action.run, modifier = Modifier.padding(horizontal = 2.dp)) {
                    Text(stringResource(action.label))
                }
            }
        }
    }
}
