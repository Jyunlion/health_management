package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.DayEnergy
import io.github.jyunlion.healthhub.core.journal.DayNutrients
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind

private const val SINGLE_COLUMN_FONT_SCALE = 1.5f
private const val TINT_ALPHA = 0.16f

@Composable
fun LogScreen(
    state: TodayState?,
    numbers: HomeNumbers,
    meals: List<EntryDetail.Meal>,
    onLog: (EntryKind) -> Unit,
    onLogAgain: (EntryDetail.Meal) -> Unit,
    onEstimatePhoto: (() -> Unit)?,
    onScan: () -> Unit,
    onFindMeal: () -> Unit,
    onOpen: (Entry) -> Unit,
    onAddWeight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = state?.entries.orEmpty()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 24.dp, bottom = 24.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.log_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .semantics { heading() },
            )
            Spacer(Modifier.height(16.dp))
            KindButtons(onLog, Modifier.padding(horizontal = 20.dp))
            MealButtons(onEstimatePhoto, onScan, onFindMeal, Modifier.padding(horizontal = 20.dp))
            if (meals.isNotEmpty()) MealShortcuts(meals, onLogAgain, Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(28.dp))
        }
        if (state != null) {
            item {
                Text(
                    text = state.date.dateText(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .semantics { heading() },
                )
                Spacer(Modifier.height(4.dp))
                DayStrip(entries, Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(12.dp))
                if (numbers.energy && entries.any { it.detail is EntryDetail.Meal }) {
                    EnergyLine(state.energy, state.nutrients, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                LatestWeightLine(
                    weight = state.weight,
                    shown = numbers.weight,
                    today = state.date,
                    onAdd = onAddWeight,
                    modifier = Modifier.padding(start = 20.dp, end = 8.dp),
                )
                state.synced?.let { SyncedLines(it, Modifier.padding(horizontal = 20.dp)) }
                if (entries.isEmpty()) {
                    Text(
                        text = stringResource(R.string.today_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }
            items(entries, key = Entry::id) { entry ->
                EntryLine(entry, onOpen, Modifier.animateItem(), showsEnergy = numbers.energy)
            }
        }
    }
}

@Composable
private fun KindButtons(onLog: (EntryKind) -> Unit, modifier: Modifier = Modifier) {
    val columns = if (LocalDensity.current.fontScale >= SINGLE_COLUMN_FONT_SCALE) 1 else 2
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EntryKind.entries.chunked(columns).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.height(IntrinsicSize.Min),
            ) {
                row.forEach { kind ->
                    KindButton(
                        kind = kind,
                        onClick = { onLog(kind) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MealButtons(
    onEstimatePhoto: (() -> Unit)?,
    onScan: () -> Unit,
    onFindMeal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.padding(top = 12.dp)) {
        OutlinedButton(onClick = onFindMeal) { Text(stringResource(R.string.meals_find)) }
        OutlinedButton(onClick = onScan) { Text(stringResource(R.string.scan_button)) }
        if (onEstimatePhoto != null) {
            OutlinedButton(onClick = onEstimatePhoto) { Text(stringResource(R.string.estimate_by_photo)) }
        }
    }
}

@Composable
private fun MealShortcuts(
    meals: List<EntryDetail.Meal>,
    onLogAgain: (EntryDetail.Meal) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier.padding(top = 16.dp)) {
        Text(
            text = stringResource(R.string.meals_again),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), maxLines = 2) {
            meals.forEach { meal ->
                AssistChip(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onLogAgain(meal)
                    },
                    label = { Text(meal.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }
}

@Composable
private fun KindButton(kind: EntryKind, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val color = kind.color
    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onClick()
        },
        color = color.copy(alpha = TINT_ALPHA).compositeOver(MaterialTheme.colorScheme.surface),
        contentColor = color,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.semantics { role = Role.Button },
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .heightIn(min = 104.dp)
                .padding(16.dp),
        ) {
            Icon(painterResource(kind.icon), contentDescription = null, modifier = Modifier.size(28.dp))
            Text(stringResource(kind.label), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun EnergyLine(energy: DayEnergy, nutrients: DayNutrients?, modifier: Modifier = Modifier) {
    FactLine(
        label = stringResource(R.string.energy_label),
        value = energy.kcal?.let { energyText(it, energy.includesEstimate) }
            ?: stringResource(R.string.energy_unknown),
        note = listOfNotNull(
            if (energy.kcal != null && energy.mealsWithoutEnergy > 0) {
                stringResource(R.string.energy_missing, energy.mealsWithoutEnergy)
            } else {
                null
            },
            nutrients?.let { stringResource(R.string.nutrients_of_meals, it.meals, it.total.text()) },
        ).joinToString("\n").ifEmpty { null },
        modifier = modifier,
    )
}

@Composable
fun EntryLine(
    entry: Entry,
    onOpen: (Entry) -> Unit,
    modifier: Modifier = Modifier,
    showsEnergy: Boolean = true,
) {
    Surface(onClick = { onOpen(entry) }, color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(entry.occurredAt.timeText(entry.zone), style = MaterialTheme.typography.bodyLarge)
            Icon(
                painter = painterResource(entry.detail.kind.icon),
                contentDescription = if (entry.detail is EntryDetail.Meal) stringResource(R.string.kind_meal) else null,
                tint = entry.detail.kind.color,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(entry.title(), style = MaterialTheme.typography.bodyLarge)
                val summary = entry.summary(showsEnergy)
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
